package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.CustomMachineHost;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiMekanismTile;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GuiMekanism.class, remap = false)
abstract class CustomMachineTitleLocaleMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    protected CustomMachineTitleLocaleMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public Component getTitle() {
        var title = super.getTitle();
        if (!((Object) this instanceof GuiMekanismTile<?, ?> screen) || !(screen.getTileEntity() instanceof CustomMachineHost)
                || !(title.getContents() instanceof TranslatableContents translated) || Language.getInstance().has(translated.getKey())) return title;
        var block = screen.getTileEntity().getBlockState().getBlock();
        var id = BuiltInRegistries.BLOCK.getKey(block);
        return translated.getKey().equals(Util.makeDescriptionId("container", id)) ? block.getName() : title;
    }

    @ModifyExpressionValue(method = {"renderTitleText", "renderTitleTextWithOffset"},
            at = @At(value = "FIELD", target = "Lmekanism/client/gui/GuiMekanism;title:Lnet/minecraft/network/chat/Component;"))
    private Component mekenthalpy$drawLocalizedMachineTitle(Component title) {
        return getTitle();
    }
}
