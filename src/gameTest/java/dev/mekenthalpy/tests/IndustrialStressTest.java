package dev.mekenthalpy.tests;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpystressqa")
@PrefixGameTestTemplate(false)
public final class IndustrialStressTest {
    @GameTest(template = "phase2", batch = "industrialStress", timeoutTicks = 2000)
    public static void sixteenRunningFactories(GameTestHelper test) {
        BulkEjectionTest.industrialStress(test);
    }

    @GameTest(template = "phase2", batch = "steamStress", timeoutTicks = 750)
    public static void sixteenIndependentSteamNetworks(GameTestHelper test) {
        var level = test.getLevel();
        var sources = new java.util.ArrayList<dev.mekenthalpy.machine.CombustionDynamoTile>();
        var sinks = new java.util.ArrayList<dev.mekenthalpy.machine.CombustionDynamoTile>();
        for (int i = 0; i < 16; i++) {
            var start = test.absolutePos(new net.minecraft.core.BlockPos(1 + (i % 4) * 4, 8 + (i / 4) * 4, 1));
            var boiler = dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant.SOLID.block();
            var turbine = dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant.STEAM.block();
            level.setBlockAndUpdate(start, boiler.defaultBlockState());
            var source = (dev.mekenthalpy.machine.CombustionDynamoTile) level.getBlockEntity(start);
            var output = mekanism.api.RelativeSide.BACK.getDirection(source.getDirection());
            var end = start.relative(output, 5);
            level.setBlockAndUpdate(end, turbine.defaultBlockState());
            var sink = (dev.mekenthalpy.machine.CombustionDynamoTile) level.getBlockEntity(end);
            test.assertTrue(dev.mekenthalpy.upgrade.MachineUpgrades.installComponent(source, dev.mekenthalpy.item.EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult.INSTALLED, "Boiler integral");
            test.assertTrue(dev.mekenthalpy.upgrade.MachineUpgrades.installComponent(sink, dev.mekenthalpy.item.EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult.INSTALLED, "Turbine integral");
            test.assertTrue(dev.mekenthalpy.upgrade.MachineUpgrades.installAugment(source, 0, dev.mekenthalpy.item.EnthalpyItems.BOILER_AUGMENT.toStack()) == dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult.INSTALLED, "Boiler conversion");
            test.assertTrue(dev.mekenthalpy.upgrade.MachineUpgrades.installAugment(sink, 0, dev.mekenthalpy.item.EnthalpyItems.TURBINE_AUGMENT.toStack()) == dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult.INSTALLED, "Turbine conversion");
            for (int n=1; n<5; n++) level.setBlockAndUpdate(start.relative(output,n), mekanism.common.registries.MekanismBlocks.BASIC_PRESSURIZED_TUBE.get().defaultBlockState());
            source.water().setStack(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,450));
            source.getInventorySlots(null).getFirst().setStack(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL,2));
            sources.add(source);
            sinks.add(sink);
        }
        test.runAfterDelay(500, () -> {
            for (int i=0;i<sources.size();i++) {
                var source = sources.get(i);
                var sink = sinks.get(i);
                test.assertTrue(source.water().getFluidAmount() == 50 && source.steam().isEmpty() && source.energy().isEmpty()
                      && sink.steam().isEmpty() && sink.energy().getEnergy() == 12800, "Steam train " + i);
            }
            com.mojang.logging.LogUtils.getLogger().info("MKE_STEAM_STRESS_OK trains=16 tubes=64 coal=32 water=6400 steam=6400 joules=204800");
            test.succeed();
        });
    }
}
