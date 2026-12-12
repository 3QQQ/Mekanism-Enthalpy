package dev.mekenthalpy.tests;

import cofh.core.common.inventory.FluidFilterMenu;
import cofh.core.common.inventory.ItemFilterMenu;
import cofh.core.util.filter.BaseFluidFilter;
import cofh.core.util.filter.BaseItemFilter;
import cofh.core.util.filter.FilterHolderType;
import cofh.core.util.helpers.FilterHelper;
import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import java.util.UUID;
import mekanism.api.RelativeSide;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.ItemHandlerHelper;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekAutomationGameTest {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void nativeFilterMenusLockRealThermalAugmentsAndSaveRules(GameTestHelper test) {
        var level = test.getLevel();
        var owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "mke-filter-test"));
        var item = MekThermalPart.ITEM_FILTER.stack();
        var fluid = MekThermalPart.FLUID_FILTER.stack();
        test.assertTrue(FilterHelper.hasFilter(item) && FilterHelper.hasFilter(fluid), "Both filters have a native CoFH editor");
        owner.setItemInHand(InteractionHand.MAIN_HAND, item);
        var itemMenu = new ItemFilterMenu(5, level, owner.getInventory(), owner, FilterHolderType.ITEM.ordinal(), -1, BlockPos.ZERO);
        test.assertTrue(itemMenu.stillValid(owner) && itemMenu.getFilterSize() == 15 && itemMenu.getFilterStack() == item,
                "The item filter locks the held augment and provides fifteen ghost slots");
        itemMenu.getSlot(0).set(new ItemStack(Items.RAW_IRON));
        var config = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            config.writeBoolean(true).writeBoolean(false);
            itemMenu.handleConfigPacket(config);
        } finally {
            config.release();
        }
        itemMenu.removed(owner);
        var itemRules = new BaseItemFilter(15);
        itemRules.read(item.getOrCreateTag());
        test.assertTrue(itemRules.getItemRules().test(new ItemStack(Items.RAW_IRON))
                        && !itemRules.getItemRules().test(new ItemStack(Items.RAW_GOLD)),
                "Save and re-open item allow-list");
        owner.setItemInHand(InteractionHand.MAIN_HAND, fluid);
        var fluidMenu = new FluidFilterMenu(6, level, owner.getInventory(), owner, FilterHolderType.ITEM.ordinal(), -1, BlockPos.ZERO);
        test.assertTrue(fluidMenu.stillValid(owner) && fluidMenu.getFilterSize() == 15, "The fluid filter locks fifteen ghost slots");
        fluidMenu.removed(owner);
        owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void sidedItemFilterRejectsSimulationAndExecutionButAllowsExtraction(GameTestHelper test) {
        var machine = CrossSmelterGameTest.place(test, POS, ThermalEndpoints.ENERGIZED_SMELTER);
        var parts = MachineParts.get(machine);
        var filter = new BaseItemFilter(15);
        filter.setItems(List.of(new ItemStack(Items.RAW_IRON)));
        filter.setAllowList(true);
        var item = MekThermalPart.ITEM_FILTER.stack();
        filter.write(item.getOrCreateTag());
        var backup = item.copy();
        test.assertTrue(parts.install(0, MekThermalPart.REINFORCED.stack()) && parts.install(2, item)
                        && !parts.install(1, backup.copy()), "Authorize only one filter");
        var incoming = machine.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(AssertionError::new);
        var denied = new ItemStack(Items.RAW_GOLD, 3);
        for (boolean simulate : new boolean[]{true, false}) {
            test.assertTrue(ItemHandlerHelper.insertItem(incoming, denied, simulate).getCount() == 3,
                    "Deny gold in both simulation and execution");
        }
        test.assertTrue(ItemHandlerHelper.insertItem(incoming, new ItemStack(Items.RAW_IRON), false).isEmpty(), "Accept raw iron");
        var restored = CrossSmelterGameTest.readRegion(test, machine);
        var saved = MachineParts.get(restored);
        test.assertTrue(!saved.acceptsItem(denied) && ItemStack.matches(saved.remove(2), backup) && saved.acceptsItem(denied),
                "Persist filter NBT and stop filtering on removal");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void fluidFilterRejectsLavaAndPreservesDrain(GameTestHelper test) {
        var tank = CrossSmelterGameTest.place(test, POS, ResourceLocation.fromNamespaceAndPath("mekanism", "basic_fluid_tank"));
        var parts = MachineParts.get(tank);
        var filter = new BaseFluidFilter(15);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        var water = new FluidStack(Fluids.WATER, 1000);
        filter.setFluids(List.of(lava.copy()));
        filter.setAllowList(false);
        var item = MekThermalPart.FLUID_FILTER.stack();
        filter.write(item.getOrCreateTag());
        test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && parts.install(1, item), "Use a Thermal fluid filter on a MEK tank");
        var inlet = tank.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(AssertionError::new);
        var outlet = tank.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.DOWN).orElseThrow(AssertionError::new);
        test.assertTrue(!inlet.isFluidValid(0, lava) && inlet.fill(lava, FluidAction.SIMULATE) == 0 &&
                        inlet.fill(lava, FluidAction.EXECUTE) == 0 && inlet.fill(water, FluidAction.EXECUTE) == 1000,
                "Apply the deny-list only on import");
        test.assertTrue(outlet.drain(1000, FluidAction.EXECUTE).getAmount() == 1000 && !parts.remove(1).isEmpty()
                && inlet.fill(lava, FluidAction.EXECUTE) == 1000, "Drain and remove the filter without invalidating the connection");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void bulkEjectorMovesEightGroupsThroughNativeConfiguredSide(GameTestHelper test) {
        var factory = (TileEntityFactory<?>) CrossSmelterGameTest.place(test, POS,
                ResourceLocation.fromNamespaceAndPath("mekanism", "ultimate_smelting_factory"));
        var parts = MachineParts.get(factory);
        test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && parts.install(1, MekThermalPart.BULK.stack()), "Install bulk ejection");
        var config = factory.getConfig().getConfig(TransmissionType.ITEM);
        for (var side : RelativeSide.values()) {
            config.setDataType(side == RelativeSide.RIGHT ? DataType.OUTPUT : DataType.NONE, side);
        }
        var pos = factory.getBlockPos().relative(RelativeSide.RIGHT.getDirection(factory.getDirection()));
        test.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) test.getLevel().getBlockEntity(pos);
        var outputs = factory.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
        var items = List.of(Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.STONE, Items.GLASS, Items.BRICK, Items.BAKED_POTATO, Items.CHARCOAL, Items.COOKED_BEEF);
        for (int index = 0; index < outputs.size(); index++) {
            outputs.get(index).setStack(new ItemStack(items.get(index), 5));
        }
        config.setEjecting(false);
        factory.getEjector().tickServer();
        test.assertTrue(chest.isEmpty(), "Bulk ejection cannot bypass disabled auto-output");
        config.setEjecting(true);
        factory.getEjector().tickServer();
        int moved = items.stream().mapToInt(chest::countItem).sum();
        test.assertTrue(moved == 40 && outputs.stream().mapToInt(slot -> slot.getCount()).sum() == 5,
                "Eight distinct groups in one cycle, got " + moved);
        factory.getEjector().tickServer();
        test.assertTrue(items.stream().allMatch(item -> chest.countItem(item) == 5) && outputs.stream().allMatch(slot -> slot.isEmpty()),
                "The ninth group follows on the next tick with no loss or duplication");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 50)
    public static void nativeBinEjectsEightStacksDownAndKeepsTheRemainder(GameTestHelper test) {
        var spot = POS.above();
        test.setBlock(POS, Blocks.CHEST);
        var chest = (ChestBlockEntity) test.getBlockEntity(POS);
        var bin = (mekanism.common.tile.TileEntityBin) CrossSmelterGameTest.place(test, spot,
                ResourceLocation.fromNamespaceAndPath("mekanism", "basic_bin"));
        var parts = MachineParts.get(bin);
        test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && parts.install(1, MekThermalPart.BULK.stack()), "Bulk bin");
        bin.getBinSlot().setStack(new ItemStack(Items.STONE, 640));
        bin.setActive(true);
        test.runAfterDelay(1, () -> {
            int moved = chest.countItem(Items.STONE);
            test.assertTrue(moved == 512 && bin.getBinSlot().getCount() == 128, "Eight real stacks in one tick, observed " + moved);
            test.runAfterDelay(1, () -> {
                test.assertTrue(chest.countItem(Items.STONE) == 640 && bin.getBinSlot().isEmpty(), "The bin must never duplicate its reserve");
                test.succeed();
            });
        });
    }
}
