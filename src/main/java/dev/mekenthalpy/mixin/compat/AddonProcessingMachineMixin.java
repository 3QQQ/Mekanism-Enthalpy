package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.MeSingleMachine;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.jerry.mekmm.common.tile.machine.TileEntityPresser", "com.jerry.mekmm.common.tile.machine.TileEntityRecycler",
        "com.jerry.mekmm.common.tile.machine.TileEntityStamper", "com.jerry.mekmm.common.tile.machine.TileEntityReplicator",
        "com.jerry.mekmm.common.tile.machine.TileEntityChemicalReplicator", "com.jerry.mekmm.common.tile.machine.TileEntityFluidReplicator",
        "com.jerry.mekmm.common.tile.machine.TileEntityPlantingStation",
        "fr.iglee42.evolvedmekanism.tiles.machine.TileEntityAlloyer",
        "fr.iglee42.evolvedmekanism.tiles.machine.TileEntityFluidAlloyer",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericCombinerTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericSawmillTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericItemToChemicalTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToItemTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToChemicalTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericFluidToFluidTile"}, remap = false)
abstract class AddonProcessingMachineMixin {
    @WrapOperation(method = "getInitialEnergyContainers", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/MachineEnergyContainer;input(Lmekanism/common/tile/base/TileEntityMekanism;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/MachineEnergyContainer;"))
    private MachineEnergyContainer<?> mekenthalpy$createProcessingBuffer(TileEntityMekanism tile, IContentsListener listener,
            Operation<MachineEnergyContainer<?>> original) {
        // The ME subclass can report the base planting station as its holder. Use the placed block.
        if (!MeSingleMachine.supports(tile) && BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock())
                .equals(ResourceLocation.parse("mekmm:planting_station"))) {
            return original.call(tile, listener);
        }
        return new AugmentableMachineEnergy<>(tile, listener);
    }
}
