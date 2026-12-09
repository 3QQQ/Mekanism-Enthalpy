package dev.mekenthalpy.recipe;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.recipe.DynamoFuelRecipe.Kind;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import org.jetbrains.annotations.Nullable;

public final class DynamoFallbackFuel {
    private static final TagKey<Item> EXCLUDED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "dynamo_fallback_excluded"));
    private static final DynamoFuelRecipe.EnchantFuel ENCHANTED = new DynamoFuelRecipe.EnchantFuel(20, 8);

    private DynamoFallbackFuel() {
    }

    public static @Nullable DynamoFuelRecipe resolve(Kind kind, ItemStack stack) {
        if (kind == Kind.COIN || kind == Kind.GEM || stack.isEmpty() || stack.is(EXCLUDED)
                || stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS)
                || stack.getCapability(Capabilities.FluidHandler.ITEM) != null) {
            return null;
        }
        var storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage != null && storage.getEnergyStored() > 0) {
            return null;
        }
        return switch (kind) {
            case COMBUSTION -> stack.getCraftingRemainingItem().isEmpty()
                    ? fixed(kind, stack, (long) stack.getBurnTime(RecipeType.SMELTING) * 5, 40, Optional.empty()) : null;
            case FOOD -> food(stack);
            case ENCHANTED -> enchantment(stack);
            case COIN, GEM -> null;
        };
    }

    private static @Nullable DynamoFuelRecipe food(ItemStack stack) {
        var food = stack.getFoodProperties(null);
        if (food == null || food.nutrition() <= 0 || food.effects().stream().anyMatch(effect ->
                effect.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL)) {
            return null;
        }
        var remainder = food.usingConvertsTo().orElseGet(stack::getCraftingRemainingItem);
        if (!remainder.isEmpty() && (remainder.is(stack.getItem()) || remainder.getFoodProperties(null) != null)) {
            return null;
        }
        long joules = 500L * food.nutrition();
        if (!food.effects().isEmpty()) {
            joules *= 2;
        }
        if (food.saturation() > 2F * food.nutrition()) {
            joules *= 4;
        }
        var returned = remainder.isEmpty() ? Optional.<ItemStack>empty() : Optional.of(remainder.copyWithCount(1));
        return fixed(Kind.FOOD, stack, joules, 50, returned);
    }

    private static @Nullable DynamoFuelRecipe enchantment(ItemStack stack) {
        if (!EnchantmentHelper.hasAnyEnchantments(stack) || !stack.getCraftingRemainingItem().isEmpty()) {
            return null;
        }
        var recipe = new DynamoFuelRecipe(Kind.ENCHANTED, SizedIngredient.of(stack.getItem(), 1), Optional.empty(),
                40, 80, Optional.of(ENCHANTED));
        return recipe.acceptsFuel(stack) ? recipe : null;
    }

    private static @Nullable DynamoFuelRecipe fixed(Kind kind, ItemStack stack, long joules, int rate, Optional<ItemStack> remainder) {
        int ticks = (int) Math.min(DynamoFuelRecipe.MAX_BURN_TICKS, joules / rate);
        return ticks == 0 ? null : new DynamoFuelRecipe(kind, SizedIngredient.of(stack.getItem(), 1), remainder, ticks, rate, Optional.empty());
    }
}
