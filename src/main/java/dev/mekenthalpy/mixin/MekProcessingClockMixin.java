package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekProcessing;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {TileEntityProgressMachine.class, TileEntityFactory.class}, remap = false)
abstract class MekProcessingClockMixin implements MekProcessing.NativeClock {
    @Override
    @Accessor("ticksRequired")
    public abstract int mekenthalpy$nativeDuration();

    @Inject(method = "getTicksRequired", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$effectiveDuration(CallbackInfoReturnable<Integer> callback) {
        var machine = (BlockEntity) (Object) this;
        if (machine.getLevel() != null && !machine.getLevel().isClientSide && !machine.isRemoved()) {
            var parts = MachineParts.get(machine);
            if (parts != null && parts.processing() != null) {
                callback.setReturnValue(parts.processing().ticks(callback.getReturnValueI()));
            }
        }
    }
}
