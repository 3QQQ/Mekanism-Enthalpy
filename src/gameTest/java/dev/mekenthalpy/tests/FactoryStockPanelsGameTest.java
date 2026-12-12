package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.*;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryStockPanelsGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty")
    public static void factoryControlsDrivePortsRedstoneAndSecurity(GameTestHelper test) {
        test.setBlock(POS, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var owner = nearby(test);
        var visitor = nearby(test);
        tile.assignOwner(owner.getGameProfile());
        int west = FactoryControls.relativeSide(Direction.WEST, tile.facing());
        int command = FactoryControls.SIDE_BUTTON + west * FactoryControls.SIDE_MODES;
        test.assertTrue(tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).isPresent()
                && tile.changeControls(owner, command + FactoryControls.NONE)
                && !tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).isPresent(), "Disable the actual side");
        tile.changeControls(owner, command + FactoryControls.INPUT);
        tile.changeControls(owner, FactoryControls.TRANSFER_BUTTON + 1);
        test.setBlock(POS.west(), Blocks.CHEST);
        var chest = (ChestBlockEntity) test.getBlockEntity(POS.west());
        chest.setItem(0, new ItemStack(Items.RAW_IRON, 3));
        test.runAfterDelay(24, () -> {
            test.assertTrue(chest.getItem(0).isEmpty() && inventory(tile).getStackInSlot(0).getCount() == 3, "Pull input from the chest");
            test.assertTrue(!tile.changeControls(visitor, FactoryControls.SECURITY_BUTTON + 1)
                            && tile.changeControls(owner, FactoryControls.SECURITY_BUTTON + 1)
                            && !tile.canAccess(visitor), "Respect the factory owner");
            tile.changeControls(owner, FactoryControls.REDSTONE_BUTTON + 2);
            tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(2_000, false);
            RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
            test.assertTrue(tile.paid(0) == 0 && tile.energy() == 2_000, "Wait for a redstone signal");
            test.setBlock(POS.east(), Blocks.REDSTONE_BLOCK);
            RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
            test.assertTrue(tile.paid(0) > 0, "Process when powered");
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
            test.assertTrue(restored.controls().redstone() == 2 && restored.controls().transfer() == 1
                            && restored.controls().side(west) == FactoryControls.INPUT && !restored.canAccess(visitor),
                    "Persist the settings");
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void thermalCoilCarriesFromTheOriginalMachineAndExpandsCapacity(GameTestHelper test) {
        var owner = nearby(test);
        var nativeFurnace = (MachineBlockEntity) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.REDSTONE_FURNACE);
        var coil = CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL);
        nativeFurnace.getSlot(nativeFurnace.invSize() - nativeFurnace.augSize()).setItemStack(coil.copy());
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(owner, nativeFurnace.getBlockPos()).consumesAction(), "Carry a real Thermal augment");
        var factory = (RedstoneFactoryTile) test.getBlockEntity(POS);
        int base = Variant.BASIC.capacity();
        test.assertTrue(factory.stockAugments().getItem(0).is(coil.getItem()) && factory.energyCapacity() > base,
                "Apply coil storage from the independent augmentation inventory");
        var energy = factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        energy.receiveEnergy(base, false);
        energy.receiveEnergy(1, false);
        test.assertTrue(factory.energy() == base + 1 && !factory.canModifyAugment(0, ItemStack.EMPTY),
                "Protect the extra FE before removing the capacity augment");
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        test.assertTrue(restored.stockAugments().getItem(0).is(coil.getItem()) && restored.energy() == base + 1,
                "The augmentation inventory and expanded buffer persist");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void factoryUsesNativeFiltersOnAutomationAndPreservesSavedConfiguration(GameTestHelper test) {
        var owner = nearby(test);
        var original = (MachineBlockEntity) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.REDSTONE_FURNACE);
        var item = dev.mekenthalpy.integration.thermal.MekThermalPart.ITEM_FILTER.stack();
        original.getSlot(original.invSize() - original.augSize()).setItemStack(item.copy());
        var saved = original.saveWithoutMetadata();
        var filter = new cofh.core.util.filter.BaseItemFilter(15);
        filter.setItems(java.util.List.of(new ItemStack(Items.RAW_IRON)));
        filter.setAllowList(true);
        filter.write(saved);
        original.load(saved);
        test.assertTrue(original.saveWithoutMetadata().getCompound("Filter").getBoolean("AllowList"), "The original furnace must contain a real filter");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(owner, original.getBlockPos()).consumesAction(), "A configured filter must not block the upgrade");
        var factory = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var port = inventory(factory);
        var denied = new ItemStack(Items.RAW_GOLD);
        test.assertTrue(factory.stockAugments().getItem(0).getOrCreateTag().getCompound("Filter").getBoolean("AllowList")
                        && !port.isItemValid(0, denied) && !port.insertItem(0, denied.copy(), true).isEmpty()
                        && !port.insertItem(0, denied.copy(), false).isEmpty()
                        && port.insertItem(0, new ItemStack(Items.RAW_IRON), false).isEmpty(),
                "Carry the exact allow-list and apply it to real and simulated factory input");
        var after = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        test.assertTrue(!inventory(after).isItemValid(1, denied), "Factory filter survives region IO");
        factory.stockAugments().removeItemNoUpdate(0);
        factory.stockAugments().setChanged();
        test.assertTrue(port.insertItem(1, denied, false).isEmpty(), "Existing connections immediately respect filter removal");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void nativeFluidFilterAppliesOnlyToAFactoryWithAnInlet(GameTestHelper test) {
        var filtered = dev.mekenthalpy.integration.thermal.MekThermalPart.FLUID_FILTER.stack();
        var filter = new cofh.core.util.filter.BaseFluidFilter(15);
        var water = new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000);
        filter.setFluids(java.util.List.of(water.copy()));
        filter.setAllowList(false);
        filter.write(filtered.getOrCreateTag());
        test.setBlock(POS, Variant.BASIC.block());
        var furnace = (RedstoneFactoryTile) test.getBlockEntity(POS);
        test.assertTrue(!furnace.canModifyAugment(0, filtered), "Do not offer a fluid filter to a dry furnace");
        test.setBlock(POS, Variant.BASIC_BOTTLING.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var port = factory.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        test.assertTrue(factory.canModifyAugment(0, filtered)
                        && port.fill(water, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == 1000,
                "Water can enter the stock bottling factory");
        factory.stockAugments().setItem(0, filtered);
        test.assertTrue(port.fill(water, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE) == 0
                        && port.fill(water, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0,
                "Installed fluid filter rejects both simulation and actual automation");
        test.succeed();
    }
}
