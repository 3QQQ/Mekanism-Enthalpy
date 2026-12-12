package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.RockMelterBlocks.Variant;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.common.registries.MekanismItems;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class RockMelterIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final String WORK = "mekenthalpy_rock_melting_lines";

    @GameTest(template = "phase2", timeoutTicks = 350)
    public static void continuousMeltingRecoversHeatAndIdleMeltingStartsCold(GameTestHelper test) {
        var tile = place(test, Variant.MACHINE);
        installRecovery(test, tile);
        for (String id : List.of("rock_melter", "heat_recovery_augment", "rock_melting/netherrack", "rock_melting/cobblestone")) {
            test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", id)).isPresent(),
                    "All default melting and crafting recipes must load");
        }
        feed(test, tile, 0, Items.NETHERRACK, 2);
        power(test, tile, 52_500);
        test.runAfterDelay(9, () -> {
            test.assertTrue(!tile.recoveredHeat(0) && tile.energyUsed() == 500 && tile.outputTank(0).isEmpty(),
                    "A cold start pays the nominal rate before any lava exists");
            test.runAfterDelay(58, () -> {
                test.assertTrue(tile.recoveredHeat(0) && tile.energyUsed() == 375 && tile.outputTank(0).getFluidAmount() == 125,
                        "The following matching batch may hold one waste-heat discount");
                test.runAfterDelay(60, () -> {
                    assertLava(test, tile, 0, 250);
                    test.assertTrue(tile.energy().getEnergy() == 0 && tile.getInventorySlots(null).get(1).isEmpty(),
                            "Two batches must cost exactly 30,000 plus 22,500 J");
                    var right = RelativeSide.RIGHT.getDirection(tile.getDirection());
                    var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), right);
                    test.assertTrue(port != null && port.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE) == 0
                                    && port.drain(250, FluidAction.SIMULATE).getAmount() == 250
                                    && tile.outputTank(0).getFluidAmount() == 250 && port.drain(250, FluidAction.EXECUTE).getAmount() == 250,
                            "The right-side capability must drain the exact lava without accepting external filling");
                    test.runAfterDelay(102, () -> {
                        feed(test, tile, 0, Items.NETHERRACK, 1);
                        power(test, tile, 30_000);
                        test.runAfterDelay(65, () -> {
                            assertLava(test, tile, 0, 125);
                            test.assertTrue(tile.energy().getEnergy() == 0, "A cooled batch must pay the entire cold budget");
                            test.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 245)
    public static void factoryLanesKeepIndependentHeatAndPauseAtTheSharedTankLimit(GameTestHelper test) {
        var tile = place(test, Variant.BASIC);
        installRecovery(test, tile);
        feed(test, tile, 0, Items.NETHERRACK, 2);
        feed(test, tile, 1, Items.COBBLESTONE, 1);
        feed(test, tile, 2, Items.COBBLESTONE, 1);
        int capacity = tile.outputPort().getCapacity();
        tile.outputPort().setStack(new FluidStack(Fluids.LAVA, capacity - 375));
        power(test, tile, 132_500);
        test.runAfterDelay(71, () -> {
            test.assertTrue(tile.lineCount() == 3 && tile.recoveredHeat(0) && !tile.recoveredHeat(1)
                            && tile.energyUsed() == 1_375 && tile.progressTicks(2) > 0,
                    "Only the hot lane may use recovery while all three lanes can reach the shared tank");
            test.runAfterDelay(55, () -> {
                int paid = tile.progressTicks(0);
                var bucket = tile.getInventorySlots(null).get(RockMelterTile.outputContainerIndex(tile.lineCount()));
                test.assertTrue(tile.outputPort().getFluidAmount() == capacity && paid > 0 && paid < 60 && tile.energyUsed() == 0
                                && tile.energy().getEnergy() == 22_500 - 375L * paid,
                        "A full shared outlet must pause the paid batch with no further fee");
                bucket.setStack(new ItemStack(Items.BUCKET));
                test.runAfterDelay(85, () -> {
                    test.assertTrue(bucket.getStack().is(Items.LAVA_BUCKET) && tile.outputPort().getFluidAmount() == capacity - 875
                                    && tile.energy().getEnergy() == 0 && tile.getInventorySlots(null).get(1).isEmpty(),
                            "The bucket must drain exactly 1,000 mB and release the one warm batch");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2")
    public static void oldMixedOutputSurvivesReadbackAndDrainsOneFluidAtATime(GameTestHelper test) {
        var tile = place(test, Variant.BASIC);
        tile.outputTank(0).setStack(new FluidStack(Fluids.LAVA, 600));
        tile.outputTank(1).setStack(EnthalpyFluids.GLOWSTONE.asStack(1_200));
        tile.outputTank(2).setStack(new FluidStack(Fluids.LAVA, 800));
        var level = test.getLevel();
        var registries = level.registryAccess();
        var copy = (RockMelterTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tile.saveWithFullMetadata(registries), registries);
        copy.setLevel(level);
        level.setBlockEntity(copy);

        var side = RelativeSide.RIGHT.getDirection(copy.getDirection());
        var port = level.getCapability(Capabilities.FluidHandler.BLOCK, copy.getBlockPos(), side);
        test.assertTrue(port != null && port.getTanks() == 1 && port.getTankCapacity(0) == 3 * tile.outputTank(0).getCapacity(),
                "Expose one outlet with the factory's full capacity");
        test.assertTrue(FluidStack.matches(port.drain(2_000, FluidAction.SIMULATE), new FluidStack(Fluids.LAVA, 1_400))
                        && port.getFluidInTank(0).getAmount() == 1_400,
                "Simulation must combine matching liquid across old tanks without moving it");
        test.assertTrue(FluidStack.matches(port.drain(2_000, FluidAction.EXECUTE), new FluidStack(Fluids.LAVA, 1_400))
                        && FluidStack.matches(port.drain(2_000, FluidAction.EXECUTE), EnthalpyFluids.GLOWSTONE.asStack(1_200))
                        && port.getFluidInTank(0).isEmpty(),
                "Both original fluids must drain completely without mixing");
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 170)
    public static void originalInstallersAndRegionReadPreserveAReservedWarmBatch(GameTestHelper test) {
        var source = place(test, Variant.MACHINE);
        installRecovery(test, source);
        feed(test, source, 0, Items.NETHERRACK, 2);
        power(test, source, 52_500);
        test.runAfterDelay(68, () -> {
            int paid = source.progressTicks(0);
            long stored = source.energy().getEnergy();
            var expected = work(test, source);
            test.assertTrue(paid > 0 && source.recoveredHeat(0) && stored == 22_500 - 375L * paid,
                    "The single machine must have a partially paid warm batch");
            var level = test.getLevel();
            var pos = source.getBlockPos();
            var owner = test.makeMockServerPlayerInLevel();
            NetworkRegistry.configureMockConnection(owner.connection.getConnection());
            owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
            var tiers = List.of(Variant.BASIC, Variant.ADVANCED, Variant.ELITE, Variant.ULTIMATE);
            var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER.asStack(), MekanismItems.ADVANCED_TIER_INSTALLER.asStack(),
                    MekanismItems.ELITE_TIER_INSTALLER.asStack(), MekanismItems.ULTIMATE_TIER_INSTALLER.asStack());
            try {
                for (int i = 0; i < tiers.size(); i++) {
                    var tier = tiers.get(i);
                    var installer = installers.get(i);
                    owner.setItemInHand(InteractionHand.MAIN_HAND, installer);
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                    test.assertTrue(installer.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction()
                            && level.getBlockState(pos).is(tier.block()), "Native MEK installation must reach " + tier);
                    var upgraded = (RockMelterTile) level.getBlockEntity(pos);
                    test.assertTrue(upgraded.lineCount() == tier.lines(), "The upgraded tier must have the MEK line count");
                    assertSnapshot(test, upgraded, expected, stored);
                    var bucket = upgraded.getInventorySlots(null).get(RockMelterTile.outputContainerIndex(tier.lines()));
                    if (i == 0) {
                        bucket.setStack(new ItemStack(Items.LAVA_BUCKET));
                    } else {
                        test.assertTrue(bucket.getStack().is(Items.LAVA_BUCKET), "The bucket must follow the shared outlet through upgrades");
                    }
                }
            } finally {
                level.getServer().getPlayerList().remove(owner);
            }

            level.getChunkSource().save(true);
            var region = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
            var saved = region.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                    .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                    .findFirst().orElseThrow();
            var readback = (RockMelterTile) BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
            readback.setLevel(level);
            assertSnapshot(test, readback, expected, stored);
            test.assertTrue(readback.getInventorySlots(null).getLast().getStack().is(Items.LAVA_BUCKET),
                    "The shared container must read back with the factory");
            level.setBlockEntity(readback);
            test.assertTrue(MachineUpgrades.removeAugment(readback, 0).is(EnthalpyItems.HEAT_RECOVERY_AUGMENT.get()),
                    "The recovered augment must remain removable after migration");
            test.runAfterDelay(65, () -> {
                assertLava(test, readback, 0, 250);
                test.assertTrue(readback.energy().getEnergy() == 0 && readback.getInventorySlots(null).get(1).isEmpty(),
                        "A reserved batch must complete at its quoted rate after disk load and augment removal");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 105)
    public static void nativeEnergyUpgradesStillPayTheRecipeFloor(GameTestHelper test) {
        var tile = place(test, Variant.MACHINE);
        tile.getComponent().addUpgrades(Upgrade.ENERGY, 8);
        feed(test, tile, 0, Items.NETHERRACK, 1);
        power(test, tile, 20_040);
        test.runAfterDelay(9, () -> {
            test.assertTrue(tile.energyUsed() == 334, "The 20,000 J batch floor must round up across 60 ticks");
            test.runAfterDelay(55, () -> {
                assertLava(test, tile, 0, 125);
                test.assertTrue(tile.energy().getEnergy() == 0, "Energy upgrade must still pay the per-batch floor");
                test.succeed();
            });
        });
    }

    private static RockMelterTile place(GameTestHelper test, Variant variant) {
        test.setBlock(MACHINE, variant.block());
        return test.getBlockEntity(MACHINE);
    }

    private static void installRecovery(GameTestHelper test, RockMelterTile tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, new ItemStack(EnthalpyItems.HEAT_RECOVERY_AUGMENT.get())) == InstallResult.INSTALLED,
                "The melter must allow the hardened component and one heat recovery augment");
    }

    private static void feed(GameTestHelper test, RockMelterTile tile, int line, Item item, int count) {
        var side = RelativeSide.LEFT.getDirection(tile.getDirection());
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side);
        test.assertTrue(port != null && port.getSlots() == tile.lineCount() && port.insertItem(line, new ItemStack(item, count), false).isEmpty(),
                "Each line must accept its recipe input through the left item capability");
    }

    private static void power(GameTestHelper test, RockMelterTile tile, long joules) {
        var port = test.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), Direction.UP);
        int fe = EnergyUnit.FORGE_ENERGY.convertToAsInt(joules);
        test.assertTrue(port != null && port.receiveEnergy(fe, false) == fe && tile.energy().getEnergy() == joules,
                "The native FE input must accept the entire test budget");
    }

    private static CompoundTag work(GameTestHelper test, RockMelterTile tile) {
        return tile.saveWithoutMetadata(test.getLevel().registryAccess()).getList(WORK, Tag.TAG_COMPOUND).getCompound(0);
    }

    private static void assertSnapshot(GameTestHelper test, RockMelterTile tile, CompoundTag expected, long stored) {
        assertLava(test, tile, 0, 125);
        test.assertTrue(work(test, tile).equals(expected) && tile.energy().getEnergy() == stored
                        && tile.getInventorySlots(null).get(1).getStack().is(Items.NETHERRACK)
                        && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.HEAT_RECOVERY_AUGMENT.get())
                        && MachineUpgrades.stats(tile).warmEnergyPerTick(500) == 375,
                "The tank, input, paid work, reserved heat, stored energy and installed augment must survive migration");
        for (int i = 1; i < tile.lineCount(); i++) {
            test.assertTrue(tile.outputTank(i).isEmpty() && tile.getInventorySlots(null).get(i + 1).isEmpty()
                    && tile.progressTicks(i) == 0 && !tile.recoveredHeat(i), "New lines must start empty and cold");
        }
    }

    private static void assertLava(GameTestHelper test, RockMelterTile tile, int line, int amount) {
        var fluid = tile.outputTank(line).getFluid();
        test.assertTrue(fluid.getFluid() == Fluids.LAVA && fluid.getAmount() == amount,
                "Line " + (line + 1) + " must contain exactly " + amount + " mB of lava");
    }
}
