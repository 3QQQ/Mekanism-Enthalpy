package dev.mekenthalpy.menu;

import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;

public final class InductionReclaimerMenu extends MekanismTileContainer<InductionReclaimerTile> {
    public InductionReclaimerMenu(int id, Inventory inventory, InductionReclaimerTile tile) {
        super(tile.lineCount() == 1 ? InductionReclaimerBlocks.MENU : InductionReclaimerBlocks.FACTORY_MENU, id, inventory, tile);
    }

    @Override
    protected int getInventoryXOffset() {
        return super.getInventoryXOffset() + FactoryGridLayout.inventoryXOffset(getTileEntity().lineCount());
    }

    @Override
    protected int getInventoryYOffset() {
        return super.getInventoryYOffset() + (getTileEntity().lineCount() == 1 ? 0 : getTileEntity().factoryLayout().inventoryOffset);
    }

}
