package dev.mekenthalpy.integration.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.FluidStack;

final class MachineRecipeCategory implements IRecipeCategory<RecipePage> {
    private static final int WIDTH = 182;
    private static final int DETAIL_X = 5;
    private static final int DETAIL_Y = 29;
    private static final int DETAIL_WIDTH = WIDTH - 2 * DETAIL_X;
    private static final int DETAIL_SPACING = 10;
    private static final int SLOT_PITCH = 19;
    private final RecipeType<RecipePage> type;
    private final Component title;
    private final int height;
    private final IDrawable icon;

    MachineRecipeCategory(RecipeCatalog catalog, ItemLike machine, IGuiHelper gui) {
        this.type = catalog.type;
        this.title = catalog.title(machine);
        this.height = 34 + DETAIL_SPACING * catalog.detailLines();
        this.icon = gui.createDrawableItemLike(machine);
    }

    @Override
    public RecipeType<RecipePage> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public ResourceLocation getRegistryName(RecipePage recipe) {
        return recipe.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipePage recipe, IFocusGroup focuses) {
        int outputs = (int) recipe.slots().stream().filter(entry -> entry.role() == RecipeIngredientRole.OUTPUT).count();
        int inputs = recipe.slots().size() - outputs;
        int inputX = outputs == 0 ? (WIDTH - groupWidth(inputs)) / 2 : leftGroupX(inputs);
        int outputX = outputs == 0 ? 0 : WIDTH - leftGroupX(outputs) - groupWidth(outputs);
        for (var entry : recipe.slots()) {
            boolean output = entry.role() == RecipeIngredientRole.OUTPUT;
            var slot = builder.addSlot(entry.role(), output ? outputX : inputX, 6).setStandardSlotBackground();
            if (output) {
                outputX += SLOT_PITCH;
            } else {
                inputX += SLOT_PITCH;
            }
            if (!entry.fluids().isEmpty()) {
                int capacity = entry.fluids().stream().mapToInt(FluidStack::getAmount).max().orElseThrow();
                slot.addIngredients(NeoForgeTypes.FLUID_STACK, entry.fluids()).setFluidRenderer(capacity, true, 16, 16);
                if (!entry.otherFluids().isEmpty()) {
                    // Keep every tagged alternative searchable without cycling unrelated textures over the water gauge.
                    builder.addInvisibleIngredients(entry.role()).addIngredients(NeoForgeTypes.FLUID_STACK, entry.otherFluids());
                }
            } else {
                slot.addItemStacks(entry.items());
            }
            if (entry.tooltip() != null) {
                slot.addRichTooltipCallback((view, tips) -> entry.tooltip().apply(view.getDisplayedItemStack().orElse(ItemStack.EMPTY))
                        .forEach(tips::add));
            }
        }
    }

    private static int groupWidth(int count) {
        return 16 + (count - 1) * SLOT_PITCH;
    }

    private static int leftGroupX(int count) {
        int width = groupWidth(count);
        // Align simple recipes with the machine axes and leave space for the arrow on four-output pages.
        return Math.min(WIDTH / 2 - 36 - width / 2, WIDTH / 2 - 10 - width);
    }

    @Override
    public void draw(RecipePage recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        if (recipe.slots().stream().anyMatch(slot -> slot.role() == RecipeIngredientRole.OUTPUT)) {
            graphics.drawCenteredString(font, "→", WIDTH / 2, 10, 0xFF707070);
        }
        for (int index = 0; index < recipe.lines().size(); index++) {
            var detail = recipe.lineText(index);
            int y = DETAIL_Y + index * DETAIL_SPACING;
            if (font.width(detail) > DETAIL_WIDTH) {
                var clipped = font.substrByWidth(detail, DETAIL_WIDTH - font.width("…"));
                graphics.drawString(font, Component.literal(clipped.getString() + "…"), DETAIL_X, y, 0xFF404040, false);
            } else {
                graphics.drawString(font, detail, DETAIL_X, y, 0xFF404040, false);
            }
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, RecipePage recipe, IRecipeSlotsView slots, double mouseX, double mouseY) {
        if (mouseX >= DETAIL_X && mouseX < DETAIL_X + DETAIL_WIDTH && mouseY >= DETAIL_Y) {
            int row = (int) ((mouseY - DETAIL_Y) / DETAIL_SPACING);
            if (row < recipe.lines().size()) {
                var detail = recipe.lineText(row);
                if (Minecraft.getInstance().font.width(detail) > DETAIL_WIDTH) {
                    tooltip.add(detail);
                }
            }
        }
    }
}
