package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.WetSievingRecipe;
import java.util.Arrays;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

final class WetSievingCategory implements IRecipeCategory<WetSievingRecipe> {
    static final RecipeType<WetSievingRecipe> TYPE = RecipeType.create(Enthalpy.MOD_ID, WetSievingRecipe.NAME, WetSievingRecipe.class);
    private final IDrawable slot;
    private final IDrawable arrow;
    private final IDrawable icon;

    WetSievingCategory(IGuiHelper helper) {
        slot = helper.getSlotDrawable();
        arrow = helper.createAnimatedRecipeArrow(40);
        icon = helper.createDrawableItemLike(Variant.WET_SIEVE.block());
    }

    @Override public RecipeType<WetSievingRecipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.mekenthalpy.wet_sieving"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 152; }
    @Override public int getHeight() { return 64; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, WetSievingRecipe recipe, IFocusGroup focuses) {
        var items = Arrays.stream(recipe.getInputItems().get(0).getItems()).map(stack -> stack.copyWithCount(recipe.count())).toList();
        builder.addSlot(RecipeIngredientRole.INPUT, 7, 6).setBackground(slot, -1, -1).addItemStacks(items);
        var liquids = builder.addSlot(RecipeIngredientRole.INPUT, 29, 6).setBackground(slot, -1, -1)
                .setFluidRenderer(recipe.liquid(false), false, 16, 16);
        for (var fluid : recipe.getInputFluids().get(0).getFluids()) {
            liquids.addFluidStack(fluid.getFluid(), recipe.liquid(false), fluid.getTag());
        }
        for (int index = 0; index < 2; index++) {
            builder.addSlot(RecipeIngredientRole.OUTPUT, 101 + index * 23, 6).setBackground(slot, -1, -1)
                    .addItemStack(recipe.getOutputItems().get(index));
        }
        builder.addSlot(RecipeIngredientRole.CATALYST, 7, 40).setBackground(slot, -1, -1)
                .addItemStack(new ItemStack(ForgeRegistries.ITEMS.getValue(WetSievingRecipe.RECOVERY)));
    }

    @Override
    public void draw(WetSievingRecipe recipe, IRecipeSlotsView view, GuiGraphics graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, 60, 6);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.mekenthalpy.wet_sieving_cost", recipe.getEnergy()), 6, 27, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("jei.mekenthalpy.wet_sieving_recovered", recipe.liquid(true)), 30, 44, 0xFF404040, false);
    }
}
