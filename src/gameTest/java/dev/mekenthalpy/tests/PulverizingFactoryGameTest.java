package dev.mekenthalpy.tests;

import cofh.lib.api.control.ISecurable.AccessMode;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.HashMap;
import java.util.Arrays;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.inventory;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PulverizingFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void pulverizerMigratesCatalystOutputsAndPaidWorkThroughEveryTier(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.PULVERIZER);
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var owner = nearby(test);
        var visitor = nearby(test);
        source.securityControl().setOwner(owner.getGameProfile());
        source.securityControl().setAccess(AccessMode.PRIVATE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, MekanismItems.BASIC_TIER_INSTALLER.get().getDefaultInstance());
        visitor.setItemInHand(InteractionHand.MAIN_HAND, MekanismItems.BASIC_TIER_INSTALLER.get().getDefaultInstance());
        test.assertTrue(useInstaller(visitor, pos) == InteractionResult.FAIL && visitor.getMainHandItem().getCount() == 1,
                "The original Thermal private setting must protect the new conversion");
        source.getSlot(6).setItemStack(new ItemStack(Items.REDSTONE));
        test.assertTrue(useInstaller(owner, pos) == InteractionResult.FAIL && owner.getMainHandItem().getCount() == 1
                        && level.getBlockEntity(pos) == source && source.getSlot(6).getItemStack().is(Items.REDSTONE),
                "An occupied original charging slot must keep the single machine and installer intact");
        source.getSlot(6).setItemStack(ItemStack.EMPTY);
        var feed = new ItemStack(Items.COBBLESTONE);
        var catalyst = new ItemStack(Items.FLINT, 7);
        var carry = List.of(new ItemStack(Items.GRAVEL, 2), new ItemStack(Items.SAND, 3), new ItemStack(Items.FLINT, 4));
        var recipe = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, feed, catalyst);
        test.assertTrue(recipe != null && recipe.energy() == 4_400 && recipe.products().size() == 3,
                "Use the rolled stock Thermal recipe and the original flint catalyst data");
        source.getSlot(0).setItemStack(feed);
        source.getSlot(1).setItemStack(catalyst);
        for (int index = 0; index < carry.size(); index++) source.getSlot(2 + index).setItemStack(carry.get(index));
        source.getXpStorage().setXpStored(9);
        source.getEnergyStorage().setEnergyStored(recipe.energy());
        test.assertTrue(MachineParts.get(source).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)),
                "Install the real reusable speed upgrade stack on the Thermal machine");
        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = source.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= recipe.energy()) return;
            converted[0] = true;
            int paid = recipe.energy() - remaining;
            var facing = source.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(), "Consume one actual basic installer");
            var current = (RedstoneFactoryTile) level.getBlockEntity(pos);
            test.assertTrue(current.variant() == Variant.BASIC_PULVERIZING, "The basic factory must be the pulverizing variant");
            var originalSample = work(current, 0);
            assertCarried(test, current, carry, paid, remaining, originalSample);
            var upgrades = List.of(MekanismItems.ADVANCED_TIER_INSTALLER, MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
            for (var installer : upgrades) {
                var next = current.variant().next();
                owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
                test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(), "Consume each higher tier exactly once");
                current = (RedstoneFactoryTile) level.getBlockEntity(pos);
                test.assertTrue(current.variant() == next && current.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == facing,
                        "Carry orientation into the next matching pulverizing grade");
                assertCarried(test, current, carry, paid, remaining, originalSample);
            }
            test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(), "No transferred items should spill");
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, current);
            assertCarried(test, restored, carry, paid, remaining, originalSample);
            test.assertTrue(restored.canAccess(owner) && !restored.canAccess(visitor), "Keep Thermal ownership across all grades and a region readback");
            level.setBlockEntity(restored);
            test.runAfterDelay(32, () -> {
                test.assertTrue(restored.paid(0) == 0 && restored.energy() == 0 && inventory(restored).getStackInSlot(0).isEmpty(),
                        "Finish the original batch once using only the unpaid FE");
                assertProducts(test, restored, 0, carry, originalSample);
                int used = originalSample.getBoolean("consume_catalyst") ? 1 : 0;
                test.assertTrue(inventory(restored).getStackInSlot(9).getCount() == 7 - used, "Settle the original catalyst use sample once");
                System.out.println("MKE_PULVERIZING_FACTORY_MIGRATION paid=" + paid + " remaining_fe=" + remaining + " catalyst_used=" + used);
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 140)
    public static void ninePulverizingLanesKeepTheirSamplesWhenOneOutputBlocks(GameTestHelper test) {
        var variant = Variant.ULTIMATE_PULVERIZING;
        test.setBlock(FACTORY, variant.block());
        var machine = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        MachineParts.get(machine).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var input = machine.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var output = machine.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        var energy = machine.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        int catalystSlot = variant.feedSlots();
        var catalyst = new ItemStack(Items.FLINT, 27);
        test.assertTrue(input.getSlots() == catalystSlot + 1 && output.getSlots() == 36, "Separate feed lanes and a common catalyst buffer");
        test.assertTrue(input.insertItem(catalystSlot, catalyst, false).isEmpty(), "Load the shared catalyst");
        int budget = 0;
        for (int lane = 0; lane < variant.lines(); lane++) {
            var feed = new ItemStack(Items.COBBLESTONE);
            budget += RedstoneFactoryThermal.find(variant, feed, catalyst).energy();
            test.assertTrue(input.insertItem(lane, feed, false).isEmpty(), "Insert each feed separately");
        }
        int fullBudget = budget;
        test.assertTrue(energy.receiveEnergy(budget, false) == budget, "The factory must accept the exact nine-batch native budget");
        test.runAfterDelay(5, () -> {
            var samples = new CompoundTag[9];
            for (int lane = 0; lane < samples.length; lane++) {
                samples[lane] = work(machine, lane);
                test.assertTrue(machine.paid(lane) > 0 && !samples[lane].getList("outputs", Tag.TAG_COMPOUND).isEmpty(),
                        "Lock the nine original samples on separate lanes");
            }
            for (int index = 0; index < 4; index++) {
                inventory(machine).setStackInSlot(variant.outputStart(0) + index, new ItemStack(Items.STONE, 64));
            }
            test.runAfterDelay(30, () -> {
                int othersUsed = (int) Arrays.stream(samples).skip(1).filter(sample -> sample.getBoolean("consume_catalyst")).count();
                test.assertTrue(work(machine, 0).equals(samples[0]) && machine.energy() == fullBudget / samples.length - samples[0].getInt("paid")
                                && input.getStackInSlot(0).is(Items.COBBLESTONE)
                                && input.getStackInSlot(catalystSlot).getCount() == 27 - othersUsed,
                        "A blocked lane keeps paid FE, catalyst and sample while its neighbors finish");
                for (int lane = 1; lane < samples.length; lane++) {
                    test.assertTrue(input.getStackInSlot(lane).isEmpty() && machine.paid(lane) == 0, "Other lanes must finish independently");
                    assertProducts(test, machine, lane, List.of(), samples[lane]);
                }
                for (int index = 0; index < 4; index++) {
                    test.assertTrue(output.extractItem(index, 64, false).getCount() == 64, "Clear only the first lane's own outputs");
                }
                test.runAfterDelay(30, () -> {
                    test.assertTrue(machine.energy() == 0 && input.getStackInSlot(0).isEmpty() && machine.paid(0) == 0,
                            "Unblocking must settle the exact rest of the budget");
                    assertProducts(test, machine, 0, List.of(), samples[0]);
                    System.out.println("MKE_PULVERIZING_FACTORY_PARALLEL lanes=9 budget_fe=" + fullBudget + " isolated_samples=9");
                    test.succeed();
                });
            });
        });
    }

    static CompoundTag work(RedstoneFactoryTile tile, int lane) {
        return tile.saveWithoutMetadata().getList("paid_work", Tag.TAG_COMPOUND).getCompound(lane);
    }

    private static void assertCarried(GameTestHelper test, RedstoneFactoryTile tile, List<ItemStack> carry, int paid, int remaining, CompoundTag sample) {
        var items = inventory(tile);
        test.assertTrue(tile.energy() == remaining && tile.paid(0) == paid && work(tile, 0).equals(sample) && tile.xp() == 9
                        && items.getStackInSlot(0).is(Items.COBBLESTONE) && items.getStackInSlot(tile.variant().lines()).getCount() == 7
                        && MachineParts.get(tile).copyAt(0).getCount() == 8, "Carry all original paid work, catalyst, XP, FE and upgrade into lane one");
        for (int index = 0; index < carry.size(); index++) {
            test.assertTrue(ItemStack.matches(items.getStackInSlot(tile.variant().outputStart(0) + index), carry.get(index)),
                    "Carry each original output into its own position");
        }
    }

    static void assertProducts(GameTestHelper test, RedstoneFactoryTile tile, int lane, List<ItemStack> carried, CompoundTag sample) {
        var expected = new HashMap<Item, Integer>();
        for (var stack : carried) expected.merge(stack.getItem(), stack.getCount(), Integer::sum);
        var rolls = sample.getList("outputs", Tag.TAG_COMPOUND);
        for (int index = 0; index < rolls.size(); index++) {
            var stack = ItemStack.of(rolls.getCompound(index));
            expected.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        var actual = new HashMap<Item, Integer>();
        for (int index = 0; index < tile.variant().outputsPerLine(); index++) {
            var stack = inventory(tile).getStackInSlot(tile.variant().outputStart(lane) + index);
            if (!stack.isEmpty()) actual.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        test.assertTrue(actual.equals(expected), "The lane's output must equal its own first sample plus carried items, once");
    }
}
