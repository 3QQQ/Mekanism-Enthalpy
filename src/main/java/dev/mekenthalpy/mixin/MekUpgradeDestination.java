package dev.mekenthalpy.mixin;

import java.util.function.Supplier;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.registration.impl.BlockRegistryObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AttributeUpgradeable.class, remap = false)
public interface MekUpgradeDestination {
    @Accessor("upgradeBlock")
    Supplier<BlockRegistryObject<?, ?>> mekenthalpy$destination();
}
