package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.WetSieveBlocks;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.WetSieveBlocks.Variant;
import dev.mekenthalpy.machine.WetSieveTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.stream.IntStream;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.SecurityMode;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismContainerTypes;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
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
public final class WetSieveIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final long BATCH_ENERGY = 2_400;
    private static final int RECOVERED_WASH = 350;
    private static final long MIGRATION_ENERGY = 40_000;

    @GameTest(template = "phase2", timeoutTicks = 115)
    public static void baseSievingUsesTheFullWaterAndOutputsSeparateFractions(GameTestHelper test) {
        var tile = place(test);
        for (String recipe : new String[]{"wet_sieve", "wash_water_recovery_augment", "wet_sieving/gravel"}) {
            test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", recipe)).isPresent(),
                    "Missing default sieving recipe " + recipe);
        }
        feed(test, tile);
        var rear = RelativeSide.BACK.getDirection(tile.getDirection());
        var waterPort = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), rear);
        test.assertTrue(waterPort != null && waterPort.fill(new FluidStack(Fluids.LAVA, 500), FluidAction.EXECUTE) == 0
                && waterPort.fill(new FluidStack(Fluids.WATER, 499), FluidAction.SIMULATE) == 499
                && tile.liquid().isEmpty() && waterPort.fill(new FluidStack(Fluids.WATER, 499), FluidAction.EXECUTE) == 499,
                "Rear fluid capability must reject lava and simulate without inserting");
        charge(test, tile);
        test.runAfterDelay(8, () -> {
            test.assertTrue(tile.progressTicks() == 0 && tile.energy().getEnergy() == BATCH_ENERGY,
                    "An incomplete wash volume cannot start processing");
            test.assertTrue(waterPort.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE) == 1,
                    "The last mB must enter the wash tank");
            test.runAfterDelay(46, () -> {
                assertFinished(test, tile);
                var front = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                        RelativeSide.FRONT.getDirection(tile.getDirection()));
                var right = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                        RelativeSide.RIGHT.getDirection(tile.getDirection()));
                test.assertTrue(front != null && right != null && front.extractItem(0, 1, false).is(Items.SAND)
                        && right.extractItem(0, 1, false).is(Items.FLINT),
                        "Front and right ports must extract their own outputs");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 145)
    public static void washRecoveryPreservesPaidWorkAndAFullCoarseOutputBlocksBothProducts(GameTestHelper test) {
        var tile = place(test);
        var augment = new ItemStack(EnthalpyItems.WASH_WATER_RECOVERY_AUGMENT.get());
        test.assertTrue(MachineUpgrades.installAugment(tile, 0, augment) == InstallResult.COMPONENT_REQUIRED && augment.getCount() == 1,
                "Wash water recovery needs the integral component");
        test.assertTrue(MachineUpgrades.installComponent(tile, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()))
                == InstallResult.INSTALLED, "The sieve must accept the hardened component");
        test.assertTrue(MachineUpgrades.installAugment(tile, 0, augment) == InstallResult.INSTALLED && augment.isEmpty()
                && MachineUpgrades.stats(tile).fluidInput(500, 250) == 350, "The installed augment must require exactly 350 mB");

        feed(test, tile);
        charge(test, tile);
        tile.liquid().setStack(new FluidStack(Fluids.WATER, 350));
        var slots = tile.getInventorySlots(null);
        slots.get(2).setStack(new ItemStack(Items.FLINT, 64));
        test.runAfterDelay(8, () -> {
            test.assertTrue(tile.progressTicks() == 0 && tile.liquid().getFluidAmount() == 350
                    && tile.energy().getEnergy() == BATCH_ENERGY && slots.get(0).getCount() == 2 && slots.get(1).isEmpty(),
                    "A blocked coarse output must preserve water, energy, input and the other output");
            slots.get(2).setStack(ItemStack.EMPTY);
            test.runAfterDelay(13, () -> {
                int paid = tile.progressTicks();
                long remainingEnergy = tile.energy().getEnergy();
                test.assertTrue(paid > 0 && paid < 40 && remainingEnergy == BATCH_ENERGY - 60L * paid,
                        "The first part of the batch must pay exactly 60 J per tick");
                var registries = test.getLevel().registryAccess();
                var saved = tile.saveWithoutMetadata(registries);
                test.setBlock(MACHINE, Blocks.AIR);
                var restored = place(test);
                restored.loadWithComponents(saved, registries);
                test.assertTrue(restored.progressTicks() == paid && restored.energy().getEnergy() == remainingEnergy
                        && restored.liquid().getFluidAmount() == 350
                        && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.WASH_WATER_RECOVERY_AUGMENT.get()),
                        "A recreated block entity must restore paid progress, wash water and the installed augment");
                test.runAfterDelay(45, () -> {
                    assertFinished(test, restored);
                    var removed = MachineUpgrades.removeAugment(restored, 0);
                    test.assertTrue(removed.is(EnthalpyItems.WASH_WATER_RECOVERY_AUGMENT.get()) && removed.getCount() == 1
                            && MachineUpgrades.removeAugment(restored, 0).isEmpty()
                            && MachineUpgrades.stats(restored).fluidInput(500, 250) == 500,
                            "Removal must return one augment and restore the nominal wash volume");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 160)
    public static void nineLinesShareWashWaterAndIsolateBothBlockedOutputs(GameTestHelper test) {
        var tile = place(test, Variant.ULTIMATE);
        installRecovery(test, tile);
        test.assertTrue(tile.lineCount() == 9, "The ultimate wet sieving factory must expose 9 lines");
        for (int i = 0; i < tile.lineCount(); i++) {
            slot(tile, i, 0).setStack(new ItemStack(Items.GRAVEL, 2));
        }
        slot(tile, 8, 2).setStack(new ItemStack(Items.FLINT, 64));
        power(test, tile, 9 * BATCH_ENERGY);
        var rear = RelativeSide.BACK.getDirection(tile.getDirection());
        var waterPort = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), rear);
        var washWater = new FluidStack(Fluids.WATER, 8 * RECOVERED_WASH);
        test.assertTrue(waterPort != null && waterPort.getTanks() == 1 && waterPort.getTankCapacity(0) == 72_000
                        && waterPort.fill(washWater, FluidAction.SIMULATE) == washWater.getAmount() && tile.liquid().isEmpty(),
                "The factory must simulate safely into one 72,000 mB tank");
        test.assertTrue(waterPort.fill(washWater, FluidAction.EXECUTE) == washWater.getAmount()
                        && tile.liquid().getFluidAmount() == washWater.getAmount(),
                "The rear port must put all wash water in the common tank");

        test.runAfterDelay(11, () -> {
            int paid = tile.progressTicks(0);
            test.assertTrue(paid > 0 && paid < 40 && tile.energyUsed() == 480, "Exactly 8 lines must advance at 60 J each");
            slot(tile, 0, 1).setStack(new ItemStack(Items.SAND, 64));
            test.runAfterDelay(43, () -> {
                for (int i = 1; i <= 7; i++) {
                    assertOutput(test, tile, i, 1, 1);
                }
                test.assertTrue(tile.progressTicks(0) == paid && tile.progressTicks(8) == 0
                                && slot(tile, 0, 0).getCount() == 2 && slot(tile, 8, 0).getCount() == 2
                                && slot(tile, 0, 2).isEmpty() && slot(tile, 8, 1).isEmpty()
                                && tile.liquid().getFluidAmount() == RECOVERED_WASH
                                && tile.energy().getEnergy() == 2 * BATCH_ENERGY - 60L * paid,
                        "A full fine or coarse slot must preserve that line without blocking its neighbors or paying again");
                slot(tile, 0, 1).setStack(ItemStack.EMPTY);
                slot(tile, 8, 2).setStack(ItemStack.EMPTY);
                test.assertTrue(waterPort.fill(new FluidStack(Fluids.WATER, RECOVERED_WASH), FluidAction.EXECUTE) == RECOVERED_WASH
                                && tile.liquid().getFluidAmount() == 2 * RECOVERED_WASH,
                        "The tank must have exactly two washes left for the unblocked lines");
                test.runAfterDelay(46, () -> {
                    for (int i = 0; i < tile.lineCount(); i++) {
                        assertOutput(test, tile, i, 1, 1);
                    }
                    test.assertTrue(tile.energy().getEnergy() == 0 && tile.liquid().isEmpty(),
                            "All 9 batches must use exactly 21,600 J and 3,150 mB");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 170)
    public static void nativeInstallersAndRegionReadPreserveWetSievingWork(GameTestHelper test) {
        var tile = place(test);
        installRecovery(test, tile);
        tile.getComponent().addUpgrades(Upgrade.MUFFLING, 1);
        tile.getConfig().getConfig(TransmissionType.ITEM).setDataType(DataType.OUTPUT_2, RelativeSide.TOP);
        slot(tile, 0, 3).setStack(MekanismItems.ENERGY_TABLET.asStack());
        primeLine(tile, 0);
        power(test, tile, MIGRATION_ENERGY);

        var pos = tile.getBlockPos();
        var owner = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(owner.connection.getConnection());
        owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        tile.setOwnerUUID(owner.getUUID());
        tile.getSecurity().setMode(SecurityMode.PRIVATE);
        var steps = List.of(new UpgradeStep(Variant.BASIC, MekanismItems.BASIC_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ADVANCED, MekanismItems.ADVANCED_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ELITE, MekanismItems.ELITE_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ULTIMATE, MekanismItems.ULTIMATE_TIER_INSTALLER.asStack()));
        test.runAfterDelay(9, () -> advanceTier(test, tile, owner, steps));
    }

    @GameTest(template = "phase2", timeoutTicks = 180)
    public static void sharedWashBudgetAndOneRecipeLimitPreventParallelChargesForDifferentRecipes(GameTestHelper test) {
        var tile = place(test, Variant.BASIC);
        slot(tile, 0, 0).setStack(new ItemStack(Items.GRAVEL, 2));
        slot(tile, 1, 0).setStack(new ItemStack(Items.GRAVEL, 2));
        slot(tile, 2, 0).setStack(new ItemStack(Items.DIRT, 2));
        tile.liquid().setStack(new FluidStack(Fluids.WATER, 500));
        power(test, tile, 3 * BATCH_ENERGY);

        test.runAfterDelay(12, () -> {
            test.assertTrue((tile.progressTicks(0) > 0) != (tile.progressTicks(1) > 0)
                            && tile.progressTicks(2) == 0 && tile.energyUsed() == 60,
                    "One wash must fund one gravel batch only");
            test.runAfterDelay(40, () -> {
                int remaining = slot(tile, 0, 0).isEmpty() ? 1 : 0;
                test.assertTrue(slot(tile, remaining, 0).getCount() == 2 && tile.progressTicks(remaining) == 0
                                && slot(tile, remaining, 1).isEmpty() && tile.liquid().isEmpty()
                                && tile.energy().getEnergy() == 2 * BATCH_ENERGY,
                        "The unfunded line must stay idle while the first batch finishes");
                tile.liquid().setStack(new FluidStack(Fluids.WATER, 1_000));
                test.runAfterDelay(12, () -> {
                    test.assertTrue(tile.progressTicks(remaining) > 0 && tile.progressTicks(2) == 0 && tile.energyUsed() == 60,
                            "Enough water for both recipes must still advance the chosen gravel recipe alone");
                    test.runAfterDelay(78, () -> {
                        assertOutput(test, tile, 0, 1, 1);
                        assertOutput(test, tile, 1, 1, 1);
                        test.assertTrue(slot(tile, 2, 0).isEmpty() && slot(tile, 2, 1).getStack().is(Items.CLAY_BALL)
                                        && slot(tile, 2, 1).getCount() == 1 && slot(tile, 2, 2).getStack().is(Items.STICK)
                                        && slot(tile, 2, 2).getCount() == 1 && tile.energy().getEnergy() == 0 && tile.liquid().isEmpty(),
                                "The next recipe must start after the gravel batch and pay its own full cost");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 65)
    public static void sparseLegacyTanksMergeAndKeepAnIncompatibleStoredLiquidOnPlacement(GameTestHelper test) {
        var tile = place(test, Variant.ULTIMATE);
        var registries = test.getLevel().registryAccess();
        var nbt = tile.saveWithoutMetadata(registries);
        var tanks = new ListTag();
        tanks.add(legacyTank(registries, 1, new FluidStack(Fluids.WATER, 600)));
        tanks.add(legacyTank(registries, 4, new FluidStack(Fluids.LAVA, 325)));
        tanks.add(legacyTank(registries, 8, new FluidStack(Fluids.WATER, 400)));
        nbt.put("fluid_tanks", tanks);
        tile.loadWithComponents(nbt, registries);
        test.assertTrue(tile.getFluidTanks(null).size() == 1 && tile.liquid().getFluid().getFluid() == Fluids.WATER
                        && tile.liquid().getFluidAmount() == 1_000,
                "Two old water stacks must merge even with a different fluid between their indices");

        var reloaded = BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tile.saveWithFullMetadata(registries), registries);
        var carried = new ItemStack(Variant.ULTIMATE.block());
        carried.set(MekanismDataComponents.ATTACHED_FLUIDS.get(),
                reloaded.collectComponents().get(MekanismDataComponents.ATTACHED_FLUIDS.get()));
        test.setBlock(MACHINE, Blocks.AIR);
        var placed = place(test, Variant.ULTIMATE);
        placed.applyComponentsFromItemStack(carried);
        test.assertTrue(placed.liquid().getFluid().getFluid() == Fluids.WATER && placed.liquid().getFluidAmount() == 1_000,
                "Placement must restore the common tank after saving and carrying the factory");
        var removed = placed.liquid().extract(1_000, Action.EXECUTE, AutomationType.MANUAL);
        test.assertTrue(removed.getAmount() == 1_000 && removed.getFluid() == Fluids.WATER, "Removing the common water must not consume the reserve");
        test.runAfterDelay(4, () -> {
            test.assertTrue(placed.liquid().getFluid().getFluid() == Fluids.LAVA && placed.liquid().getFluidAmount() == 325,
                    "The incompatible old liquid must reappear unchanged when the shared tank empties");
            test.succeed();
        });
    }

    private static CompoundTag legacyTank(HolderLookup.Provider registries, int index, FluidStack fluid) {
        var tank = new CompoundTag();
        tank.putByte("tank", (byte) index);
        tank.put("stored", fluid.save(registries));
        return tank;
    }

    @GameTest(template = "phase2", timeoutTicks = 50)
    public static void wetSievingAlignsFactorySlotsBesideTheFluidGauge(GameTestHelper test) {
        var reference = new BlockPos(1, 1, 0);
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            test.setBlock(reference, MekanismBlocks.PRECISION_SAWMILL.get());
            TileEntityMekanism mek = test.getBlockEntity(reference);
            var mekMenu = MekanismContainerTypes.PRECISION_SAWMILL.getProvider(mek.getDisplayName(), mek, false)
                    .createMenu(2, player.getInventory(), player);
            for (Variant variant : Variant.values()) {
                var wet = place(test, variant);
                boolean single = variant == Variant.MACHINE;
                var wetType = single ? WetSieveBlocks.MENU : WetSieveBlocks.FACTORY_MENU;
                var wetMenu = wetType.getProvider(wet.getDisplayName(), wet, false).createMenu(1, player.getInventory(), player);
                if (single) {
                    var referenceInventory = mekMenu.slots.stream().filter(slot -> slot.container == player.getInventory())
                            .map(slot -> new SlotPosition(slot.x, slot.y)).toList();
                    var playerInventory = wetMenu.slots.stream().filter(slot -> slot.container == player.getInventory())
                            .map(slot -> new SlotPosition(slot.x, slot.y)).toList();
                    test.assertTrue(playerInventory.size() == 36 && playerInventory.equals(referenceInventory),
                            "The single sieve must keep Mekanism's player inventory and hotbar positions");
                    // In saved slot order: feed, fine output, coarse output, battery.
                    var positions = wet.getInventorySlots(null).stream().map(inventorySlot -> wetMenu.slots.stream()
                            .filter(slot -> slot instanceof InventoryContainerSlot machineSlot && machineSlot.getInventorySlot() == inventorySlot)
                            .map(slot -> new SlotPosition(slot.x, slot.y)).findFirst().orElseThrow()).toList();
                    test.assertTrue(positions.equals(List.of(new SlotPosition(44, 35), new SlotPosition(116, 26),
                                    new SlotPosition(116, 44), new SlotPosition(142, 35))),
                            "The single sieve must keep fine above coarse, beside its feed and battery: " + positions);
                } else {
                    var expected = factorySlotPositions(mekMenu, player, variant.lines());
                    test.assertTrue(slotPositions(wetMenu, wet, player).equals(expected),
                            variant + " must align its production slots and inventory around the right-side fluid gauge");
                }
                wetMenu.removed(player);
            }
            mekMenu.removed(player);
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
        test.succeed();
    }

    private static List<SlotPosition> factorySlotPositions(AbstractContainerMenu reference, ServerPlayer player, int lines) {
        var layout = FactoryGridLayout.SAWING;
        var expected = new ArrayList<SlotPosition>();
        for (var slot : reference.slots) {
            if (slot.container == player.getInventory()) {
                expected.add(new SlotPosition(slot.x + layout.playerInventoryOffset(lines), slot.y + layout.inventoryOffset));
            }
        }
        expected.add(new SlotPosition(FactoryGridLayout.FLUID_POWER_X, FactoryGridLayout.FLUID_POWER_Y));
        for (int lane = 0; lane < lines; lane++) {
            int x = layout.laneX(lane, lines);
            expected.add(new SlotPosition(x, FactoryGridLayout.FLUID_INPUT_Y));
            expected.add(new SlotPosition(x, layout.outputY()));
            expected.add(new SlotPosition(x, layout.secondaryOutputY()));
        }
        return expected.stream().sorted(Comparator.comparingInt(SlotPosition::x).thenComparingInt(SlotPosition::y)).toList();
    }

    private static List<SlotPosition> slotPositions(AbstractContainerMenu menu, TileEntityMekanism tile, ServerPlayer player) {
        var machineSlots = tile.getInventorySlots(null);
        return menu.slots.stream()
                .filter(slot -> slot.container == player.getInventory() || slot instanceof InventoryContainerSlot machineSlot
                        && machineSlots.contains(machineSlot.getInventorySlot()))
                .map(slot -> new SlotPosition(slot.x, slot.y))
                .sorted(Comparator.comparingInt(SlotPosition::x).thenComparingInt(SlotPosition::y))
                .toList();
    }

    private record SlotPosition(int x, int y) {
    }

    private static void advanceTier(GameTestHelper test, WetSieveTile source, ServerPlayer owner, List<UpgradeStep> steps) {
        try {
            if (source.lineCount() == 1) {
                var nbt = source.saveWithoutMetadata(test.getLevel().registryAccess());
                test.assertTrue(nbt.contains("mekenthalpy_wet_sieving_work", Tag.TAG_COMPOUND)
                                && !nbt.contains("mekenthalpy_wet_sieving_lines"),
                        "A paid single machine must keep the alpha.16 save format");
            }
            var before = IntStream.range(0, source.lineCount()).mapToObj(i -> capture(source, i)).toList();
            long stored = source.energy().getEnergy();
            int water = source.liquid().getFluidAmount();
            test.assertTrue(before.stream().allMatch(line -> line.ticks() > 0 && line.ticks() < 40)
                            && stored == MIGRATION_ENERGY - 60L * before.stream().mapToInt(LineState::ticks).sum(),
                    "Every occupied line must carry its own partial work and exactly the previously paid energy");

            if (steps.isEmpty()) {
                var restored = readRegion(test, source);
                assertInherited(test, restored, owner, before, stored, water);
                test.getLevel().setBlockEntity(restored);
                test.getLevel().getServer().getPlayerList().remove(owner);
                test.runAfterDelay(46, () -> {
                    for (int i = 0; i < restored.lineCount(); i++) {
                        assertOutput(test, restored, i, i + 2, i + 3);
                    }
                    test.assertTrue(restored.energy().getEnergy() == MIGRATION_ENERGY - 9 * BATCH_ENERGY
                                    && restored.liquid().getFluidAmount() == 900,
                            "Only the unpaid part of each restored batch may be deducted");
                    test.succeed();
                });
                return;
            }

            var step = steps.getFirst();
            var installer = step.installer().copy();
            owner.setItemInHand(InteractionHand.MAIN_HAND, installer);
            var pos = source.getBlockPos();
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            test.assertTrue(installer.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction()
                            && source.isRemoved() && test.getLevel().getBlockState(pos).is(step.target().block()),
                    "The native Mekanism installer must replace the current block with " + step.target());
            var upgraded = (WetSieveTile) test.getLevel().getBlockEntity(pos);
            test.assertTrue(upgraded.lineCount() == step.target().lines(), "Wrong line count after " + step.target());
            assertInherited(test, upgraded, owner, before, stored, water);
            for (int i = before.size(); i < upgraded.lineCount(); i++) {
                primeLine(upgraded, i);
            }
            test.runAfterDelay(6, () -> advanceTier(test, upgraded, owner, steps.subList(1, steps.size())));
        } catch (RuntimeException | AssertionError error) {
            test.getLevel().getServer().getPlayerList().remove(owner);
            throw error;
        }
    }

    private static void primeLine(WetSieveTile tile, int line) {
        slot(tile, line, 0).setStack(new ItemStack(Items.GRAVEL, 2));
        slot(tile, line, 1).setStack(new ItemStack(Items.SAND, line + 1));
        slot(tile, line, 2).setStack(new ItemStack(Items.FLINT, line + 2));
        tile.liquid().setStack(new FluidStack(Fluids.WATER, tile.liquid().getFluidAmount() + RECOVERED_WASH + 25 * line));
    }

    private static void assertInherited(GameTestHelper test, WetSieveTile tile, ServerPlayer owner, List<LineState> before, long energy, int water) {
        test.assertTrue(tile.energy().getEnergy() == energy && tile.liquid().getFluidAmount() == water
                        && owner.getUUID().equals(tile.getOwnerUUID())
                        && tile.getSecurity().getMode() == SecurityMode.PRIVATE
                        && tile.getComponent().getUpgrades(Upgrade.MUFFLING) == 1
                        && tile.getConfig().getConfig(TransmissionType.ITEM).getDataType(RelativeSide.TOP) == DataType.OUTPUT_2
                        && slot(tile, 0, 3).getStack().is(MekanismItems.ENERGY_TABLET.get())
                        && MachineUpgrades.component(tile).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                        && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.WASH_WATER_RECOVERY_AUGMENT.get())
                        && MachineUpgrades.stats(tile).fluidInput(500, 250) == RECOVERED_WASH,
                "Each tier must carry energy, the charger, owner, native upgrades, side settings and the component and augment");
        for (int i = 0; i < tile.lineCount(); i++) {
            var expected = i < before.size() ? before.get(i) : LineState.EMPTY;
            var actual = capture(tile, i);
            test.assertTrue(ItemStack.matches(actual.input(), expected.input()) && ItemStack.matches(actual.fine(), expected.fine())
                            && ItemStack.matches(actual.coarse(), expected.coarse())
                            && actual.ticks() == expected.ticks(),
                    "Line " + (i + 1) + " must keep its items and progress, or start empty if new");
        }
    }

    private static WetSieveTile readRegion(GameTestHelper test, WetSieveTile tile) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.getChunkSource().save(true);
        var chunk = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var restored = (WetSieveTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
        restored.setLevel(level);
        return restored;
    }

    private static IInventorySlot slot(WetSieveTile tile, int line, int port) {
        return tile.getInventorySlots(null).get(3 * line + (line == 0 ? 0 : 1) + port);
    }

    private static LineState capture(WetSieveTile tile, int line) {
        return new LineState(slot(tile, line, 0).getStack().copy(), slot(tile, line, 1).getStack().copy(),
                slot(tile, line, 2).getStack().copy(), tile.progressTicks(line));
    }

    private static void assertOutput(GameTestHelper test, WetSieveTile tile, int line, int fine, int coarse) {
        test.assertTrue(slot(tile, line, 0).isEmpty() && tile.progressTicks(line) == 0
                        && ItemStack.matches(slot(tile, line, 1).getStack(), new ItemStack(Items.SAND, fine))
                        && ItemStack.matches(slot(tile, line, 2).getStack(), new ItemStack(Items.FLINT, coarse)),
                "Line " + (line + 1) + " must settle exactly once into its own ports");
    }

    private static void installRecovery(GameTestHelper test, WetSieveTile tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, new ItemStack(EnthalpyItems.WASH_WATER_RECOVERY_AUGMENT.get())) == InstallResult.INSTALLED,
                "The wet sieve must support the component and the wash-water specialization");
    }

    private static void power(GameTestHelper test, WetSieveTile tile, long amount) {
        test.assertTrue(tile.energy().insert(amount, Action.EXECUTE, AutomationType.INTERNAL) == 0, "The sieve must accept its full energy budget");
    }

    private record UpgradeStep(Variant target, ItemStack installer) {
    }

    private record LineState(ItemStack input, ItemStack fine, ItemStack coarse, int ticks) {
        private static final LineState EMPTY = new LineState(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 0);
    }

    private static WetSieveTile place(GameTestHelper test) {
        return place(test, Variant.MACHINE);
    }

    private static WetSieveTile place(GameTestHelper test, Variant variant) {
        test.setBlock(MACHINE, variant.block());
        return (WetSieveTile) test.getBlockEntity(MACHINE);
    }

    private static void feed(GameTestHelper test, WetSieveTile tile) {
        var input = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                RelativeSide.LEFT.getDirection(tile.getDirection()));
        test.assertTrue(input != null && input.insertItem(0, new ItemStack(Items.GRAVEL, 2), false).isEmpty(),
                "The left-side item capability must insert the gravel");
    }

    private static void charge(GameTestHelper test, WetSieveTile tile) {
        test.assertTrue(tile.energy().insert(BATCH_ENERGY, Action.EXECUTE, AutomationType.INTERNAL) == 0,
                "The machine must accept exactly one batch's energy");
    }

    private static void assertFinished(GameTestHelper test, WetSieveTile tile) {
        var slots = tile.getInventorySlots(null);
        test.assertTrue(slots.get(0).isEmpty() && tile.liquid().isEmpty() && tile.energy().getEnergy() == 0
                        && slots.get(1).getStack().is(Items.SAND) && slots.get(1).getCount() == 1
                        && slots.get(2).getStack().is(Items.FLINT) && slots.get(2).getCount() == 1,
                "One full batch must consume exactly its feed and produce one item in each output");
    }
}
