package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.Arrays;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static dev.mekenthalpy.tests.PulverizingFactoryGameTest.assertProducts;
import static dev.mekenthalpy.tests.PulverizingFactoryGameTest.work;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.inventory;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InductionFactoryGameTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void inductionFactoryKeepsThreeUnequalInputsAndTheUnpaidBalance(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, MACHINE, ThermalEndpoints.INDUCTION_SMELTER);
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var silver = CrossSmelterGameTest.part(new ResourceLocation("thermal", "silver_ingot"));
        var product = CrossSmelterGameTest.part(new ResourceLocation("thermal", "signalum_ingot"));
        var inputs = List.of(new ItemStack(Items.REDSTONE, 4), new ItemStack(Items.COPPER_INGOT, 3), silver);
        var recipe = RedstoneFactoryThermal.find(Variant.BASIC_INDUCTION, inputs, ItemStack.EMPTY);
        test.assertTrue(recipe != null && recipe.inputCounts().equals(List.of(4, 3, 1)) && recipe.energy() == 12_000,
                "Match the official three-feed signalum recipe in the slot order and use its normal recipe cost");
        for (int row = 0; row < inputs.size(); row++) {
            source.getSlot(row).setItemStack(inputs.get(row).copy());
        }
        source.getSlot(4).setItemStack(product.copyWithCount(2));
        source.getEnergyStorage().setEnergyStored(recipe.energy());
        source.getXpStorage().setXpStored(7);
        test.assertTrue(MachineParts.get(source).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)),
                "Install MEK speed upgrades into the original induction machine");
        var owner = nearby(test);
        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = source.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= recipe.energy()) return;
            converted[0] = true;
            int paid = recipe.energy() - remaining;
            test.assertTrue(source.getEnergyStorage().getEnergyStored() == remaining,
                    "The native smelter's paid amount must equal its actual energy debit");
            var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                    MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
            var expected = Variant.BASIC_INDUCTION;
            CompoundTag sample = null;
            for (var installer : installers) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
                test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(),
                        "Use each original MEK installer to advance exactly one tier");
                var factory = (RedstoneFactoryTile) level.getBlockEntity(pos);
                test.assertTrue(factory.variant() == expected && factory.paid(0) == paid
                                && factory.energy() == remaining && factory.xp() == 7,
                        "Preserve the variant, paid work, stored FE and existing XP");
                for (int row = 0; row < inputs.size(); row++) {
                    test.assertTrue(ItemStack.matches(inventory(factory).getStackInSlot(row * expected.lines()), inputs.get(row)),
                            "Each input row must keep the first lane and the exact input stack");
                }
                test.assertTrue(ItemStack.matches(inventory(factory).getStackInSlot(expected.outputStart(0)), product.copyWithCount(2))
                                && MachineParts.get(factory).copyAt(0).getCount() == 8,
                        "Keep existing product and reusable speed upgrades");
                if (sample == null) sample = work(factory, 0);
                test.assertTrue(work(factory, 0).equals(sample), "Every tier must preserve the exact sampled work");
                expected = expected.next();
            }
            var ultimate = (RedstoneFactoryTile) level.getBlockEntity(pos);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, ultimate);
            test.assertTrue(work(restored, 0).equals(sample) && restored.energy() == remaining, "The saved region restores the exact in-flight job");
            level.setBlockEntity(restored);
            var expectedOutputs = sample;
            test.runAfterDelay(90, () -> {
                test.assertTrue(restored.energy() == 0 && restored.paid(0) == 0, "Complete the batch using only its remaining FE");
                for (int row = 0; row < inputs.size(); row++) {
                    test.assertTrue(inventory(restored).getStackInSlot(row * restored.variant().lines()).isEmpty(),
                            "Consume one complete set from the same lane");
                }
                assertProducts(test, restored, 0, List.of(product.copyWithCount(2)), expectedOutputs);
                System.out.println("MKE_INDUCTION_TIER_OK paid_fe=" + paid + " remaining_fe=" + remaining + " recipe_fe=12000 inputs=4,3,1");
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void inductionFactorySharesCatalystAndKeepsIndependentOutputSamples(GameTestHelper test) {
        var variant = Variant.ULTIMATE_INDUCTION;
        test.setBlock(MACHINE, variant.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(MACHINE);
        MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var feed = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var output = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        var power = tile.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        int catalystSlot = variant.feedSlots();
        var catalyst = new ItemStack(Items.CALCITE, 27);
        test.assertTrue(feed.getSlots() == catalystSlot + 1 && output.getSlots() == 36,
                "Nine lanes expose three feeds each, one shared catalyst and their original outputs");
        test.assertTrue(feed.insertItem(catalystSlot, catalyst, false).isEmpty(), "Load the common catalyst supply");
        int total = 0;
        int blockedCost = 0;
        for (int lane = 0; lane < variant.lines(); lane++) {
            int row = lane % variant.feedRows();
            var raw = new ItemStack(Items.RAW_IRON);
            var inputs = List.of(row == 0 ? raw : ItemStack.EMPTY, row == 1 ? raw : ItemStack.EMPTY, row == 2 ? raw : ItemStack.EMPTY);
            var plan = RedstoneFactoryThermal.find(variant, inputs, catalyst);
            test.assertTrue(plan != null && plan.inputCounts().get(row) == 1 && plan.products().size() > 1,
                    "Use the original raw iron recipe and both possible product slots");
            total += plan.energy();
            if (lane == 0) blockedCost = plan.energy();
            test.assertTrue(feed.insertItem(row * variant.lines() + lane, raw, false).isEmpty(),
                    "Insert each ore through its own automation slot");
            test.assertTrue(feed.insertItem(((row + 1) % variant.feedRows()) * variant.lines() + lane, raw, true).getCount() == 1,
                    "The induction feed must not accept a duplicate material in another row of the same lane");
        }
        int budget = total;
        int blockedLaneCost = blockedCost;
        test.assertTrue(power.receiveEnergy(budget, false) == budget, "Supply the combined original Thermal recipe costs");
        test.runAfterDelay(3, () -> {
            var samples = new CompoundTag[variant.lines()];
            for (int lane = 0; lane < samples.length; lane++) {
                samples[lane] = work(tile, lane);
                test.assertTrue(tile.paid(lane) > 0 && !samples[lane].getList("outputs", Tag.TAG_COMPOUND).isEmpty(),
                        "Each native recipe gets one independent sample");
            }
            for (int index = 0; index < variant.outputsPerLine(); index++) {
                inventory(tile).setStackInSlot(variant.outputStart(0) + index, new ItemStack(Items.STONE, 64));
            }
            test.runAfterDelay(55, () -> {
                int othersUsed = (int) Arrays.stream(samples).skip(1).filter(sample -> sample.getBoolean("consume_catalyst")).count();
                int remainingCatalyst = 27 - othersUsed;
                test.assertTrue(work(tile, 0).equals(samples[0]) && tile.energy() == blockedLaneCost - samples[0].getInt("paid")
                                && feed.getStackInSlot(0).is(Items.RAW_IRON)
                                && feed.getStackInSlot(catalystSlot).getCount() == remainingCatalyst,
                        "A blocked lane keeps its sample while neighboring lanes draw only their own catalyst debit");
                test.assertTrue(tile.catalystAvailable() == remainingCatalyst - (samples[0].getBoolean("consume_catalyst") ? 1 : 0),
                        "Automated withdrawals must leave any blocked lane's reserved catalyst in place");
                for (int lane = 1; lane < samples.length; lane++) {
                    test.assertTrue(tile.paid(lane) == 0 && feed.getStackInSlot(lane % variant.feedRows() * variant.lines() + lane).isEmpty(),
                            "The other lanes must finish independently");
                    assertProducts(test, tile, lane, List.of(), samples[lane]);
                }
                for (int index = 0; index < variant.outputsPerLine(); index++) {
                    test.assertTrue(output.extractItem(index, 64, false).getCount() == 64, "Clear the four blocked outputs");
                }
                test.runAfterDelay(55, () -> {
                    test.assertTrue(tile.paid(0) == 0 && tile.energy() == 0 && feed.getStackInSlot(0).isEmpty(),
                            "The formerly blocked lane settles exactly once");
                    assertProducts(test, tile, 0, List.of(), samples[0]);
                    int used = samples[0].getBoolean("consume_catalyst") ? 1 : 0;
                    test.assertTrue(feed.getStackInSlot(catalystSlot).getCount() == remainingCatalyst - used, "Apply the originally sampled catalyst debit");
                    System.out.println("MKE_INDUCTION_LANES_OK lanes=9 total_fe=" + budget + " blocked_lane_fe=" + blockedLaneCost);
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty")
    public static void sharedCatalystCapacityFollowsTheFactoryTierAndSurvivesReadback(GameTestHelper test) {
        var variant = Variant.BASIC_INDUCTION;
        test.setBlock(MACHINE, variant.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(MACHINE);
        var owner = nearby(test);
        var pos = tile.getBlockPos();
        var material = new ItemStack(Items.CALCITE);
        int stored = 0;
        var installers = List.of(MekanismItems.ADVANCED_TIER_INSTALLER, MekanismItems.ELITE_TIER_INSTALLER,
                MekanismItems.ULTIMATE_TIER_INSTALLER);
        for (int tier = 0; tier <= installers.size(); tier++) {
            var input = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
            int slot = variant.feedSlots();
            int perStack = material.getMaxStackSize();
            int maximum = variant.lines() * perStack;
            test.assertTrue(input.getSlots() == slot + 1 && input.getSlotLimit(slot) == maximum && tile.catalystCount() == stored,
                    "Use the live tier for capacity and carry the prior tier's catalyst supply");
            while (stored < maximum) {
                test.assertTrue(input.insertItem(slot, material.copyWithCount(perStack), false).isEmpty(),
                        "Every parallel line adds one native stack to the common buffer");
                stored += perStack;
            }
            test.assertTrue(input.insertItem(slot, material, false).getCount() == 1
                            && input.getStackInSlot(slot).getCount() == maximum
                            && input.extractItem(slot, maximum, true).getCount() == perStack,
                    "Reject overfill and expose only ordinary transfer stacks when withdrawing");
            if (tier < installers.size()) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, installers.get(tier).get().getDefaultInstance());
                test.assertTrue(useInstaller(owner, pos).consumesAction(), "Install the next native tier");
                tile = (RedstoneFactoryTile) test.getLevel().getBlockEntity(pos);
                variant = variant.next();
            }
        }
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
        test.assertTrue(restored.catalystCount() == stored && stored == variant.lines() * material.getMaxStackSize(),
                "Counts beyond the byte-sized ordinary item NBT must round-trip without truncation");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 170)
    public static void aPaidCatalystReservationSurvivesReloadAndCannotBeTaken(GameTestHelper test) {
        var variant = Variant.BASIC_INDUCTION;
        test.setBlock(MACHINE, variant.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(MACHINE);
        MachineParts.get(factory).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var recipeInput = new ItemStack(Items.RAW_IRON);
        var catalyst = new ItemStack(Items.CALCITE, 2);
        test.assertTrue(factory.insertCatalyst(catalyst, false).isEmpty(), "Load two units");
        inventory(factory).setStackInSlot(0, recipeInput);
        var energy = factory.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        energy.receiveEnergy(1, false);
        var level = test.getLevel();
        var pos = factory.getBlockPos();
        RedstoneFactoryTile.tick(level, pos, factory.getBlockState(), factory);
        CompoundTag save = factory.saveWithoutMetadata();
        var work = save.getList("paid_work", Tag.TAG_COMPOUND).getCompound(0);
        test.assertTrue(work.getInt("paid") == 1, "The first tick locks a sample");
        work.putBoolean("consume_catalyst", true);
        factory.load(save);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        level.setBlockEntity(restored);
        test.assertTrue(restored.catalystAvailable() == 1 && restored.extractCatalyst(64, false).getCount() == 1
                        && restored.extractCatalyst(1, false).isEmpty(),
                "Direct and automated withdrawals cannot consume the unit needed by the paid batch");
        var locked = work(restored, 0);
        int remaining = locked.getCompound("plan").getInt("energy") - 1;
        restored.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new).receiveEnergy(remaining, false);
        test.runAfterDelay(130, () -> {
            test.assertTrue(restored.paid(0) == 0 && restored.catalystCount() == 0 && restored.energy() == 0,
                    "Resume the exact bill and settle the reserved unit once");
            assertProducts(test, restored, 0, List.of(), locked);
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void zeroRemainingActiveWorkIsNotChargedAgain(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, MACHINE, ThermalEndpoints.INDUCTION_SMELTER);
        var feed = List.of(new ItemStack(Items.RAW_IRON), ItemStack.EMPTY, ItemStack.EMPTY);
        var catalyst = new ItemStack(Items.CALCITE, 4);
        var plan = RedstoneFactoryThermal.find(Variant.BASIC_INDUCTION, feed, catalyst);
        test.assertTrue(plan != null, "Find a real recipe before placing the fixture at its fully paid state");
        var owner = nearby(test);
        var pos = source.getBlockPos();
        owner.setItemInHand(InteractionHand.MAIN_HAND, MekanismItems.BASIC_TIER_INSTALLER.get().getDefaultInstance());
        var seal = CrossSmelterGameTest.part(new ResourceLocation("thermal", "slot_seal"));
        source.getSlot(4).setItemStack(seal.copy());
        test.assertTrue(useInstaller(owner, pos) == InteractionResult.FAIL && owner.getMainHandItem().getCount() == 1
                && test.getLevel().getBlockEntity(pos) == source && ItemStack.matches(source.getSlot(4).getItemStack(), seal),
                "A seal placed in the native output still prevents conversion without consuming the installer");
        source.getSlot(4).setItemStack(ItemStack.EMPTY);
        source.getSlot(2).setItemStack(seal);
        source.getSlot(0).setItemStack(feed.get(0));
        source.getSlot(3).setItemStack(catalyst.copy());
        var state = source.saveWithoutMetadata();
        state.putBoolean("Active", true);
        state.putInt("Proc", 0);
        state.putInt("ProcMax", plan.energy());
        source.load(state);
        source.getEnergyStorage().setEnergyStored(0);
        test.assertTrue(useInstaller(owner, pos).consumesAction(), "Convert a fully paid native machine with pending settlement");
        var factory = (RedstoneFactoryTile) test.getLevel().getBlockEntity(pos);
        test.assertTrue(factory.paid(0) == plan.energy() && factory.energy() == 0
                        && ItemStack.matches(inventory(factory).getStackInSlot(factory.variant().feedSlots()), catalyst),
                "Keep the filled catalyst slot and the last paid FE even when the energy buffer is empty");
        var sample = work(factory, 0);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        test.getLevel().setBlockEntity(restored);
        RedstoneFactoryTile.tick(test.getLevel(), pos, restored.getBlockState(), restored);
        test.assertTrue(restored.paid(0) == 0 && restored.energy() == 0 && inventory(restored).getStackInSlot(0).isEmpty(),
                "Read back and settle the fully paid batch without additional FE");
        test.assertTrue(ItemStack.matches(inventory(restored).getStackInSlot(2 * restored.variant().lines()), seal),
                "An unused native feed seal remains in the first lane and does not become a recipe ingredient");
        assertProducts(test, restored, 0, List.of(), sample);
        int used = sample.getBoolean("consume_catalyst") ? 1 : 0;
        test.assertTrue(inventory(restored).getStackInSlot(restored.variant().feedSlots()).getCount() == 4 - used,
                "Restore and settle the originally sampled catalyst debit once");
        test.succeed();
    }
}
