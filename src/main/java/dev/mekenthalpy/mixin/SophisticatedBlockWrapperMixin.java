package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import java.util.function.Supplier;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity$1", remap = false)
abstract class SophisticatedBlockWrapperMixin implements HoldingSupport.Slots {
    @Unique private BlockEntity mekenthalpy$storage;

    @Inject(method = "<init>(Lnet/p3pp3rf1y/sophisticatedstorage/block/StorageBlockEntity;Ljava/util/function/Supplier;Ljava/lang/Runnable;Ljava/lang/Runnable;IZ)V",
            at = @At("RETURN"), require = 0)
    private void mekenthalpy$bind(@Coerce BlockEntity storage, Supplier<?> save, Runnable render, Runnable changed, int slots,
                                  boolean flag, CallbackInfo callback) {
        mekenthalpy$storage = storage;
    }

    @Override public int mekenthalpy$slotHolding() {
        return HoldingSupport.level(mekenthalpy$storage);
    }
}
