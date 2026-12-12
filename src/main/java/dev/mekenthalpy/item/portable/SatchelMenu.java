package dev.mekenthalpy.item.portable;

import mekanism.api.security.IItemSecurityUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class SatchelMenu extends AbstractContainerMenu {
    public static final int TOGGLE_AUTO = 0;
    public static final int TOGGLE_ALLOW = 1;
    public static final int TOGGLE_EXACT = 2;
    public static final int REMOVE_INTEGRAL = 3;
    public static final int PREVIOUS_PAGE = 4;
    public static final int NEXT_PAGE = 5;
    private static final int PAGE_SLOTS = 54;

    private final Inventory inventory;
    private final int sourceIndex;
    private final ItemStack bag;
    private final boolean filtering;
    private final SimpleContainer storage;
    private final int capacity;
    private final int slotCount;
    private final DataSlot settings = DataSlot.standalone();
    private final DataSlot page = DataSlot.standalone();

    static SatchelMenu fromNetwork(int id, Inventory playerItems, RegistryFriendlyByteBuf data) {
        return new SatchelMenu(id, playerItems, data.readVarInt(), data.readVarInt(), data.readVarInt(), data.readBoolean());
    }

    SatchelMenu(int id, Inventory inventory, int sourceIndex, int capacity, int storedSlots, boolean filtering) {
        super(PortableEquipment.SATCHEL_MENU.get(), id);
        this.inventory = inventory;
        this.sourceIndex = sourceIndex;
        this.bag = inventory.getItem(sourceIndex);
        this.filtering = filtering;
        this.capacity = capacity;
        this.slotCount = filtering ? SatchelItem.BASE_SLOTS : storedSlots;
        this.storage = inventory.player.level().isClientSide() ? new SimpleContainer(slotCount)
                : SatchelItem.inventory(bag, slotCount, filtering);
        for (int i = 0; i < slotCount; i++) {
            int slot = i;
            int localIndex = i % PAGE_SLOTS;
            addSlot(new Slot(storage, slot, 8 + 18 * (localIndex % 9), (filtering ? 36 : 18) + 18 * (localIndex / 9)) {
                @Override
                public boolean isActive() {
                    return slot / PAGE_SLOTS == page();
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !filtering && isActive() && slot < capacity && SatchelItem.accepts(stack);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return !filtering && isActive();
                }
            });
        }
        int playerY = 31 + 18 * rows();
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(inventory, 9 + i, 8 + 18 * (i % 9), playerY + 18 * (i / 9)));
        }
        for (int i = 0; i < 9; i++) {
            int inventorySlot = i;
            addSlot(new Slot(inventory, inventorySlot, 8 + 18 * i, playerY + 58) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return inventorySlot != sourceIndex;
                }

                @Override
                public boolean mayPickup(Player player) {
                    return inventorySlot != sourceIndex;
                }
            });
        }
        addDataSlot(settings);
        addDataSlot(page);
        updateSettings();
    }

    public int rows() {
        return filtering ? 2 : Math.ceilDiv(Math.min(slotCount, PAGE_SLOTS), 9);
    }

    public int page() {
        return page.get();
    }

    public int pages() {
        return Math.ceilDiv(slotCount, PAGE_SLOTS);
    }

    public int visibleSlots() {
        return Math.min(PAGE_SLOTS, slotCount - page() * PAGE_SLOTS);
    }

    public boolean filtering() {
        return filtering;
    }

    public boolean enabled(int control) {
        return (settings.get() & (1 << control)) != 0;
    }

    private void updateSettings() {
        if (!inventory.player.level().isClientSide()) {
            settings.set(SatchelItem.mode(bag) | (PortableEquipment.SATCHEL.get().isHardened(bag) ? SatchelItem.HARDENED : 0));
        }
    }

    SimpleContainer openStorage(ItemStack stack) {
        return !filtering && stack == bag && stillValid(inventory.player) ? storage : null;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == inventory.player && !player.isSpectator() && (player.level().isClientSide()
                || (inventory.getItem(sourceIndex) == bag && bag.is(PortableEquipment.SATCHEL.get())
                    && (filtering || capacity == SatchelItem.size(bag))
                    && IItemSecurityUtils.INSTANCE.canAccess(player, bag)));
    }

    @Override
    public void broadcastChanges() {
        updateSettings();
        super.broadcastChanges();
    }

    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player) || (type == ClickType.SWAP && button == sourceIndex)
                || index >= 0 && index < slotCount && !getSlot(index).isActive()) {
            return;
        }
        if (filtering && index >= 0 && index < slotCount) {
            if (type == ClickType.PICKUP) {
                if (button == 1) {
                    storage.setItem(index, ItemStack.EMPTY);
                } else if (button == 0 && !getCarried().isEmpty() && SatchelItem.accepts(getCarried())) {
                    storage.setItem(index, getCarried().copyWithCount(1));
                }
            }
            return;
        }
        super.clicked(index, button, type, player);
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        if (!stillValid(player)) {
            return false;
        }
        if (!filtering) {
            int target = action == PREVIOUS_PAGE ? page() - 1 : action == NEXT_PAGE ? page() + 1 : -1;
            if (target < 0 || target >= pages()) {
                return false;
            }
            if (!player.level().isClientSide()) {
                resetQuickCraft();
                page.set(target);
            }
            return true;
        }
        if (action < TOGGLE_AUTO || action > REMOVE_INTEGRAL) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (action == REMOVE_INTEGRAL) {
            var satchel = PortableEquipment.SATCHEL.get();
            var integral = satchel.integralPart(bag);
            if (integral.isEmpty() || !satchel.canRemoveHardening(bag)) {
                return false;
            }
            satchel.setHardened(bag, false);
            player.getInventory().placeItemBackInInventory(integral);
        } else {
            bag.set(PortableEquipment.SATCHEL_MODE, SatchelItem.mode(bag) ^ (1 << action));
        }
        updateSettings();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (filtering || !stillValid(player) || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        var slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        var stack = slot.getItem();
        var original = stack.copy();
        int start = page() * PAGE_SLOTS;
        boolean moved = index < slotCount ? moveItemStackTo(stack, slotCount, slots.size(), true)
                : SatchelItem.accepts(stack) && moveItemStackTo(stack, start, Math.min(start + visibleSlots(), capacity), false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }
}
