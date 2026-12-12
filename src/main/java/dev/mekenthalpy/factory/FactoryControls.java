package dev.mekenthalpy.factory;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class FactoryControls {
    public static final int NONE = 0;
    public static final int INPUT = 1;
    public static final int OUTPUT = 2;
    public static final int BOTH = 3;
    public static final int ACCESSIBLE = 4;
    public static final int SIDE_MODES = 5;

    public static final int REDSTONE_BUTTON = 1;
    public static final int SECURITY_BUTTON = 4;
    public static final int SIDE_BUTTON = 8;
    public static final int CLEAR_SIDES_BUTTON = SIDE_BUTTON + 6 * SIDE_MODES;
    public static final int TRANSFER_BUTTON = CLEAR_SIDES_BUTTON + 1;
    public static final int CLEAR_ENERGY_BUTTON = TRANSFER_BUTTON + 4;
    public static final int SORTING_OFF_BUTTON = CLEAR_ENERGY_BUTTON + 1;
    public static final int SORTING_ON_BUTTON = SORTING_OFF_BUTTON + 1;

    private static final int SORTING_BIT = 1 << 28;

    private static final int SIDE_MASK = (1 << 18) - 1;
    private static final int DEFAULT_SIDES = OUTPUT | INPUT << 3 | OUTPUT << 6 | INPUT << 9 | INPUT << 12 | INPUT << 15;
    private int sides = DEFAULT_SIDES;
    private int redstone;
    private int transfer;
    private int signal;
    private boolean sorting;

    public static int relativeSide(Direction side, Direction front) {
        if (side == Direction.DOWN || side == Direction.UP) {
            return side == Direction.DOWN ? 0 : 1;
        }
        if (side == front) {
            return 2;
        }
        if (side == front.getOpposite()) {
            return 3;
        }
        return side == front.getClockWise() ? 4 : 5;
    }

    public static boolean input(int mode) { return mode == INPUT || mode == BOTH; }
    public static boolean output(int mode) { return mode == OUTPUT || mode == BOTH; }
    public static boolean acceptsInput(int mode) { return input(mode) || mode == ACCESSIBLE; }
    public static boolean allowsOutput(int mode) { return output(mode) || mode == ACCESSIBLE; }
    public int side(int relative) { return (sides >>> (relative * 3)) & 7; }
    public int redstone() { return redstone; }
    public int transfer() { return transfer; }
    public int signal() { return signal; }
    public boolean sorting() { return sorting; }

    public boolean permitWork() {
        return redstone == 0 || (redstone == 2) == (signal > 0);
    }

    public void setSide(int relative, int mode) {
        int shift = relative * 3;
        sides = (sides & ~(7 << shift)) | (mode << shift);
    }

    public void clearSides() { sides = 0; }
    public void setRedstone(int mode) { redstone = mode; }
    public void setTransfer(int transfer) { this.transfer = transfer; }
    public void setSignal(int signal) { this.signal = signal; }
    public void setSorting(boolean sorting) { this.sorting = sorting; }

    public int pack(int access) {
        return sides | (transfer << 18) | (redstone << 20) | (access << 22) | (signal << 24) | (sorting ? SORTING_BIT : 0);
    }

    public static boolean sorting(int packed) { return (packed & SORTING_BIT) != 0; }

    public static int side(int packed, Direction side, Direction front) {
        return (packed >>> (relativeSide(side, front) * 3)) & 7;
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("sides", sides);
        tag.putByte("redstone", (byte) redstone);
        tag.putByte("transfer", (byte) transfer);
        tag.putBoolean("sorting", sorting);
        return tag;
    }

    public void load(CompoundTag tag) {
        int saved = tag.contains("sides", Tag.TAG_ANY_NUMERIC) ? tag.getInt("sides") & SIDE_MASK : DEFAULT_SIDES;
        sides = 0;
        for (int relative = 0; relative < 6; relative++) {
            int mode = (saved >>> (relative * 3)) & 7;
            setSide(relative, mode < SIDE_MODES ? mode : NONE);
        }
        redstone = Math.max(0, Math.min(2, tag.getByte("redstone")));
        transfer = tag.getByte("transfer") & 3;
        sorting = tag.getBoolean("sorting");
    }
}
