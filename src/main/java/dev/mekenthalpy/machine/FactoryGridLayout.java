package dev.mekenthalpy.machine;

import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.entity.player.Inventory;

/** Shared slot and gauge coordinates for the Mekanism menu and its screen. */
public enum FactoryGridLayout {
    DUAL_INPUT(48, 49, 82),
    TRIPLE_INPUT(58, 67, 100),
    SAWING(40, 47, 28, 1),
    COMPACT_PROCESSING(21, 47, 28, 1),
    COLD_FORMING(21, 43, 28, 1),
    BREWING(40, 47, 28, 2),
    FLUID_TRANSPOSING(21, 47, 28, 2),
    ORGANIC_INFUSING(50, 57, 28, 1),
    FLUID_OUTPUT(21, 40, 28, 1),
    FLUID_ONLY(21, 43, 28, 3);

    public static final int POWER_SLOT_X = 7;
    public static final int HEADER_INSET = 6;
    public static final int PRIMARY_INPUT_Y = 13 + HEADER_INSET;
    public static final int SECONDARY_INPUT_Y = 31 + HEADER_INSET;
    public static final int TERTIARY_INPUT_Y = SECONDARY_INPUT_Y + 18;
    private static final int SLOT_ROW_STEP = 19;
    public static final int FLUID_TANK_Y = 24;
    // Inventory coordinates address the item area one pixel inside the slot frame.
    public static final int FLUID_INPUT_Y = FLUID_TANK_Y + 1;
    public static final int FLUID_SECONDARY_INPUT_Y = FLUID_INPUT_Y + SLOT_ROW_STEP;
    public static final int FLUID_POWER_X = 8;
    public static final int FLUID_POWER_Y = FLUID_INPUT_Y;
    public static final int FLUID_POWER_BAR_Y = FLUID_POWER_Y + SLOT_ROW_STEP;
    public static final int FLUID_BUCKET_Y = 77;
    public static final int FLUID_CONTAINER_RETURN_Y = FLUID_BUCKET_Y + SLOT_ROW_STEP;
    private static final int FLUID_COLUMN_WIDTH = 21;
    private static final int FLUID_LANES_LEFT = 28;
    private static final int FLUID_DOCK_GAP = 4;
    private static final int FLUID_DOCK_RIGHT = 4;

    public final int inventoryOffset;
    public final int progressY;
    public final int powerBarHeight;
    private final int fluidColumns;

    FactoryGridLayout(int inventoryOffset, int progressY, int powerBarHeight) {
        this(inventoryOffset, progressY, powerBarHeight, 0);
    }

    FactoryGridLayout(int inventoryOffset, int progressY, int powerBarHeight, int fluidColumns) {
        this.inventoryOffset = inventoryOffset + HEADER_INSET;
        this.progressY = progressY + HEADER_INSET;
        this.powerBarHeight = powerBarHeight;
        this.fluidColumns = fluidColumns;
    }

    public int outputY() {
        return progressY + 24;
    }

    public int secondaryOutputY() {
        return outputY() + SLOT_ROW_STEP;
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

    public boolean hasVerticalFluidPorts() {
        return fluidColumns != 0;
    }

    public int panelWidth(int lines) {
        if (!hasVerticalFluidPorts()) {
            return width(lines);
        }
        return Math.max(176, FLUID_LANES_LEFT + fluidLaneWidth(lines) + FLUID_DOCK_GAP + fluidColumns * FLUID_COLUMN_WIDTH + FLUID_DOCK_RIGHT);
    }

    public int playerInventoryOffset(int lines) {
        return hasVerticalFluidPorts() ? (panelWidth(lines) - 176) / 2 : inventoryXOffset(lines);
    }

    public int tankX(int port, int lines) {
        return panelWidth(lines) - FLUID_DOCK_RIGHT - (fluidColumns - port) * FLUID_COLUMN_WIDTH;
    }

    public int laneX(int line, int lines) {
        if (!hasVerticalFluidPorts()) {
            return processX(line, lines);
        }
        int extra = tankX(0, lines) - FLUID_DOCK_GAP - FLUID_LANES_LEFT - fluidLaneWidth(lines);
        return FLUID_LANES_LEFT + extra / 2 + line * fluidLanePitch(lines);
    }

    private static int fluidLaneWidth(int lines) {
        return 16 + (lines - 1) * fluidLanePitch(lines);
    }

    private static int fluidLanePitch(int lines) {
        return switch (lines) {
            case 3 -> 34;
            case 5 -> 26;
            case 7 -> 21;
            default -> 19;
        };
    }

    public <TILE extends TileEntityMekanism> MekanismTileContainer<TILE> createMenu(
            ContainerTypeRegistryObject<MekanismTileContainer<TILE>> type, int id, Inventory inventory, TILE tile, int lines) {
        return new MekanismTileContainer<>(type, id, inventory, tile) {
            @Override
            protected int getInventoryXOffset() {
                return super.getInventoryXOffset() + playerInventoryOffset(lines);
            }

            @Override
            protected int getInventoryYOffset() {
                return super.getInventoryYOffset() + inventoryOffset;
            }
        };
    }
}
