package dev.mekenthalpy.integration.thermal.adaptive;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/** Read only plain single-fluid metal conversions. Dynamic, consumed-cast and byproduct recipes stay in the smeltery. */
final class TinkersBridge {
    private TinkersBridge() {}

    @FunctionalInterface
    interface Casting {
        void accept(FluidStack fluid, Item mold, ItemStack result);
    }

    static int collect(List<Recipe<?>> sources, ProcessingRules rules, BiConsumer<ItemStack, FluidStack> melting, Casting casting) {
        if (!ModList.get().isLoaded("tconstruct")) {
            return 0;
        }
        int deferred = 0;
        try {
            var melt = Class.forName("slimeknights.tconstruct.library.recipe.melting.MeltingRecipe");
            var pour = Class.forName("slimeknights.tconstruct.library.recipe.casting.ItemCastingRecipe");
            var heat = melt.getMethod("getTemperature");
            var input = melt.getMethod("getInput");
            var output = melt.getMethod("getOutput");
            var byproducts = melt.getMethod("getOutputWithByproducts");
            var consumed = pour.getMethod("isConsumed");
            var swaps = pour.getMethod("switchSlots");
            var casts = pour.getMethod("getCastItems");
            var fluids = pour.getMethod("getFluids");
            var product = pour.getMethod("getOutput");
            for (var source : sources) {
                if (!rules.allows(source.getId())) {
                    continue;
                }
                try {
                    if (source.getClass() == melt && rules.active(ProcessingRules.MELTING)) {
                        if ((int) heat.invoke(source) > 1000 || ((List<?>) byproducts.invoke(source)).size() != 1) {
                            continue;
                        }
                        var ingredient = (Ingredient) input.invoke(source);
                        var result = (FluidStack) output.invoke(source);
                        if (ingredient.isSimple() && !result.isEmpty()) {
                            for (var stack : ingredient.getItems()) {
                                if (stack.getCount() == 1 && isMetalForm(stack)) {
                                    melting.accept(stack, result);
                                }
                            }
                        }
                    } else if (source.getClass() == pour && rules.active(ProcessingRules.CASTING)
                            && !(boolean) consumed.invoke(source) && !(boolean) swaps.invoke(source)) {
                        var result = (ItemStack) product.invoke(source);
                        if (result.getCount() != 1 || !isMetalForm(result)) {
                            continue;
                        }
                        for (Object item : (List<?>) casts.invoke(source)) {
                            if (!(item instanceof ItemStack cast) || cast.isEmpty() || cast.hasTag()) {
                                continue;
                            }
                            var name = MaterialResolver.id(cast.getItem());
                            if (!name.getNamespace().equals("tconstruct") || !name.getPath().equals("ingot_cast") && !name.getPath().equals("rod_cast")) {
                                continue;
                            }
                            Item thermal = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("thermal", "chiller_" + name.getPath()));
                            if (thermal != null) {
                                for (Object liquid : (List<?>) fluids.invoke(source)) {
                                    if (liquid instanceof FluidStack stack) {
                                        casting.accept(stack, thermal, result);
                                    }
                                }
                            }
                        }
                    }
                } catch (java.lang.reflect.InvocationTargetException unavailable) {
                    LogUtils.getLogger().debug("Deferring Tinkers output {}", source.getId(), unavailable.getCause());
                    deferred++;
                }
            }
        } catch (ReflectiveOperationException | LinkageError failure) {
            LogUtils.getLogger().warn("Skipping incompatible Tinkers' Construct recipe API", failure);
        }
        return deferred;
    }

    private static boolean isMetalForm(ItemStack stack) {
        return stack.getTags().anyMatch(tag -> tag.location().getNamespace().equals("forge")
                && tag.location().getPath().matches("(ingots|nuggets|plates|rods|gears|dusts|storage_blocks)/[a-z0-9_.-]+"));
    }
}
