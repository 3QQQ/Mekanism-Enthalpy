package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.ColdFormerBlocks.Variant;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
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
public final class ColdFormerIntegrationTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final long BASALT_ENERGY = 3_600;
    private static final long ICE_ENERGY = 2_400;

    @GameTest(template = "phase2", timeoutTicks = 140)
    public static void waterAndReusableMoldUseTheNativeFluidAndItemPorts(GameTestHelper test) {
        var tile = place(test, Variant.MACHINE);
        for (String id : List.of("cold_former", "forming_mold", "cold_forming/basalt", "cold_forming/ice")) {
            test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", id)).isPresent(),
                    "The machine, mold and both physical recipes must be registered");
        }
        var tank = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), RelativeSide.BACK.getDirection(tile.getDirection()));
        var input = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), RelativeSide.LEFT.getDirection(tile.getDirection()));
        var mold = new ItemStack(EnthalpyItems.FORMING_MOLD.get());
        test.assertTrue(input != null && input.insertItem(0, new ItemStack(Items.GRAVEL), false).is(Items.GRAVEL)
                        && input.insertItem(0, mold, false).isEmpty(),
                "Only a recipe's mold may enter the left slot");
        var nearBatch = new FluidStack(Fluids.WATER, 999);
        test.assertTrue(tank != null && tank.getTanks() == 1 && tank.fill(nearBatch, FluidAction.SIMULATE) == 999
                        && tile.liquid().isEmpty() && tank.fill(nearBatch, FluidAction.EXECUTE) == 999,
                "The rear capability must simulate without changing the tank and accept 999 mB");
        tile.energy().setEnergy(ICE_ENERGY);

        test.runAfterDelay(9, () -> {
            test.assertTrue(tile.progressTicks(0) == 0 && tile.energy().getEnergy() == ICE_ENERGY,
                    "Water below a full dose must leave all energy and progress untouched");
            test.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE) == 1,
                    "The last mB must complete the input");
            test.runAfterDelay(85, () -> {
                var front = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), RelativeSide.FRONT.getDirection(tile.getDirection()));
                test.assertTrue(front != null && ItemStack.matches(front.extractItem(0, 1, false), new ItemStack(Items.ICE))
                                && ItemStack.matches(tile.getInventorySlots(null).getFirst().getStack(), mold)
                                && tile.energy().getEnergy() == 0 && tile.liquid().isEmpty(),
                        "The batch must use exactly 1,000 mB and 2,400 J and preserve the reusable mold");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 70)
    public static void factoryBucketWaitsForACompatibleTankAndReturnsTheContainer(GameTestHelper test) {
        var tile = place(test, Variant.BASIC);
        var slot = tile.getInventorySlots(null).get(ColdFormerTile.inletContainerIndex(tile.lineCount()));
        slot.setStack(new ItemStack(Items.WATER_BUCKET));
        tile.liquid().setStack(new FluidStack(Fluids.LAVA, 250));
        test.runAfterDelay(4, () -> {
            test.assertTrue(slot.getStack().is(Items.WATER_BUCKET) && tile.liquid().getFluid().getFluid() == Fluids.LAVA
                            && tile.liquid().getFluidAmount() == 250,
                    "An incompatible filled bucket and the existing lava must both stay intact");
            tile.liquid().setEmpty();
            test.runAfterDelay(4, () -> {
                test.assertTrue(slot.getStack().is(Items.BUCKET) && slot.getCount() == 1
                                && FluidStack.matches(tile.liquid().getFluid(), new FluidStack(Fluids.WATER, 1_000)),
                        "The matching shared inlet must take exactly one bucket and return it to the same slot");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 166)
    public static void theSharedMoltenFeedAndBlockedOutputsAreSettledExactlyOnce(GameTestHelper test) {
        var tile = place(test, Variant.ULTIMATE);
        fitMold(tile);
        tile.energy().setEnergy(9 * BASALT_ENERGY);
        var rear = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), RelativeSide.BACK.getDirection(tile.getDirection()));
        test.assertTrue(rear != null && rear.getTanks() == 1 && rear.getTankCapacity(0) == 72_000
                        && rear.fill(new FluidStack(Fluids.LAVA, 2_000), FluidAction.EXECUTE) == 2_000,
                "The native rear port must expose a single 72,000 mB tank");
        tile.getInventorySlots(null).get(outputIndex(8)).setStack(new ItemStack(Items.BASALT, 64));
        test.runAfterDelay(12, () -> {
            int paid = tile.progressTicks(0);
            test.assertTrue(paid > 0 && tile.progressTicks(8) == 0 && tile.energyUsed() == 480,
                    "Eight funded and unobstructed lines must advance together");
            tile.getInventorySlots(null).get(outputIndex(0)).setStack(new ItemStack(Items.BASALT, 64));
            test.runAfterDelay(62, () -> {
                for (int i = 1; i < 8; i++) {
                    assertBasalt(test, tile, i);
                }
                test.assertTrue(tile.progressTicks(0) == paid && tile.progressTicks(8) == 0 && tile.liquid().getFluidAmount() == 250
                                && tile.energy().getEnergy() == 2 * BASALT_ENERGY - 60L * paid,
                        "Blocked lines must retain their own paid work and leave the other lines running");
                tile.getInventorySlots(null).get(outputIndex(0)).setStack(ItemStack.EMPTY);
                tile.getInventorySlots(null).get(outputIndex(8)).setStack(ItemStack.EMPTY);
                test.assertTrue(rear.fill(new FluidStack(Fluids.LAVA, 250), FluidAction.EXECUTE) == 250,
                        "Exactly one more batch of lava must be admitted");
                test.runAfterDelay(65, () -> {
                    for (int i = 0; i < 9; i++) {
                        assertBasalt(test, tile, i);
                    }
                    test.assertTrue(tile.energy().getEnergy() == 0 && tile.liquid().isEmpty()
                                    && tile.getInventorySlots(null).getFirst().getStack().is(EnthalpyItems.FORMING_MOLD.get()),
                            "Nine batches must finish with 2,250 mB and 32,400 J spent and the mold intact");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 170)
    public static void upgradesAndRegionReadPreservePaidCoolingAndTheNextBatchUsesTheNewRate(GameTestHelper test) {
        var single = place(test, Variant.MACHINE);
        fitMold(single);
        test.assertTrue(MachineUpgrades.installComponent(single, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()))
                == InstallResult.INSTALLED, "The former must accept the hardened component");
        single.liquid().setStack(new FluidStack(Fluids.LAVA, 250));
        single.energy().setEnergy(BASALT_ENERGY);

        test.runAfterDelay(13, () -> {
            int paid = single.progressTicks(0);
            long remaining = single.energy().getEnergy();
            test.assertTrue(paid > 0 && paid < 60 && remaining == BASALT_ENERGY - 60L * paid,
                    "The first batch must start paying at 60 J before an augment change");
            test.assertTrue(MachineUpgrades.installAugment(single, 0, new ItemStack(EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.get()))
                    == InstallResult.INSTALLED, "The former must accept energy efficiency");

            var pos = single.getBlockPos();
            var player = test.makeMockServerPlayerInLevel();
            NetworkRegistry.configureMockConnection(player.connection.getConnection());
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
            ColdFormerTile upgraded;
            try {
                var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER.asStack(), MekanismItems.ADVANCED_TIER_INSTALLER.asStack(),
                        MekanismItems.ELITE_TIER_INSTALLER.asStack(), MekanismItems.ULTIMATE_TIER_INSTALLER.asStack());
                var tiers = List.of(Variant.BASIC, Variant.ADVANCED, Variant.ELITE, Variant.ULTIMATE);
                for (int i = 0; i < tiers.size(); i++) {
                    var installer = installers.get(i);
                    player.setItemInHand(InteractionHand.MAIN_HAND, installer);
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                    test.assertTrue(installer.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                                    && test.getLevel().getBlockState(pos).is(tiers.get(i).block()),
                            "The native installer must move to the planned factory tier");
                    var current = (ColdFormerTile) test.getLevel().getBlockEntity(pos);
                    assertStored(test, current, paid, remaining);
                    test.assertTrue(current.lineCount() == tiers.get(i).lines() && current.liquid().getCapacity() == 8_000 * current.lineCount(),
                            "A factory must get the new tier count and its shared capacity");
                    var bucket = current.getInventorySlots(null).get(ColdFormerTile.inletContainerIndex(current.lineCount()));
                    if (i == 0) {
                        bucket.setStack(new ItemStack(Items.BUCKET));
                    } else {
                        test.assertTrue(bucket.getStack().is(Items.BUCKET), "Upgrade must move the inlet container past the new output lanes");
                    }
                }
                upgraded = (ColdFormerTile) test.getLevel().getBlockEntity(pos);
            } finally {
                test.getLevel().getServer().getPlayerList().remove(player);
            }

            var restored = readRegion(test, upgraded);
            assertStored(test, restored, paid, remaining);
            test.assertTrue(restored.getInventorySlots(null).get(ColdFormerTile.inletContainerIndex(restored.lineCount())).getStack().is(Items.BUCKET),
                    "The inlet container must survive region readback alongside the pending batch");
            test.getLevel().setBlockEntity(restored);
            test.runAfterDelay(60, () -> {
                assertBasalt(test, restored, 0);
                test.assertTrue(restored.energy().getEnergy() == 0 && restored.liquid().isEmpty(),
                        "The restored batch must close at its original locked rate");
                restored.liquid().setStack(new FluidStack(Fluids.LAVA, 250));
                restored.energy().setEnergy(2_880);
                test.runAfterDelay(65, () -> {
                    int made = 0;
                    for (int i = 0; i < restored.lineCount(); i++) {
                        made += restored.getInventorySlots(null).get(outputIndex(i)).getCount();
                    }
                    test.assertTrue(made == 2 && restored.energy().getEnergy() == 0 && restored.liquid().isEmpty(),
                            "The next batch must use the 48 J discounted rate and one dose of lava");
                    test.succeed();
                });
            });
        });
    }

    private static void assertStored(GameTestHelper test, ColdFormerTile tile, int ticks, long energy) {
        test.assertTrue(tile.progressTicks(0) == ticks && tile.energy().getEnergy() == energy
                        && tile.liquid().getFluidAmount() == 250 && tile.getInventorySlots(null).getFirst().getStack().is(EnthalpyItems.FORMING_MOLD.get())
                        && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.get()),
                "Upgrade or load must preserve the mold, liquid, energy, paid ticks and augment");
        for (int i = 1; i < tile.lineCount(); i++) {
            test.assertTrue(tile.progressTicks(i) == 0 && tile.getInventorySlots(null).get(outputIndex(i)).isEmpty(),
                    "New lines must begin empty");
        }
    }

    private static ColdFormerTile readRegion(GameTestHelper test, ColdFormerTile tile) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.getChunkSource().save(true);
        var data = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = data.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var restored = (ColdFormerTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
        restored.setLevel(level);
        return restored;
    }

    private static ColdFormerTile place(GameTestHelper test, Variant variant) {
        test.setBlock(POS, variant.block());
        return test.getBlockEntity(POS);
    }

    private static void fitMold(ColdFormerTile tile) {
        tile.getInventorySlots(null).getFirst().setStack(new ItemStack(EnthalpyItems.FORMING_MOLD.get()));
    }

    private static int outputIndex(int line) {
        return line == 0 ? 1 : line + 2;
    }

    private static void assertBasalt(GameTestHelper test, ColdFormerTile tile, int line) {
        var output = tile.getInventorySlots(null).get(outputIndex(line)).getStack();
        test.assertTrue(tile.progressTicks(line) == 0 && ItemStack.matches(output, new ItemStack(Items.BASALT)),
                "Line " + (line + 1) + " must settle one basalt, was " + output + " at " + tile.progressTicks(line) + " ticks");
    }
}
