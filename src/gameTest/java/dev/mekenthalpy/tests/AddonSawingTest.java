package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class AddonSawingTest {
    @GameTest(template = "power", batch = "addonResin", timeoutTicks = 600)
    public static void externalSawingFactoriesProduceDrainableResin(GameTestHelper test) {
        var level = test.getLevel();
        var tiles = new java.util.ArrayList<TileEntityMekanism>();
        for (String name : new String[]{"evolvedmekanism:multiversal_sawing_factory", "mekanism_extras:absolute_sawing_factory"}) {
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(name));
            if (block.isEmpty()) continue;
            var pos = test.absolutePos(new BlockPos(1, 3, 1 + 3 * tiles.size()));
            level.setBlockAndUpdate(pos, block.get().defaultBlockState());
            var tile = (TileEntityMekanism) level.getBlockEntity(pos);
            tiles.add(tile);
            test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED,
                  "Integral " + name);
            test.assertTrue(MachineUpgrades.installAugment(tile, 0, EnthalpyItems.RESIN_AUGMENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED,
                  "Resin " + name);
            tile.getEnergyContainers(null).getFirst().setEnergy(tile.getEnergyContainers(null).getFirst().getMaxEnergy());
            var source = tile.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow();
            source.setStack(new ItemStack(Items.OAK_LOG));
        }
        test.runAfterDelay(300, () -> {
            for (var tile : tiles) {
                var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), Direction.DOWN);
                test.assertTrue(handler != null && handler.getFluidInTank(0).getAmount() == 3,
                      "Resin output " + tile.getBlockState() + " " + (handler == null ? "no port" : handler.getFluidInTank(0)));
            }
            test.succeed();
        });
    }
}
