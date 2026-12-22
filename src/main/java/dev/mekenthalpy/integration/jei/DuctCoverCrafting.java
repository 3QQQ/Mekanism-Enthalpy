package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.duct.DuctCover;
import dev.mekenthalpy.duct.DuctCoverRecipe;
import dev.mekenthalpy.duct.Ducts;
import java.util.List;
import java.util.stream.Stream;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** One crafting page, using the material from the player's recipe/usage query. */
final class DuctCoverCrafting implements ICraftingCategoryExtension<DuctCoverRecipe>,
      ISimpleRecipeManagerPlugin<RecipeHolder<CraftingRecipe>> {
    static final DuctCoverCrafting INSTANCE = new DuctCoverCrafting();

    @Override public int getWidth(RecipeHolder<DuctCoverRecipe> recipe) { return 3; }
    @Override public int getHeight(RecipeHolder<DuctCoverRecipe> recipe) { return 3; }

    private static boolean available(Block block) {
        return block != Blocks.AIR && DuctCover.sourceBlock(block.asItem().getDefaultInstance()) == block;
    }

    private static Block example() {
        if (available(Blocks.STONE_BRICKS)) return Blocks.STONE_BRICKS;
        return BuiltInRegistries.BLOCK.stream().filter(DuctCoverCrafting::available).findFirst().orElse(Blocks.AIR);
    }

    @Override
    public void setRecipe(RecipeHolder<DuctCoverRecipe> recipe, IRecipeLayoutBuilder builder,
          ICraftingGridHelper grid, IFocusGroup focuses) {
        var outputs = focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT)
              .map(focus -> DuctCover.material(focus.getTypedValue().getIngredient()).getBlock().asItem().getDefaultInstance());
        var inputs = focuses.getItemStackFocuses(RecipeIngredientRole.INPUT).map(focus -> focus.getTypedValue().getIngredient());
        var center = Stream.concat(outputs, inputs).filter(stack -> DuctCover.sourceBlock(stack) != Blocks.AIR)
              .findFirst().orElseGet(() -> example().asItem().getDefaultInstance());
        Block material = DuctCover.sourceBlock(center);
        if (material == Blocks.AIR) return;
        List<ItemStack> empty = List.of();
        var blank = List.of(Ducts.COVER.toStack());
        var core = List.of(center.copyWithCount(1));
        grid.createAndSetInputs(builder, List.of(empty, blank, empty, blank, core, blank, empty, blank, empty), 3, 3);
        grid.createAndSetOutputs(builder, List.of(DuctCover.withMaterial(material).copyWithCount(DuctCoverRecipe.OUTPUT_COUNT)));
    }

    @Override
    public boolean isHandledInput(ITypedIngredient<?> input) {
        return input.getItemStack().filter(stack -> DuctCover.isBlank(stack) || DuctCover.sourceBlock(stack) != Blocks.AIR).isPresent();
    }

    @Override
    public boolean isHandledOutput(ITypedIngredient<?> output) {
        return output.getItemStack().map(stack -> DuctCover.material(stack).getBlock()).filter(DuctCoverCrafting::available).isPresent();
    }

    @Override public List<RecipeHolder<CraftingRecipe>> getRecipesForInput(ITypedIngredient<?> input) {
        return isHandledInput(input) ? getAllRecipes() : List.of();
    }
    @Override public List<RecipeHolder<CraftingRecipe>> getRecipesForOutput(ITypedIngredient<?> output) {
        return isHandledOutput(output) ? getAllRecipes() : List.of();
    }

    @Override
    public List<RecipeHolder<CraftingRecipe>> getAllRecipes() {
        var level = Minecraft.getInstance().level;
        if (level == null) return List.of();
        var holder = level.getRecipeManager().byKey(DuctCoverRecipe.ID).orElse(null);
        if (holder == null || !(holder.value() instanceof DuctCoverRecipe recipe) || example() == Blocks.AIR) return List.of();
        return List.of(new RecipeHolder<>(holder.id(), recipe));
    }
}
