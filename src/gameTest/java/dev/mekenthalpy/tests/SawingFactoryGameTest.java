package dev.mekenthalpy.tests;

import cofh.lib.api.control.ISecurable.AccessMode;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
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
public final class SawingFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);
    private static final ResourceLocation SAWDUST = ResourceLocation.tryParse("thermal:sawdust");

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sawingTransfersAllFourNativeOutputsAndPaidWorkThroughEveryTier(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.SAWMILL);
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var owner = nearby(test);
        var visitor = nearby(test);
        source.securityControl().setOwner(owner.getGameProfile());
        source.securityControl().setAccess(AccessMode.PRIVATE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, MekanismItems.BASIC_TIER_INSTALLER.get().getDefaultInstance());
        visitor.setItemInHand(InteractionHand.MAIN_HAND, MekanismItems.BASIC_TIER_INSTALLER.get().getDefaultInstance());
        test.assertTrue(useInstaller(visitor, pos) == InteractionResult.FAIL && visitor.getMainHandItem().getCount() == 1,
                "The real Thermal private setting must stop unauthorized conversion");
        source.getSlot(5).setItemStack(new ItemStack(Items.REDSTONE));
        test.assertTrue(useInstaller(owner, pos) == InteractionResult.FAIL && owner.getMainHandItem().getCount() == 1
                        && level.getBlockEntity(pos) == source && source.getSlot(5).getItemStack().is(Items.REDSTONE),
                "A configured charging slot and installer must stay intact when conversion is blocked");
        source.getSlot(5).setItemStack(ItemStack.EMPTY);
        var log = new ItemStack(Items.OAK_LOG);
        var sawdust = CrossSmelterGameTest.part(SAWDUST);
        var carry = List.of(new ItemStack(Items.OAK_PLANKS, 2), sawdust.copyWithCount(3), new ItemStack(Items.BIRCH_PLANKS, 5), new ItemStack(Items.STICK, 4));
        var recipe = RedstoneFactoryThermal.find(Variant.BASIC_SAWING, log, ItemStack.EMPTY);
        test.assertTrue(recipe != null && recipe.energy() == 1000 && recipe.products().size() == 2
                        && recipe.products().get(1).chance() == 1.25F,
                "Use the actual Thermal oak recipe with its guaranteed and fractional sawdust");
        source.getSlot(0).setItemStack(log);
        for (int i = 0; i < carry.size(); i++) source.getSlot(1 + i).setItemStack(carry.get(i));
        source.getXpStorage().setXpStored(12);
        source.getEnergyStorage().setEnergyStored(recipe.energy());
        test.assertTrue(MachineParts.get(source).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)),
                "The matching Thermal stock machine must retain the original speed upgrades");

        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = source.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= recipe.energy()) return;
            converted[0] = true;
            int paid = recipe.energy() - remaining;
            var facing = source.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(), "Consume one basic installer");
            var current = (RedstoneFactoryTile) level.getBlockEntity(pos);
            test.assertTrue(current.variant() == Variant.BASIC_SAWING, "The starting factory must be the sawing variant");
            var sample = work(current, 0);
            assertSample(test, sample);
            assertCarried(test, current, carry, sample, paid, remaining);
            var installers = List.of(MekanismItems.ADVANCED_TIER_INSTALLER, MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
            for (var installer : installers) {
                var next = current.variant().next();
                owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
                test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(), "Consume each tier installer once");
                current = (RedstoneFactoryTile) level.getBlockEntity(pos);
                test.assertTrue(current.variant() == next && current.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == facing,
                        "Advance the original machine orientation to the correct factory variant");
                assertCarried(test, current, carry, sample, paid, remaining);
            }
            test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(), "Conversion must not spill carried items or parts");
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, current);
            assertCarried(test, restored, carry, sample, paid, remaining);
            test.assertTrue(restored.canAccess(owner) && !restored.canAccess(visitor), "Keep Thermal access rules after a region readback");
            level.setBlockEntity(restored);
            test.runAfterDelay(16, () -> {
                test.assertTrue(restored.paid(0) == 0 && restored.energy() == 0 && inventory(restored).getStackInSlot(0).isEmpty(),
                        "The upgraded machine must use just the prepaid batch's remaining FE and consume one original log");
                assertProducts(test, restored, 0, carry, sample);
                System.out.println("MKE_SAWING_FACTORY_MIGRATION paid=" + paid + " remaining_fe=" + remaining + " carried_outputs=4");
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nineSawingLanesSettleTheirLockedSawdustAroundAFullOutput(GameTestHelper test) {
        var variant = Variant.ULTIMATE_SAWING;
        test.setBlock(FACTORY, variant.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        MachineParts.get(factory).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 4));
        var input = factory.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var output = factory.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        var power = factory.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        test.assertTrue(input.getSlots() == 9 && output.getSlots() == 36 && power.receiveEnergy(9000, false) == 9000,
                "Use nine isolated log slots, thirty-six output slots, and the exact full FE budget");
        for (int lane = 0; lane < 9; lane++) {
            test.assertTrue(input.insertItem(lane, new ItemStack(Items.OAK_LOG), false).isEmpty(), "Insert every log using the normal sided capability");
        }
        test.runAfterDelay(4, () -> {
            var samples = new CompoundTag[9];
            for (int lane = 0; lane < 9; lane++) {
                samples[lane] = work(factory, lane);
                test.assertTrue(factory.paid(lane) > 0, "Each line must have begun its own paid job");
                assertSample(test, samples[lane]);
            }
            for (int slot = 0; slot < 4; slot++) inventory(factory).setStackInSlot(variant.outputStart(0) + slot, new ItemStack(Items.STONE, 64));
            test.runAfterDelay(25, () -> {
                test.assertTrue(work(factory, 0).equals(samples[0]) && factory.energy() == 1000 - samples[0].getInt("paid")
                                && input.getStackInSlot(0).is(Items.OAK_LOG), "The blocked line must preserve the entire first result and unpaid FE");
                for (int lane = 1; lane < 9; lane++) {
                    test.assertTrue(input.getStackInSlot(lane).isEmpty() && factory.paid(lane) == 0, "The other eight lines may finish independently");
                    assertProducts(test, factory, lane, List.of(), samples[lane]);
                }
                for (int slot = 0; slot < 4; slot++) test.assertTrue(output.extractItem(slot, 64, false).getCount() == 64, "Clear only the blocked line");
                test.runAfterDelay(25, () -> {
                    test.assertTrue(factory.energy() == 0 && input.getStackInSlot(0).isEmpty() && factory.paid(0) == 0,
                            "Finish exactly one original batch when space is available again");
                    assertProducts(test, factory, 0, List.of(), samples[0]);
                    System.out.println("MKE_SAWING_FACTORY_PARALLEL budget_fe=9000 planks=54 retained_samples=9");
                    test.succeed();
                });
            });
        });
    }

    private static void assertSample(GameTestHelper test, CompoundTag sample) {
        var products = sample.getList("outputs", Tag.TAG_COMPOUND);
        var boards = ItemStack.of(products.getCompound(0));
        var sawdust = ItemStack.of(products.getCompound(1));
        test.assertTrue(products.size() == 2 && boards.is(Items.OAK_PLANKS) && boards.getCount() == 6
                        && sawdust.is(CrossSmelterGameTest.part(SAWDUST).getItem()) && sawdust.getCount() >= 1 && sawdust.getCount() <= 2,
                "Lock six boards, one guaranteed sawdust and at most one fractional extra");
    }

    private static void assertCarried(GameTestHelper test, RedstoneFactoryTile factory, List<ItemStack> outputs, CompoundTag sample, int paid, int remaining) {
        var items = inventory(factory);
        test.assertTrue(factory.energy() == remaining && factory.paid(0) == paid && work(factory, 0).equals(sample)
                        && factory.xp() == 12 && items.getStackInSlot(0).is(Items.OAK_LOG) && MachineParts.get(factory).copyAt(0).getCount() == 8,
                "Carry the original first line, sample, permissions, parts and FE as one transfer");
        for (int i = 0; i < outputs.size(); i++) test.assertTrue(ItemStack.matches(items.getStackInSlot(factory.variant().outputStart(0) + i), outputs.get(i)),
                "Keep the native output at its original relative position");
    }
}
