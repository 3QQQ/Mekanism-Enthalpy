package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper", remap = false)
abstract class SophisticatedBackpackMixin implements HoldingSupport.Slots {
    @Shadow public abstract ItemStack getBackpack();

    @Override public int mekenthalpy$slotHolding() {
        return HoldingSupport.level(getBackpack());
    }
}
