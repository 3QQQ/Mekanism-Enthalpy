package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.ComponentPolicy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PackPolicyGameTest {
    @GameTest(template = "empty")
    public static void serverRulesRestrictNewPartsButKeepOlderInventoryRecoverable(GameTestHelper test) {
        if (!Boolean.getBoolean("mekenthalpy.checkPolicy")) {
            test.succeed();
            return;
        }
        var rules = ComponentPolicy.limits();
        test.assertTrue(rules.maxSlots() == 2 && !rules.specializations() && rules.speedLimit() == 1
                && rules.capacityLimit() == 16 && rules.minimumEnergy() == 0.85, "Load the sample Forge server settings");
        var location = new BlockPos(0, 1, 0);
        test.setBlock(location, ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("mekanism:crusher")));
        test.assertTrue(!MachineParts.get(test.getBlockEntity(location)).install(0, MekThermalPart.HARDENED.stack()), "Machine exclusion");
        test.setBlock(location, ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("mekanism:energized_smelter")));
        var parts = MachineParts.get(test.getBlockEntity(location));
        test.assertTrue(parts.install(0, MekThermalPart.RESONANT.stack()) && parts.visibleSockets() == 3,
                "Keep a component and two augment positions");
        test.assertTrue(!parts.install(1, MekThermalPart.BULK.stack()) && !parts.install(1, MekThermalPart.STORAGE_COIL.stack())
                        && !parts.install(1, MekThermalPart.TRANSFER_COIL.stack()) && !parts.install(3, MekThermalPart.SPEED.stack()),
                "Respect specializations, multiplier limit, part exclusion and position limit");
        test.assertTrue(parts.install(1, MekThermalPart.EFFICIENCY.stack()) && !parts.install(2, MekThermalPart.EFFICIENCY.stack()),
                "Keep the minimum energy fraction");
        parts.remove(1);
        test.assertTrue(parts.install(1, MekThermalPart.SPEED.stack()) && !parts.install(2, MekThermalPart.SPEED.stack()),
                "Respect the speed quantity cap");
        var oldSave = new CompoundTag();
        oldSave.put("first", MekThermalPart.ANTIMATTER.stack().save(new CompoundTag()));
        oldSave.put("augment_5", MekThermalPart.STORAGE_COIL.stack().save(new CompoundTag()));
        parts.deserializeNBT(oldSave);
        test.assertTrue(parts.visibleSockets() == 6 && parts.storageMultiplier() == 51 && !parts.remove(5).isEmpty()
                        && parts.visibleSockets() == 3 && !parts.install(5, MekThermalPart.STORAGE_COIL.stack()),
                "Old stock remains available without reopening restricted sockets");
        System.out.println("MKE_PACK_POLICY_OK slots=2 previous=5 capacity=51 recovered=true");
        test.succeed();
    }
}
