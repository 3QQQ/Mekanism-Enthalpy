package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.BetterFusionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "igentuman.bfr.common.BetterFusionReactor", remap = false)
abstract class BetterFusionCacheNameMixin {
    @ModifyArg(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lmekanism/common/lib/multiblock/MultiblockManager;<init>(Ljava/lang/String;Ljava/util/function/Supplier;Ljava/util/function/Supplier;)V"), index = 0)
    private static String mekenthalpy$useSeparateReactorStorage(String name) {
        return name.equals("fusionReactor") ? BetterFusionStorage.CACHE_NAME : name;
    }
}
