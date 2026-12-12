package dev.mekenthalpy.menu;

import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.RockMelterTile;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class RockMelterMenu extends MekanismTileContainer<RockMelterTile> {
    public static final int TOGGLE_SOURCE = 0;

    public RockMelterMenu(ContainerTypeRegistryObject<MekanismTileContainer<RockMelterTile>> type, int id,
                          Inventory inventory, RockMelterTile tile) {
        super(type, id, inventory, tile);
    }

    @Override
    protected int getInventoryXOffset() {
        return super.getInventoryXOffset() + FactoryGridLayout.FLUID_OUTPUT.playerInventoryOffset(getTileEntity().lineCount());
    }

    @Override
    protected int getInventoryYOffset() {
        return super.getInventoryYOffset() + (getTileEntity().lineCount() > 1 ? FactoryGridLayout.FLUID_OUTPUT.inventoryOffset : 0);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        return button == TOGGLE_SOURCE && player instanceof ServerPlayer owner && owner.containerMenu == this
                && stillValid(owner) && canPlayerAccess(owner) && getTileEntity().toggleMeltingSource();
    }
}
