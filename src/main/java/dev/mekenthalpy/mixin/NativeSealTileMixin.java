package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeSealableSlot;
import mekanism.common.Mekanism;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityCombiner;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import mekanism.common.tile.prefab.TileEntityElectricMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class NativeSealTileMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$registerProcessingInputs(Holder<Block> block, BlockPos pos, BlockState state, CallbackInfo callback) {
        var tile = (TileEntityMekanism) (Object) this;
        if (block.unwrapKey().filter(key -> key.location().getNamespace().equals(Mekanism.MODID)
                || key.location().getNamespace().equals("mekenergistics") && MekanismMachineSupport.supports(tile)).isEmpty()) {
            return;
        }
        if (MekanismMachineSupport.isNativeFactory(tile) || MekanismMachineSupport.isNativeChemicalMachine(tile)
                || tile instanceof TileEntityElectricMachine || tile instanceof TileEntityPrecisionSawmill || tile instanceof TileEntityCombiner) {
            for (var slot : tile.getInventorySlots(null)) {
                if (slot instanceof InputInventorySlot && slot instanceof NativeSealableSlot sealable) {
                    sealable.mekenthalpy$enableSeal();
                }
            }
        }
    }
}
