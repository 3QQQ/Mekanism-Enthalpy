package dev.mekenthalpy.factory;

import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

final class SharedCatalystStock extends ItemStackHandler {
    private final Variant variant;
    private final Predicate<ItemStack> validator;
    private final IntSupplier reservations;
    private final Runnable changed;

    SharedCatalystStock(Variant variant, Predicate<ItemStack> validator, IntSupplier reservations, Runnable changed) {
        super(1);
        this.variant = variant;
        this.validator = validator;
        this.reservations = reservations;
        this.changed = changed;
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlotIndex(slot);
        return variant.lines() * 64;
    }

    @Override
    protected int getStackLimit(int slot, ItemStack stack) {
        // Durability belongs to a single tool. A stack of tools must not share one damage value.
        return variant.sharedStackLimit(stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        validateSlotIndex(slot);
        return !ThermalEndpoints.isSlotSeal(stack) && !ThermalEndpoints.isSlotSeal(getStackInSlot(slot))
                && validator.test(stack);
    }

    int size() {
        return getStackInSlot(0).getCount();
    }

    int available() {
        return Math.max(0, size() - reservations.getAsInt());
    }

    ItemStack displayStack() {
        var stack = getStackInSlot(0);
        return stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
    }

    ItemStack recipeStack() {
        return ThermalEndpoints.recipeInput(displayStack());
    }

    ItemStack insertManually(ItemStack stack, boolean simulate) {
        if (!ThermalEndpoints.isSlotSeal(stack)) {
            return insertItem(0, stack, simulate);
        }
        if (!getStackInSlot(0).isEmpty()) {
            return stack;
        }
        if (!simulate) {
            setStackInSlot(0, stack.copyWithCount(1));
        }
        return stack.copyWithCount(stack.getCount() - 1);
    }

    ItemStack extractManually(int amount, boolean simulate) {
        return super.extractItem(0, Math.min(amount, available()), simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        validateSlotIndex(slot);
        return ThermalEndpoints.isSlotSeal(getStackInSlot(slot)) ? ItemStack.EMPTY : extractManually(amount, simulate);
    }

    boolean matches(ItemStack catalyst) {
        return !catalyst.isEmpty() && ItemStack.isSameItemSameTags(catalyst, getStackInSlot(0));
    }

    void settle(int amount, boolean applyDurability, RandomSource random) {
        ItemStack current = getStackInSlot(0).copy();
        if (applyDurability && current.isDamageableItem()) {
            if (current.hurt(amount, random, null)) {
                current.shrink(1);
            }
        } else {
            current.shrink(amount);
        }
        setStackInSlot(0, current.isEmpty() ? ItemStack.EMPTY : current);
    }

    @Override
    protected void onContentsChanged(int slot) {
        changed.run();
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = new CompoundTag();
        ItemStack stock = getStackInSlot(0);
        if (!stock.isEmpty()) {
            tag.put("item", stock.copyWithCount(1).save(new CompoundTag()));
            tag.putInt("count", stock.getCount());
        }
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        ItemStack stock = ItemStack.of(tag.getCompound("item"));
        int count = Math.min(getStackLimit(0, stock), tag.getInt("count"));
        stacks.set(0, stock.isEmpty() || count <= 0 ? ItemStack.EMPTY : stock.copyWithCount(count));
    }
}
