package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.client.FactorySortingTab;
import mekanism.client.gui.element.tab.GuiSortingTab;
import mekanism.common.tile.factory.TileEntityFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GuiSortingTab.class, remap = false)
abstract class FactorySortingTabMixin {
    @WrapOperation(method = "drawBackground", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/factory/TileEntityFactory;isSorting()Z"))
    private boolean mekenthalpy$readSorting(TileEntityFactory<?> nativeFactory, Operation<Boolean> original) {
        return (Object) this instanceof FactorySortingTab tab ? tab.isSorting() : original.call(nativeFactory);
    }
}
