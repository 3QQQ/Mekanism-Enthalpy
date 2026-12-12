package dev.mekenthalpy.tests;

import cofh.core.common.inventory.ContainerMenuCoFH;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import java.util.Objects;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CrossSmelterGameTest {
    private static final BlockPos FIRST = new BlockPos(0, 1, 0);
    private static final BlockPos SECOND = new BlockPos(2, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 75)
    public static void nativeThermalMenuKeepsItsAugmentsAndSeparateTimedMekSlots(GameTestHelper test) {
        var tile = (MachineBlockEntity) place(test, new BlockPos(0, 1, 0), ThermalEndpoints.INDUCTION_SMELTER);
        var player = RedstoneFactoryGameTest.nearby(test);
        var menu = (ContainerMenuCoFH) tile.createMenu(42, player.getInventory(), player);
        var page = ((ThermalUpgradeMenu) menu).thermalUpgrades();
        test.assertTrue(page != null && page.supported() == 1 && menu.getNumAugmentSlots() == tile.augSize()
                        && !menu.getAugmentSlots().contains(page.input()) && !menu.getAugmentSlots().contains(page.output()),
                "The vanilla Thermal augments and the separate MEK input and return slots must coexist");
        test.assertTrue(menu.clickMenuButton(player, ThermalUpgradeMenu.State.OPEN), "Open the independent upgrade page");
        menu.setCarried(new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        menu.clicked(page.input().index, 0, ClickType.PICKUP, player);
        test.assertTrue(menu.getCarried().isEmpty() && page.input().getItem().getCount() == 8 && page.installed(0) == 0,
                "Stage the upgrades without applying them before the install timer");
        test.runAfterDelay(25, () -> {
            test.assertTrue(page.input().getItem().isEmpty() && page.installed(0) == 8,
                    "The native Thermal machine must tick the upgrade input even while idle");
            test.assertTrue(menu.clickMenuButton(player, ThermalUpgradeMenu.State.REMOVE)
                            && page.installed(0) == 7 && page.output().getItem().getCount() == 1,
                    "Uninstall only one into the return slot");
            menu.clicked(page.output().index, 0, ClickType.PICKUP, player);
            test.assertTrue(menu.getCarried().is(MekanismItems.SPEED_UPGRADE.get()) && page.output().getItem().isEmpty(),
                    "Take the returned upgrade through the existing machine menu");
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void thermalSpeedUsesExactRecipeEnergyAndReturnsUpgrade(GameTestHelper test) {
        checkThermalSpeed(test, ThermalEndpoints.REDSTONE_FURNACE, Items.RAW_IRON, Items.IRON_INGOT, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void thermalPulverizerUsesNativeSpeedUpgradeAndKeepsRecipeCost(GameTestHelper test) {
        checkThermalSpeed(test, ThermalEndpoints.PULVERIZER, Items.COBBLESTONE, Items.GRAVEL, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void thermalSawmillSpeedUsesTheStockLogBudget(GameTestHelper test) {
        checkThermalSpeed(test, ThermalEndpoints.SAWMILL, Items.OAK_LOG, Items.OAK_PLANKS, 6);
    }

    private static void checkThermalSpeed(GameTestHelper test, ResourceLocation machine, Item input, Item output, int amount) {
        var plain = (MachineBlockEntity) place(test, FIRST, machine);
        var speed = (MachineBlockEntity) place(test, SECOND, machine);
        var speedParts = Objects.requireNonNull(MachineParts.get(speed));
        var installed = new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8);
        test.assertTrue(speedParts.install(0, installed) && installed.isEmpty() && speedParts.speedMultiplier() > 1,
                "Eight real Mekanism speed upgrades must be installed only once");
        test.assertTrue(speedParts.remove(0).getCount() == 8 && speedParts.speedMultiplier() == 1,
                "Removing the speed upgrade must return the full original stack and baseline speed");
        test.assertTrue(speedParts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)), "Reinstallation must work");
        assertLooseDrop(test, speed, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var restored = (MachineBlockEntity) readRegion(test, speed);
        test.assertTrue(MachineParts.get(restored).copyAt(0).getCount() == 8, "The actual region file must keep all speed upgrades");
        var level = test.getLevel();
        level.setBlockEntity(restored);
        int initialEnergy = 10_000;
        primeThermal(test, plain, input, initialEnergy);
        primeThermal(test, restored, input, initialEnergy);
        int[] finish = {-1, -1};
        test.onEachTick(() -> {
            recordThermalFinish(test, plain, output, amount, finish, 0);
            recordThermalFinish(test, restored, output, amount, finish, 1);
            if (finish[0] >= 0 && finish[1] >= 0) {
                int plainCost = initialEnergy - plain.getEnergyStorage().getEnergyStored();
                int quickCost = initialEnergy - restored.getEnergyStorage().getEnergyStored();
                test.assertTrue(finish[1] < finish[0] && plainCost > 0 && quickCost == plainCost,
                        "Speed must finish earlier with the same FE and exactly one batch (" + finish[1] + "/" + finish[0]
                                + " ticks; " + quickCost + "/" + plainCost + " FE)");
                System.out.println("MKE_PHASE7_THERMAL plain=" + finish[0] + " fast=" + finish[1] + " total_fe=" + quickCost + " machine=" + machine);
                test.succeed();
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void mekThermalStorageSurvivesRegionReadAndKeepsNativeCost(GameTestHelper test) {
        checkMekThermalStorage(test, ThermalEndpoints.ENERGIZED_SMELTER, Items.RAW_IRON, Items.IRON_INGOT, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void mekCrusherUsesThermalPartsAndKeepsNativeCost(GameTestHelper test) {
        checkMekThermalStorage(test, ThermalEndpoints.CRUSHER, Items.COBBLESTONE, Items.GRAVEL, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void precisionSawmillAcceptsThermalPartsAndKeepsNativeCost(GameTestHelper test) {
        checkMekThermalStorage(test, ThermalEndpoints.PRECISION_SAWMILL, Items.OAK_LOG, Items.OAK_PLANKS, 6);
    }

    private static void checkMekThermalStorage(GameTestHelper test, ResourceLocation machine, Item input, Item output, int amount) {
        var plain = (TileEntityProgressMachine<?>) place(test, FIRST, machine);
        var equipped = (TileEntityProgressMachine<?>) place(test, SECOND, machine);
        var parts = Objects.requireNonNull(MachineParts.get(equipped));
        var component = part(ThermalEndpoints.HARDENED_COMPONENT);
        var coil = part(ThermalEndpoints.STORAGE_COIL);
        var baseCapacity = mekEnergy(equipped).getMaxEnergy().copy();
        test.assertTrue(!parts.install(1, coil) && coil.getCount() == 1, "A coil must require the component and leave the cursor intact");
        test.assertTrue(parts.install(0, component) && component.isEmpty()
                        && mekEnergy(equipped).getMaxEnergy().equals(baseCapacity.multiply(2)),
                "The official hardened component must provide exactly twice the original capacity");
        test.assertTrue(parts.install(1, coil) && coil.isEmpty() && parts.remove(0).isEmpty()
                        && mekEnergy(equipped).getMaxEnergy().equals(baseCapacity.multiply(12)),
                "The official storage coil must compose with the hardened component and keep its prerequisite");
        assertLooseDrop(test, equipped, part(ThermalEndpoints.HARDENED_COMPONENT));
        assertLooseDrop(test, equipped, part(ThermalEndpoints.STORAGE_COIL));
        mekEnergy(equipped).setEnergy(baseCapacity.multiply(3));
        test.assertTrue(parts.remove(1).isEmpty(), "An over-capacity coil cannot be removed before its stored energy is safe");
        var restored = (TileEntityProgressMachine<?>) readRegion(test, equipped);
        var restoredParts = Objects.requireNonNull(MachineParts.get(restored));
        test.assertTrue(ItemStack.isSameItemSameTags(restoredParts.copyAt(0), part(ThermalEndpoints.HARDENED_COMPONENT))
                        && ItemStack.isSameItemSameTags(restoredParts.copyAt(1), part(ThermalEndpoints.STORAGE_COIL))
                        && mekEnergy(restored).getEnergy().equals(baseCapacity.multiply(3))
                        && mekEnergy(restored).getMaxEnergy().equals(baseCapacity.multiply(12)),
                "Both official parts, expanded capacity and excess energy must survive actual region readback");
        test.getLevel().setBlockEntity(restored);
        var expectedRate = mekEnergy(plain).getEnergyPerTick().copy();
        int duration = plain.getTicksRequired();
        var budget = expectedRate.multiply(duration);
        primeMek(plain, input, budget);
        primeMek(restored, input, budget);
        test.runAfterDelay(duration + 7, () -> {
            test.assertTrue(mekOutput(plain).is(output) && mekOutput(plain).getCount() == amount
                            && mekOutput(restored).is(output) && mekOutput(restored).getCount() == amount
                            && mekEnergy(plain).getEnergy().isZero() && mekEnergy(restored).getEnergy().isZero(),
                    "Both machines must produce once and pay the exact same native rate");
            var removedCoil = restoredParts.remove(1);
            var removedComponent = restoredParts.remove(0);
            test.assertTrue(ItemStack.isSameItemSameTags(removedCoil, part(ThermalEndpoints.STORAGE_COIL)) && removedCoil.getCount() == 1
                            && ItemStack.isSameItemSameTags(removedComponent, part(ThermalEndpoints.HARDENED_COMPONENT)) && removedComponent.getCount() == 1
                            && mekEnergy(restored).getMaxEnergy().equals(baseCapacity), "Removing parts must return each once and restore the native capacity");
            System.out.println("MKE_PHASE7_MEK native_ticks=" + duration + " total_j=" + budget + " storage=" + baseCapacity + "/" + baseCapacity.multiply(12) + " machine=" + machine);
            test.succeed();
        });
    }

    static BlockEntity place(GameTestHelper test, BlockPos pos, ResourceLocation id) {
        Block block = Objects.requireNonNull(ForgeRegistries.BLOCKS.getValue(id));
        test.setBlock(pos, block);
        return Objects.requireNonNull(test.getBlockEntity(pos));
    }

    static ItemStack part(ResourceLocation id) {
        return new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id)));
    }

    private static void assertLooseDrop(GameTestHelper test, BlockEntity tile, ItemStack expected) {
        var state = tile.getBlockState();
        var drops = Block.getDrops(state, test.getLevel(), tile.getBlockPos(), tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
        int parts = drops.stream().filter(drop -> drop.is(expected.getItem())).mapToInt(ItemStack::getCount).sum();
        test.assertTrue(parts == expected.getCount()
                        && drops.stream().filter(drop -> drop.is(state.getBlock().asItem())).allMatch(drop ->
                        !drop.save(new CompoundTag()).toString().contains("mekenthalpy:cross_machine_parts")),
                "Ordinary block loot must release exactly the installed parts, with no second copy in the machine item");
    }

    private static void primeThermal(GameTestHelper test, MachineBlockEntity tile, Item input, int energy) {
        var items = tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        test.assertTrue(items.insertItem(0, new ItemStack(input), false).isEmpty(), "Thermal input must accept the stock recipe");
        tile.getEnergyStorage().setEnergyStored(energy);
    }

    private static void recordThermalFinish(GameTestHelper test, MachineBlockEntity tile, Item output, int amount, int[] finish, int index) {
        if (finish[index] >= 0) {
            return;
        }
        var items = tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        int count = 0;
        for (int slot = 1; slot < items.getSlots(); slot++) {
            var stack = items.getStackInSlot(slot);
            if (stack.is(output)) {
                count += stack.getCount();
            }
        }
        if (count > 0) {
            test.assertTrue(count == amount && items.getStackInSlot(0).isEmpty(), "Thermal must output exactly once");
            finish[index] = (int) test.getTick();
        }
    }

    static MachineEnergyContainer<?> mekEnergy(TileEntityMekanism tile) {
        return (MachineEnergyContainer<?>) tile.getEnergyContainers(null).get(0);
    }

    private static void primeMek(TileEntityProgressMachine<?> tile, Item input, FloatingLong energy) {
        tile.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(input));
        mekEnergy(tile).setEnergy(energy);
    }

    private static ItemStack mekOutput(TileEntityProgressMachine<?> tile) {
        return tile.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow().getStack();
    }

    static BlockEntity readRegion(GameTestHelper test, BlockEntity tile) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.getChunkSource().save(true);
        var chunk = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ()).findFirst().orElseThrow();
        var restored = Objects.requireNonNull(BlockEntity.loadStatic(pos, tile.getBlockState(), saved));
        restored.setLevel(level);
        return restored;
    }
}
