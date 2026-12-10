package dev.mekenthalpy.machine;

import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.entity.player.Inventory;

/** Shared slot and gauge coordinates for the Mekanism menu and its screen. */
public enum FactoryGridLayout {
    DUAL_INPUT(48, 49, 96, 82),
    TRIPLE_INPUT(58, 67, 96, 100),
    SAWING(21, 33, 96, 73),
    COMPACT_PROCESSING(1, 33, 76, 52),
    COLD_FORMING(15, 31, 78, 50),
    BREWING(48, 33, 77, 52),
    SINGLE_INPUT(30, 33, 77, 52),
    FLUID_OUTPUT(7, 33, 56, 41),
    FLUID_ONLY(20, 33, 65, 32);

    public static final int POWER_SLOT_X = 7;
    public static final int HEADER_INSET = 6;
    public static final int PRIMARY_INPUT_Y = 13 + HEADER_INSET;
    public static final int SECONDARY_INPUT_Y = 31 + HEADER_INSET;
    public static final int TERTIARY_INPUT_Y = SECONDARY_INPUT_Y + 18;

    public final int inventoryOffset;
    public final int progressY;
    public final int fluidY;
    public final int powerBarHeight;

    FactoryGridLayout(int inventoryOffset, int progressY, int fluidY, int powerBarHeight) {
        this.inventoryOffset = inventoryOffset + HEADER_INSET;
        this.progressY = progressY + HEADER_INSET;
        this.fluidY = fluidY + HEADER_INSET;
        this.powerBarHeight = powerBarHeight;
    }

    public int outputY() {
        return progressY + 24;
    }

    public int secondaryOutputY() {
        return outputY() + (this == SAWING ? 20 : 19);
    }

    public static int width(int lines) {
        return lines == 9 ? 210 : 176;
    }

    public static int inventoryXOffset(int lines) {
        return lines == 9 ? 18 : 0;
    }

    public static int processX(int line, int lines) {
        return switch (lines) {
            case 3 -> 55 + line * 38;
            case 5 -> 35 + line * 26;
            case 7 -> 29 + line * 19;
            default -> 27 + line * 19;
        };
    }

    public <TILE extends TileEntityMekanism> MekanismTileContainer<TILE> createMenu(
            ContainerTypeRegistryObject<MekanismTileContainer<TILE>> type, int id, Inventory inventory, TILE tile, int lines) {
        return new MekanismTileContainer<>(type, id, inventory, tile) {
            @Override
            protected int getInventoryXOffset() {
                return super.getInventoryXOffset() + inventoryXOffset(lines);
            }

            @Override
            protected int getInventoryYOffset() {
                return super.getInventoryYOffset() + inventoryOffset;
            }
        };
    }
}
