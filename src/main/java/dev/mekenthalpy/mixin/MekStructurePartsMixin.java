package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekStructureParts;
import mekanism.common.lib.multiblock.MultiblockData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = MultiblockData.class, remap = false)
abstract class MekStructurePartsMixin implements MekStructureParts.Carrier {
    @Unique private final MekStructureParts mekenthalpy$structureParts = new MekStructureParts((MultiblockData) (Object) this);

    @Override
    public MekStructureParts mekenthalpy$structureParts() {
        return mekenthalpy$structureParts;
    }
}

