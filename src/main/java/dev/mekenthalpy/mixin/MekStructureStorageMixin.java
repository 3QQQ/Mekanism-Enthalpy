package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.BfrCacheStorage;
import java.util.function.Supplier;
import mekanism.common.lib.MekanismSavedData;
import mekanism.common.lib.multiblock.MultiblockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = MultiblockManager.class, remap = false)
abstract class MekStructureStorageMixin {
    @Redirect(method = "createOrLoad", at = @At(value = "INVOKE",
            target = "Lmekanism/common/lib/MekanismSavedData;createSavedData(Ljava/util/function/Supplier;Ljava/lang/String;)Lmekanism/common/lib/MekanismSavedData;"))
    private <T extends MekanismSavedData> T mekenthalpy$loadGeneratorStorage(Supplier<T> factory, String name) {
        return BfrCacheStorage.NAME.equals(name) ? BfrCacheStorage.open(factory) : MekanismSavedData.createSavedData(factory, name);
    }
}

