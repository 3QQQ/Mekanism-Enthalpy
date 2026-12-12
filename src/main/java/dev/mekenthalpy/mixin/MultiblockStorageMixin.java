package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.BetterFusionStorage;
import java.util.function.Supplier;
import mekanism.common.lib.MekanismSavedData;
import mekanism.common.lib.multiblock.MultiblockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MultiblockManager.class, remap = false)
abstract class MultiblockStorageMixin {
    @WrapOperation(method = "createOrLoad", at = @At(value = "INVOKE",
            target = "Lmekanism/common/lib/MekanismSavedData;createSavedData(Ljava/util/function/Supplier;Ljava/lang/String;)Lmekanism/common/lib/MekanismSavedData;"))
    private MekanismSavedData mekenthalpy$loadReactorCache(Supplier<MekanismSavedData> factory, String name, Operation<MekanismSavedData> original) {
        return BetterFusionStorage.CACHE_NAME.equals(name) ? BetterFusionStorage.open(factory) : original.call(factory, name);
    }
}
