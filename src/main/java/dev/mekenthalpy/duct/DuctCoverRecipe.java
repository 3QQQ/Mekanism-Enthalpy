package dev.mekenthalpy.duct;

import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Four blanks surround one material block. Matching and assembly use the same live material rules. */
public final class DuctCoverRecipe extends CustomRecipe {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "apply_duct_cover");
    public static final int OUTPUT_COUNT = 4;
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
          DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    private static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<DuctCoverRecipe>> SERIALIZER =
          SERIALIZERS.register(ID.getPath(), () -> new SimpleCraftingRecipeSerializer<>(DuctCoverRecipe::new));

    private DuctCoverRecipe(CraftingBookCategory category) { super(category); }

    static void register(IEventBus bus) { SERIALIZERS.register(bus); }

    private static Block core(CraftingInput input) {
        if (input.ingredientCount() != 5) return Blocks.AIR;
        for (int y = 1; y < input.height() - 1; y++) {
            for (int x = 1; x < input.width() - 1; x++) {
                if (DuctCover.isBlank(input.getItem(x, y - 1)) && DuctCover.isBlank(input.getItem(x, y + 1))
                      && DuctCover.isBlank(input.getItem(x - 1, y)) && DuctCover.isBlank(input.getItem(x + 1, y))) {
                    Block material = DuctCover.sourceBlock(input.getItem(x, y));
                    if (material != Blocks.AIR) return material;
                }
            }
        }
        return Blocks.AIR;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) { return core(input) != Blocks.AIR; }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Block material = core(input);
        return material == Blocks.AIR ? ItemStack.EMPTY : DuctCover.withMaterial(material).copyWithCount(OUTPUT_COUNT);
    }

    @Override public boolean canCraftInDimensions(int width, int height) { return width >= 3 && height >= 3; }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER.get(); }
}
