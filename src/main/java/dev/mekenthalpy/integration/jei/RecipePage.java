package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.integration.mekanism.EnthalpyEnergyDisplay;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import mekanism.common.util.text.EnergyDisplay;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

record RecipePage(ResourceLocation id, List<Slot> slots, List<Supplier<Component>> lines) {
    private static final int CERTAIN = 10_000;
    Component lineText(int index) {
        return lines.get(index).get();
    }

    record Slot(RecipeIngredientRole role, List<ItemStack> items, List<FluidStack> fluids, Function<ItemStack, List<Component>> tooltip) {
    }

    /** The same whole-stack roll is shown on the recipe and in the two-step preview. */
    static Component yieldText(ItemStack stack, int weight) {
        int guaranteed = (weight / CERTAIN) * stack.getCount();
        int fraction = weight % CERTAIN;
        if (fraction == 0) return Component.literal("×" + guaranteed);
        String chance = BigDecimal.valueOf(fraction, 2).stripTrailingZeros().toPlainString();
        return guaranteed == 0 ? Component.translatable("mekenthalpy.jei.yield_chance", chance, stack.getCount())
                : Component.translatable("mekenthalpy.jei.yield_extra", guaranteed, chance, stack.getCount());
    }

    static final class Builder {
        private final ResourceLocation id;
        private final List<Slot> slots = new ArrayList<>();
        private final List<Supplier<Component>> lines = new ArrayList<>();
        private boolean missingInput;

        Builder(ResourceLocation id) {
            this.id = id;
        }

        Builder input(SizedIngredient input) {
            return input(input, null);
        }

        Builder input(SizedIngredient input, Component tooltip) {
            return items(RecipeIngredientRole.INPUT, List.of(input.getItems()), tooltip);
        }

        Builder input(List<ItemStack> input) {
            return items(RecipeIngredientRole.INPUT, input, null);
        }

        Builder input(Ingredient input) {
            return input(List.of(input.getItems()));
        }

        Builder input(SizedFluidIngredient input) {
            return input(input, null);
        }

        Builder input(SizedFluidIngredient input, Component tooltip) {
            return fluids(RecipeIngredientRole.INPUT, List.of(input.getFluids()), tooltip);
        }

        Builder input(FluidStack input) {
            return input(input, null);
        }

        Builder input(FluidStack input, Component tooltip) {
            return fluids(RecipeIngredientRole.INPUT, List.of(input), tooltip);
        }

        private Builder fluids(RecipeIngredientRole role, List<FluidStack> input, Component tooltip) {
            var visible = input.stream().filter(stack -> !stack.isEmpty()).map(FluidStack::copy).toList();
            missingInput |= role != RecipeIngredientRole.OUTPUT && visible.isEmpty();
            slots.add(new Slot(role, List.of(), visible, fixedTooltip(tooltip)));
            return this;
        }

        Builder condition(List<ItemStack> blocks, Component tooltip) {
            return items(RecipeIngredientRole.CATALYST, blocks, tooltip);
        }

        Builder condition(FluidStack fluid, Component tooltip) {
            return fluids(RecipeIngredientRole.CATALYST, List.of(fluid), tooltip);
        }

        Builder optionalCatalyst(List<ItemStack> options, Function<ItemStack, List<Component>> tooltip) {
            return options.isEmpty() ? this : itemsWithTooltip(RecipeIngredientRole.CATALYST, options, tooltip);
        }

        Builder catalyst(Ingredient catalyst) {
            return items(RecipeIngredientRole.CATALYST, List.of(catalyst.getItems()), Component.translatable("mekenthalpy.jei.reused"));
        }

        Builder retainedInput(SizedIngredient ingredient) {
            return items(RecipeIngredientRole.CATALYST, List.of(ingredient.getItems()), Component.translatable("mekenthalpy.jei.reused"));
        }

        Builder output(ItemStack output) {
            return output(output, CERTAIN);
        }

        Builder output(ItemStack output, Component tooltip) {
            return output.isEmpty() ? this : items(RecipeIngredientRole.OUTPUT, List.of(output), tooltip);
        }

        Builder outputDetails(ItemStack output, Supplier<List<Component>> tooltip) {
            return itemsWithTooltip(RecipeIngredientRole.OUTPUT, List.of(output), ignored -> tooltip.get());
        }

        Builder output(ItemStack output, int weight) {
            if (weight <= 0 || output.isEmpty()) {
                return this;
            }
            // A successful roll awards the whole stack. Match the machine's fixed portion and one fractional roll.
            int amount = output.getCount();
            int guaranteed = (weight / CERTAIN) * amount;
            int fraction = weight % CERTAIN;
            if (fraction == 0) {
                return output(output.copyWithCount(guaranteed), null);
            }
            return output(guaranteed == 0 ? output : output.copyWithCount(guaranteed), yieldText(output, weight));
        }

        Builder output(FluidStack output) {
            if (!output.isEmpty()) {
                return fluids(RecipeIngredientRole.OUTPUT, List.of(output), null);
            }
            return this;
        }

        private Builder items(RecipeIngredientRole role, List<ItemStack> options, Component tooltip) {
            return itemsWithTooltip(role, options, fixedTooltip(tooltip));
        }

        private Builder itemsWithTooltip(RecipeIngredientRole role, List<ItemStack> options, Function<ItemStack, List<Component>> tooltip) {
            var items = options.stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
            missingInput |= role != RecipeIngredientRole.OUTPUT && items.isEmpty();
            slots.add(new Slot(role, items, List.of(), tooltip));
            return this;
        }

        private static Function<ItemStack, List<Component>> fixedTooltip(Component tooltip) {
            return tooltip == null ? null : ignored -> List.of(tooltip);
        }

        Builder line(String key, Object... args) {
            var text = Component.translatable("mekenthalpy.jei." + key, args);
            lines.add(() -> text);
            return this;
        }

        Builder work(int ticks, int energyPerTick) {
            return workTotal(ticks, (long) ticks * energyPerTick);
        }

        Builder workTotal(int ticks, long energy) {
            lines.add(() -> Component.translatable("mekenthalpy.jei.work", ticks, EnergyDisplay.of(energy).getTextComponent()));
            return this;
        }

        Builder experience(int hundredths) {
            if (hundredths > 0) {
                line("experience", BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString());
            }
            return this;
        }

        Builder fuel(int ticks, int energyPerTick) {
            long total = (long) ticks * energyPerTick;
            lines.add(() -> Component.translatable("mekenthalpy.jei.fuel_total", EnergyDisplay.of(total).getTextComponent()));
            lines.add(() -> Component.translatable("mekenthalpy.jei.fuel_duration", ticks,
                    EnthalpyEnergyDisplay.perTick(energyPerTick)));
            return this;
        }

        Builder enchantmentFuel(int ticks, int ticksPerLevel, int energyPerTick) {
            long energy = (long) ticks * energyPerTick;
            long perLevel = (long) ticksPerLevel * energyPerTick;
            lines.add(() -> Component.translatable("mekenthalpy.jei.enchantment_fuel",
                    EnergyDisplay.of(energy).getTextComponent(), EnergyDisplay.of(perLevel).getTextComponent()));
            lines.add(() -> Component.translatable("mekenthalpy.jei.enchantment_duration", ticks, ticksPerLevel,
                    EnthalpyEnergyDisplay.perTick(energyPerTick)));
            return this;
        }

        void addTo(List<RecipePage> pages) {
            if (!missingInput) {
                pages.add(new RecipePage(id, List.copyOf(slots), List.copyOf(lines)));
            }
        }
    }
}
