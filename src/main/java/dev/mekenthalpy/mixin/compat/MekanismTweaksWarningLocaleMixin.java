package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import mekanism.client.gui.element.tab.GuiWarningTab;
import mekanism.common.inventory.warning.IWarningTracker;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GuiWarningTab.class, remap = false)
abstract class MekanismTweaksWarningLocaleMixin {
    @WrapOperation(method = "updateTooltip", at = @At(value = "INVOKE",
            target = "Lmekanism/common/inventory/warning/IWarningTracker;getWarnings()Ljava/util/List;"))
    private List<Component> mekenthalpy$translateEnergyUpgradeWarning(IWarningTracker tracker, Operation<List<Component>> original) {
        var warnings = original.call(tracker);
        if (!ModList.get().isLoaded("mekanismtweaks")) return warnings;
        return warnings.stream().map(warning -> warning.getSiblings().isEmpty() && warning.getString().equals("Insert Energy Upgrades!")
                ? Component.translatable("gui.mekenthalpy.mekanismtweaks.add_energy_upgrades").setStyle(warning.getStyle()) : warning).toList();
    }
}
