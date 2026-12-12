package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.adaptive.AdaptiveSawingRecipe;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.common.util.text.TextUtils;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "mekanism.client.jei.machine.SawmillRecipeCategory", remap = false)
abstract class MekSawingChanceMixin {
    @Redirect(method = "draw(Lmekanism/api/recipes/SawmillRecipe;Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;Lnet/minecraft/client/gui/GuiGraphics;DD)V",
            at = @At(value = "INVOKE", target = "Lmekanism/common/util/text/TextUtils;getPercent(D)Lnet/minecraft/network/chat/Component;"))
    private Component mekenthalpy$guaranteedDust(double fraction, SawmillRecipe recipe, IRecipeSlotsView slots,
                                                GuiGraphics graphics, double mouseX, double mouseY) {
        var chance = TextUtils.getPercent(fraction);
        return recipe instanceof AdaptiveSawingRecipe ? Component.literal("1+").append(chance) : chance;
    }
}
