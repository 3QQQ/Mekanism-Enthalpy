package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class AugmentScopeTest {
    @GameTest(template = "phase2", timeoutTicks = 30)
    public static void scopesPrerequisitesAndConflictsResolveActiveSlotsWithoutLosingInstalledParts(GameTestHelper test) {
        var single = new BlockPos(1, 1, 1);
        test.setBlock(single, MekanismBlocks.ENERGIZED_SMELTER.get());
        TileEntityMekanism smelter = test.getBlockEntity(single);
        installComponent(test, smelter);
        var restricted = new ItemStack(Items.BLUE_DYE);
        var singleCatalogue = new MachineUpgrades.AugmentCatalogue(smelter);
        var factoryOnlyId = BuiltInRegistries.ITEM.getKey(Items.BLUE_DYE);
        test.assertTrue(singleCatalogue.entries().stream().noneMatch(entry -> entry.item().equals(factoryOnlyId)),
                "The compatibility page must omit factory-only parts on the explicitly listed single machine");
        test.assertTrue(MachineUpgrades.installAugment(smelter, 0, restricted) == InstallResult.WRONG_MACHINE
                        && restricted.getCount() == 1,
                "A factory-scope rule must reject even a single machine explicitly listed by the pack");

        var factoryPos = single.east(2);
        test.setBlock(factoryPos, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).get());
        TileEntityMekanism factory = test.getBlockEntity(factoryPos);
        long base = factory.getEnergyContainers(null).getFirst().getMaxEnergy();
        var factoryCatalogue = new MachineUpgrades.AugmentCatalogue(factory);
        test.assertTrue(option(factoryCatalogue, Items.BLUE_DYE).availability() == InstallResult.COMPONENT_REQUIRED,
                "A supported augment stays listed while its integral component is missing");
        installComponent(test, factory);
        test.assertTrue(option(factoryCatalogue, Items.BLUE_DYE).availability() == InstallResult.INSTALLED
                        && option(factoryCatalogue, Items.PINK_DYE).availability() == InstallResult.AUGMENT_REQUIRED,
                "Availability must distinguish an empty compatible slot from a missing prerequisite");
        var dependent = new ItemStack(Items.PINK_DYE);
        test.assertTrue(MachineUpgrades.installAugment(factory, 0, dependent) == InstallResult.AUGMENT_REQUIRED
                        && dependent.getCount() == 1
                        && MachineUpgrades.installAugment(factory, 2, restricted) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(factory, 0, dependent) == InstallResult.INSTALLED
                        && MachineUpgrades.stats(factory).activeAugmentMask() == 5
                        && MachineUpgrades.stats(factory).energyPerTick(100) == 68,
                "A bound process part must require its active factory prerequisite, even when it sits at a lower socket");
        test.assertTrue(option(factoryCatalogue, Items.PINK_DYE).installed() == 1
                        && option(factoryCatalogue, Items.GLOW_INK_SAC).availability() == InstallResult.AUGMENT_CONFLICT,
                "The catalogue must refresh installed counts and report the reverse conflict");
        var opposing = new ItemStack(Items.GLOW_INK_SAC);
        test.assertTrue(MachineUpgrades.installAugment(factory, 1, opposing) == InstallResult.AUGMENT_CONFLICT
                        && opposing.getCount() == 1,
                "A one-sided conflict must block installation from the reverse side without consuming the part");

        var level = test.getLevel();
        var pos = factory.getBlockPos();
        var saved = factory.saveWithFullMetadata(level.registryAccess());
        var restored = (TileEntityMekanism) BlockEntity.loadStatic(pos, factory.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(restored);
        test.assertTrue(MachineUpgrades.stats(restored).activeAugmentMask() == 5, "The dependency graph must restore both socket indices");
        var prerequisite = MachineUpgrades.removeAugment(restored, 2);
        test.assertTrue(MachineUpgrades.stats(restored).activeAugmentMask() == 0
                        && MachineUpgrades.stats(restored).energyPerTick(100) == 100
                        && MachineUpgrades.augment(restored, 0).is(Items.PINK_DYE)
                        && MachineUpgrades.installAugment(restored, 1, opposing) == InstallResult.AUGMENT_CONFLICT,
                "Losing a prerequisite must suspend its dependent without removing its physical conflict");
        var recoverable = MachineUpgrades.removeAugment(restored, 0);
        test.assertTrue(MachineUpgrades.installAugment(restored, 0, opposing) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(restored, 2, prerequisite) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(restored, 1, recoverable) == InstallResult.AUGMENT_CONFLICT
                        && recoverable.getCount() == 1,
                "The same declared conflict must apply in the original direction as well");
        var buffer = restored.getEnergyContainers(null).getFirst();
        test.assertTrue(buffer.getMaxEnergy() == base * 15 / 4
                        && MachineUpgrades.installAugment(restored, 1, EnthalpyItems.FACTORY_ENERGY_CAPACITY_AUGMENT.toStack())
                            == InstallResult.INSTALLED
                        && buffer.getMaxEnergy() == base * 9 / 2
                        && MachineUpgrades.stats(restored).energyPerTick(100) == 90,
                "Factory storage must affect the shared buffer, take the stronger augmentation, and preserve per-process efficiency");
        var restoredCatalogue = new MachineUpgrades.AugmentCatalogue(restored);
        test.assertTrue(option(restoredCatalogue, Items.BLUE_DYE).availability() == InstallResult.NO_FREE_SOCKET
                        && option(restoredCatalogue, EnthalpyItems.BULK_EJECTION_AUGMENT.get()).availability() == InstallResult.INSTALLED,
                "A full set of ordinary sockets must leave the dedicated ejection socket available");
        long stored = buffer.getMaxEnergy();
        buffer.setEnergy(stored);
        MachineUpgrades.removeAugment(restored, 1);
        test.assertTrue(buffer.getMaxEnergy() == base * 15 / 4 && buffer.getEnergy() == stored
                        && buffer.insert(1, Action.EXECUTE, AutomationType.EXTERNAL) == 1,
                "Removing the factory storage part must preserve the reserve and disallow further insertion");
        test.succeed();
    }

    private static MachineUpgrades.CompatibleAugment option(MachineUpgrades.AugmentCatalogue catalogue, ItemLike item) {
        var id = BuiltInRegistries.ITEM.getKey(item.asItem());
        return catalogue.entries().stream().filter(entry -> entry.item().equals(id)).findFirst().orElseThrow();
    }

    private static void installComponent(GameTestHelper test, TileEntityMekanism tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "The native machine must accept the actual three-slot component");
    }
}
