package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.client.VeinControls;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.VirtualMining;
import java.util.List;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiDigitalSwitch;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.tab.GuiVisualsTab;
import mekanism.client.gui.machine.GuiDigitalMiner;
import mekanism.common.MekanismLang;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiDigitalMiner.class, remap = false)
abstract class DigitalMinerScreenMixin extends GuiMekanism<MekanismTileContainer<TileEntityDigitalMiner>> {
    @Shadow private MekanismButton startButton;
    @Shadow private MekanismButton stopButton;
    @Shadow private MekanismButton configButton;

    protected DigitalMinerScreenMixin(MekanismTileContainer<TileEntityDigitalMiner> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @ModifyReturnValue(method = "lambda$addGuiElements$0", at = @At("RETURN"))
    private List<Component> mekenthalpy$status(List<Component> original) {
        var view = MinerBridge.of(getMenu().getTileEntity()).client();
        if (!view.virtual()) return original;
        if (view.outsideRange()) {
            return List.of(VirtualMining.text("local_distance").withStyle(net.minecraft.ChatFormatting.RED),
                    view.rangeDetails(), view.source().title());
        }
        return List.of(VirtualMining.text(view.status()), view.deposit(), view.stock());
    }

    @ModifyReturnValue(method = "lambda$addGuiElements$8", at = @At("RETURN"))
    private List<Component> mekenthalpy$power(List<Component> original) {
        var view = MinerBridge.of(getMenu().getTileEntity()).client();
        if (!view.virtual()) return original;
        return List.of(original.getFirst(), MekanismLang.NEEDED_PER_TICK.translate(EnergyDisplay.of(view.perTick())),
                VirtualMining.text("progress", EnergyDisplay.of(view.paid()).getTextComponent(), EnergyDisplay.of(view.energy()).getTextComponent()));
    }

    @Inject(method = "updateEnabledButtons", at = @At("TAIL"))
    private void mekenthalpy$buttons(CallbackInfo ci) {
        var view = MinerBridge.of(getMenu().getTileEntity()).client();
        if (view.virtual()) {
            startButton.active = view.enabled() && !view.running() && !view.outsideRange();
            stopButton.active = view.running();
            configButton.active = !view.running() && view.paid() == 0;
        }
        for (var child : children()) {
            if (child instanceof GuiVisualsTab visuals) visuals.visible = !view.virtual();
            // The native green tick here only confirms that no physical replacement block is missing.
            if (child instanceof GuiSlot slot && slot.getRelativeX() == 64 && slot.getRelativeY() == 21) {
                slot.visible = !view.virtual();
            }
            if (child instanceof GuiDigitalSwitch toggle && toggle.getRelativeX() == 57) {
                if (view.virtual()) toggle.setTooltip(VeinControls.silkHint(view));
                else toggle.setTooltip(MekanismLang.MINER_SILK);
            }
        }
    }

    @Inject(method = "addGuiElements", at = @At("TAIL"))
    private void mekenthalpy$controls(CallbackInfo callback) {
        var machine = MinerBridge.of(getMenu().getTileEntity());
        var widgets = List.copyOf(children());
        for (var element : widgets) {
            if (element instanceof GuiDigitalSwitch toggle && toggle.getRelativeY() == 56
                    && (toggle.getRelativeX() == 38 || toggle.getRelativeX() == 57)) {
                addRenderableWidget(VeinControls.unavailable(toggle, machine::client, toggle.getRelativeX() == 38));
            }
        }
        addRenderableWidget(VeinControls.info(this, machine::client, false));
        addRenderableWidget(VeinControls.tab(this, getMenu(), 90));
    }
}
