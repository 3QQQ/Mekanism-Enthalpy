package dev.mekenthalpy.mixin.compat;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "mekanism.common.content.transporter.TransporterManager$InventoryInfo", remap = false)
public interface TransporterInventoryAccessor {
    @Accessor("inventory")
    ItemStack[] mekenthalpy$items();

    @Accessor("actualStackSizes")
    int[] mekenthalpy$actualCounts();

    @Accessor("stackSizes")
    int[] mekenthalpy$predictedCounts();
}
