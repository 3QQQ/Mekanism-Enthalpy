package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.CultivationBlocks;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.AquaticEntanglerTile;
import dev.mekenthalpy.machine.BatchComposterTile;
import dev.mekenthalpy.machine.FarmingDeviceBlocks;
import dev.mekenthalpy.machine.HarvestDeviceBlocks;
import dev.mekenthalpy.machine.SoilInfuserTile;
import dev.mekenthalpy.material.OrganicResources;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FarmingDeviceTest {
    private static final String COMPOST_WORK = "mekenthalpy_batch_compost";

    @GameTest(template = "phase2", batch = "mixedComposting", timeoutTicks = 450)
    public static void nineInputsKeepTheirWeightedBatchAndPartialStateAcrossBackpressure(GameTestHelper test) {
        var world = test.getLevel();
        var pos = origin(test, 56);
        var tile = (BatchComposterTile) place(world, pos, FarmingDeviceBlocks.COMPOSTER.get());
        tile.getConfig().getConfig(TransmissionType.ITEM).setEjecting(false);
        var input = world.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(tile.getDirection()));
        test.assertTrue(input != null && input.getSlots() == 9 && input.insertItem(0, new ItemStack(Items.STONE), false).is(Items.STONE),
                "The MEK input capability must expose nine eligible-only slots");
        for (int i = 0; i < 9; i++) {
            test.assertTrue(input.insertItem(i, new ItemStack(i < 5 ? Items.WHEAT : Items.WHEAT_SEEDS, 2), false).isEmpty(),
                    "Native compostable ingredients must fit their slots");
        }
        test.runAfterDelay(120, () -> {
            test.assertTrue(tile.compostUnits() == 4_450 && input.getStackInSlot(0).getCount() == 1,
                    "First cycle must consume one per slot, giving 4450 weighted points, got " + tile.compostUnits());
            test.runAfterDelay(50, () -> {
                tile.getInventorySlots(null).getLast().setStack(OrganicResources.COMPOST.toStack(64));
                var expected = work(world, tile);
                var restored = (BatchComposterTile) readBack(world, tile);
                world.setBlockEntity(restored);
                test.runAfterDelay(30, () -> {
                    var slots = restored.getInventorySlots(null);
                    test.assertTrue(expected.getInt("elapsed") == 50 && work(world, restored).equals(expected)
                                    && slots.getFirst().getCount() == 1 && slots.getLast().getCount() == 64,
                            "Blocked preserved progress and original inventory must read back intact");
                    slots.getLast().setStack(ItemStack.EMPTY);
                    test.runAfterDelay(70, () -> {
                        test.assertTrue(restored.compostUnits() == 1_900 && slots.getLast().getCount() == 1
                                        && slots.subList(0, 9).stream().allMatch(slot -> slot.isEmpty()),
                                "The second cycle must yield one compost and conserve the 1900 point remainder");
                        var outlet = RelativeSide.BACK.getDirection(restored.getDirection());
                        world.setBlockAndUpdate(pos.relative(outlet), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
                        var chestPos = pos.relative(outlet, 2);
                        world.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
                        var chest = (ChestBlockEntity) world.getBlockEntity(chestPos);
                        restored.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
                        test.runAfterDelay(95, () -> {
                            test.assertTrue(chest.countItem(OrganicResources.COMPOST.get()) == 1 && slots.getLast().isEmpty(),
                                    "A real MEK logistical transporter must deliver the one compost");
                            test.succeed();
                        });
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "compostContribution", timeoutTicks = 150)
    public static void datapackCropsAndNativeSpeedSettleAndDismantlingKeepsTheirTotal(GameTestHelper test) {
        var world = test.getLevel();
        var pos = origin(test, 64);
        var tile = (BatchComposterTile) place(world, pos, FarmingDeviceBlocks.COMPOSTER.get());
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED, "Composter accepts its hardening");
        tile.getComponent().addUpgrades(Upgrade.SPEED, 8);
        tile.getInventorySlots(null).get(0).setStack(EnthalpyItems.BARLEY.toStack());
        tile.getInventorySlots(null).get(1).setStack(EnthalpyItems.RICE.toStack());
        tile.getInventorySlots(null).get(2).setStack(EnthalpyItems.AMARANTH.toStack());
        test.runAfterDelay(25, () -> {
            test.assertTrue(tile.compostUnits() == 1_950
                            && tile.getInventorySlots(null).subList(0, 3).stream().allMatch(slot -> slot.isEmpty()),
                    "The three registered crop mappings must complete at boosted throughput");
            var drops = Block.getDrops(tile.getBlockState(), world, pos, tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
            test.assertTrue(drops.size() == 1 && drops.getFirst().save(world.registryAccess()) instanceof CompoundTag item
                            && item.getCompound("components").getCompound("mekenthalpy:compost_work").equals(work(world, tile)),
                    "Dismantling carries exactly one copy of the stored contribution and elapsed work");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "soilGrowthCost", timeoutTicks = 124, skyAccess = true)
    public static void soilInfuserChargesOnlyForActualNativeGrowthAndKeepsEnergyAcrossSave(GameTestHelper test) {
        var world = test.getLevel();
        var pos = origin(test, 72);
        var tile = (SoilInfuserTile) place(world, pos, FarmingDeviceBlocks.SOIL_INFUSER.get());
        var valid = crop(world, pos.east(), true, 0);
        var vanilla = crop(world, pos.west(), false, 0);
        var ripe = crop(world, pos.north(), true, 7);
        tile.energy().setEnergy(160);
        var grantGrowth = new AtomicBoolean(false);
        Consumer<CropGrowEvent.Pre> rule = event -> {
            if (event.getLevel() == world && (event.getPos().equals(valid) || event.getPos().equals(vanilla))) {
                event.setResult(grantGrowth.get() ? CropGrowEvent.Pre.Result.GROW : CropGrowEvent.Pre.Result.DO_NOT_GROW);
            }
        };
        int randomTicks = world.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, world.getServer());
        NeoForge.EVENT_BUS.addListener(rule);
        test.runAfterDelay(32, () -> {
            try {
                test.assertTrue(age(world, valid) == 0 && tile.energy().getEnergy() == 160 && tile.energyUsed() == 0,
                        "Denied native growth must automatically refund the entire reservation");
                grantGrowth.set(true);
                test.runAfterDelay(20, () -> {
                    try {
                        test.assertTrue(age(world, valid) == 1 && age(world, vanilla) == 0 && age(world, ripe) == 7
                                        && tile.energy().getEnergy() == 80,
                                "Exactly one eligible growth should cost 80 J, got " + tile.energy().getEnergy());
                        tile.setControlType(RedstoneControl.HIGH);
                        var restored = (SoilInfuserTile) readBack(world, tile);
                        world.setBlockEntity(restored);
                        test.runAfterDelay(26, () -> {
                            try {
                                test.assertTrue(restored.energy().getEnergy() == 80 && restored.energyUsed() == 0
                                                && restored.getControlType() == RedstoneControl.HIGH
                                                && age(world, valid) == 1,
                                        "Energy and redstone state must read back while an unpowered high-mode machine pauses");
                                test.succeed();
                            } finally {
                                clearGrowthRule(world, rule, randomTicks);
                            }
                        });
                    } catch (RuntimeException | Error failure) {
                        clearGrowthRule(world, rule, randomTicks);
                        throw failure;
                    }
                });
            } catch (RuntimeException | Error failure) {
                clearGrowthRule(world, rule, randomTicks);
                throw failure;
            }
        });
    }

    @GameTest(template = "phase2", batch = "soilCableAndRadius", timeoutTicks = 125, skyAccess = true)
    public static void radialAugmentReachesAnOuterCropUsingOneMeasuredMekCableCharge(GameTestHelper test) {
        var world = test.getLevel();
        var pos = origin(test, 80);
        var tile = (SoilInfuserTile) place(world, pos, FarmingDeviceBlocks.SOIL_INFUSER.get());
        var far = crop(world, pos.east(3), true, 0);
        var cubePos = pos.south(2);
        world.setBlockAndUpdate(cubePos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) world.getBlockEntity(cubePos);
        var energy = cube.getConfig().getConfig(TransmissionType.ENERGY);
        var side = RelativeSide.fromDirections(cube.getDirection(), Direction.NORTH);
        energy.setDataType(DataType.OUTPUT, side);
        cube.getConfig().sideChanged(TransmissionType.ENERGY, side);
        energy.setEjecting(true);
        cube.getEnergyContainer().setEnergy(80);
        world.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_UNIVERSAL_CABLE.get().defaultBlockState());
        Consumer<CropGrowEvent.Pre> rule = event -> {
            if (event.getLevel() == world && event.getPos().equals(far)) {
                event.setResult(CropGrowEvent.Pre.Result.GROW);
            }
        };
        int randomTicks = world.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, world.getServer());
        NeoForge.EVENT_BUS.addListener(rule);
        test.runAfterDelay(40, () -> {
            try {
                test.assertTrue(age(world, far) == 0 && tile.energy().getEnergy() == 80 && cube.getEnergyContainer().getEnergy() == 0,
                        "The entire energy payment must arrive from the actual cable while the outer crop stays out of range");
                test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                                == MachineUpgrades.InstallResult.INSTALLED
                                && MachineUpgrades.installAugment(tile, 0, EnthalpyItems.RADIAL_ENHANCEMENT_AUGMENT.toStack())
                                == MachineUpgrades.InstallResult.INSTALLED && MachineUpgrades.stats(tile).areaRadiusBonus() == 2,
                        "The specialization must increase the active range by two");
                test.runAfterDelay(24, () -> {
                    try {
                        test.assertTrue(age(world, far) == 1 && tile.energy().getEnergy() == 0,
                                "The radius upgrade must grow the outer crop once using the one cable charge");
                        test.succeed();
                    } finally {
                        clearGrowthRule(world, rule, randomTicks);
                    }
                });
            } catch (RuntimeException | Error failure) {
                clearGrowthRule(world, rule, randomTicks);
                throw failure;
            }
        });
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var at = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(at);
        return new BlockPos(chunk.getMinBlockX() + 7, at.getY() + height, chunk.getMinBlockZ() + 8);
    }

    @GameTest(template = "phase2", batch = "radialFishingWater", timeoutTicks = 65)
    public static void radialEnhancementCountsAdditionalWaterInTheNextFishingCycle(GameTestHelper test) {
        var world = test.getLevel();
        var pos = origin(test, 88);
        var center = pos.north(2);
        for (var at : BlockPos.betweenClosed(center.offset(-5, -1, -5), center.offset(5, 1, 5))) {
            world.setBlock(at, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var at : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            world.setBlock(at, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (var at : BlockPos.betweenClosed(center.offset(3, 0, -2), center.offset(4, 0, 2))) {
            world.setBlock(at, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var basic = fishingWithIntegral(world, pos);
        test.runAfterDelay(9, () -> {
            int initial = fishingDuration(world, basic);
            test.assertTrue(initial > 0, "The same near pond must let the basic machine start a cycle");
            world.removeBlock(pos, false);
            var radial = fishingWithIntegral(world, pos);
            test.assertTrue(MachineUpgrades.installAugment(radial, 0, EnthalpyItems.RADIAL_ENHANCEMENT_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED,
                    "The fishing basin must also accept radial enhancement");
            test.runAfterDelay(9, () -> {
                int widened = fishingDuration(world, radial);
                test.assertTrue(widened > 0 && widened < initial,
                        "Additional source water outside the basic sample must speed up the next cycle, got " + initial + " to " + widened);
                test.succeed();
            });
        });
    }

    private static AquaticEntanglerTile fishingWithIntegral(ServerLevel world, BlockPos pos) {
        var tile = (AquaticEntanglerTile) place(world, pos, HarvestDeviceBlocks.FISHER.get());
        MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        tile.getInventorySlots(null).getFirst().setStack(HarvestDeviceBlocks.AQUACHOW.toStack());
        return tile;
    }

    private static int fishingDuration(ServerLevel world, AquaticEntanglerTile tile) {
        return tile.saveWithoutMetadata(world.registryAccess()).getCompound("mekenthalpy_fishing_work").getInt("duration");
    }

    private static BlockEntity place(ServerLevel world, BlockPos at, Block block) {
        world.setBlockAndUpdate(at, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return world.getBlockEntity(at);
    }

    private static BlockPos crop(ServerLevel world, BlockPos soil, boolean fertile, int age) {
        world.setBlockAndUpdate(soil, (fertile ? CultivationBlocks.TILLED_SOIL.get() : Blocks.FARMLAND)
                .defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        var crop = soil.above();
        world.setBlockAndUpdate(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age));
        world.setBlockAndUpdate(crop.above(), Blocks.GLOWSTONE.defaultBlockState());
        return crop;
    }

    private static int age(ServerLevel world, BlockPos key) {
        return world.getBlockState(key).getValue(CropBlock.AGE);
    }

    private static void clearGrowthRule(ServerLevel world, Consumer<CropGrowEvent.Pre> rule, int randomTicks) {
        NeoForge.EVENT_BUS.unregister(rule);
        world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(randomTicks, world.getServer());
    }

    private static CompoundTag work(ServerLevel world, BatchComposterTile tile) {
        return tile.saveWithoutMetadata(world.registryAccess()).getCompound(COMPOST_WORK);
    }

    private static BlockEntity readBack(ServerLevel world, BlockEntity tile) {
        return BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tile.saveWithFullMetadata(world.registryAccess()),
                world.registryAccess());
    }
}
