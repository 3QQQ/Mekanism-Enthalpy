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
}
