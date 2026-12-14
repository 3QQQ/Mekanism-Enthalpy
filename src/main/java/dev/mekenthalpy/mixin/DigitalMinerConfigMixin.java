package dev.mekenthalpy.mixin;

import dev.mekenthalpy.client.VeinControls;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.VirtualMining;
import dev.mekenthalpy.miner.VirtualMining.Action;
import mekanism.client.gui.GuiFilterHolder;
import mekanism.client.gui.machine.GuiDigitalMinerConfig;
import mekanism.common.MekanismLang;
import mekanism.common.content.miner.MinerFilter;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.inventory.warning.WarningTracker.WarningType;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiDigitalMinerConfig.class, remap = false)
abstract class DigitalMinerConfigMixin extends GuiFilterHolder<MinerFilter<?>, TileEntityDigitalMiner,
        MekanismTileContainer<TileEntityDigitalMiner>> {
    @Unique private boolean mekenthalpy$veinLayout;

    protected DigitalMinerConfigMixin(MekanismTileContainer<TileEntityDigitalMiner> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // Let MEK build its screen, list, scrollbar, back button, new-filter button and inverse switch.
    // Branch immediately before the first replacement slot and the physical radius/height fields.
    @Inject(method = "addGuiElements", at = @At(value = "NEW", target = "mekanism/client/gui/element/slot/GuiSlot", ordinal = 0),
            cancellable = true)
    private void mekenthalpy$mineralControls(CallbackInfo ci) {
        var state = MinerBridge.of(getMenu().getTileEntity());
        addRenderableWidget(VeinControls.tab(this, getMenu(), 6));
        mekenthalpy$veinLayout = state.client().virtual();
        if (!mekenthalpy$veinLayout) return;
        addRenderableWidget(VeinControls.info(this, state::client, true));
        int menuId = getMenu().containerId;
        addRenderableWidget(VeinControls.choice(this, menuId, state::client, 19, Action.SOURCE));
        addRenderableWidget(VeinControls.choice(this, menuId, state::client, 71, Action.LAYER));
        addRenderableWidget(VeinControls.choice(this, menuId, state::client, 92, Action.SELECT));
        addRenderableWidget(VeinControls.choice(this, menuId, state::client, 92, Action.READ_CORE));
        addRenderableWidget(VeinControls.choice(this, menuId, state::client, 135, Action.CALIBRATE));
        for (int i = 0; i < 4; i++) addRenderableWidget(VeinControls.preview(this, state::client, i));
        trackWarning(WarningType.FILTER_HAS_BLACKLISTED_ELEMENT, () -> getFilterManager().anyEnabledMatch(MinerFilter::hasBlacklistedElement));
        ci.cancel();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (mekenthalpy$veinLayout != MinerBridge.of(getMenu().getTileEntity()).client().virtual()) rebuildWidgets();
    }

    @Inject(method = "drawForegroundText", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$mineralLabels(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (!mekenthalpy$veinLayout) return;
        super.drawForegroundText(graphics, mouseX, mouseY);
        renderTitleTextWithOffset(graphics, 14);
        var v = MinerBridge.of(getMenu().getTileEntity()).client();
        if (!v.source().switchable() || v.remote()) {
            drawScreenText(graphics, VirtualMining.text(v.source().bound() ? "fixed_source" : "source", v.source().title()), 5);
        }
        drawScreenText(graphics, v.outsideRange() ? VirtualMining.text("local_distance").withStyle(net.minecraft.ChatFormatting.RED) : v.deposit(), 21);
        drawScreenText(graphics, v.outsideRange() ? v.rangeDetails() : v.stock(), 32);
        var price = EnergyDisplay.of(v.energy()).getTextComponent();
        if (!v.outsideRange()) drawScreenText(graphics, v.energy() == 0 || !"idle".equals(v.status()) ? VirtualMining.text(v.status())
                : v.effects().batches() > 1 ? VirtualMining.text("cycle_quote", v.effects().batches(), price)
                : VirtualMining.text(v.ie() ? "per_bucket" : "per_batch", price), 43);
        if (v.ie() && !v.outsideRange()) {
            drawScreenText(graphics, VirtualMining.text(v.source().minerals().size() > 1 ? "mix_mode" : "bucket"), 59);
            if (v.remote()) drawScreenText(graphics, VirtualMining.text("remote"), 80);
            else if (v.source().bound() || v.source().regional()) drawScreenText(graphics, VirtualMining.text(v.source().bound() ? "local" : "area"), 80);
        }
        drawScreenText(graphics, MekanismLang.MINER_INVERSE.translate(), 36, 102);
        ci.cancel();
    }
}
