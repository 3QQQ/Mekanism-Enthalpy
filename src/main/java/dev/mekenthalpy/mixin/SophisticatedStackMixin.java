package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.item.StackStorageWrapper", remap = false)
abstract class SophisticatedStackMixin implements HoldingSupport.Slots {
    @Shadow @Final private ItemStack storageStack;

    @Override public int mekenthalpy$slotHolding() {
        return storageStack == null ? 0 : HoldingSupport.level(storageStack);
    }
}
