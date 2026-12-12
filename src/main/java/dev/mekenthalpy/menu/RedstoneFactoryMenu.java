package dev.mekenthalpy.menu;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.factory.FactoryFluidStorage;
import dev.mekenthalpy.factory.FactoryFluidStorage.TankContents;
import dev.mekenthalpy.integration.thermal.FactoryFluidSync;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.FactoryAugmentSlots;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class RedstoneFactoryMenu extends AbstractContainerMenu implements ThermalUpgradeMenu {
    public static final DeferredRegister<MenuType<?>> REGISTRY = DeferredRegister.create(ForgeRegistries.MENU_TYPES, Enthalpy.MOD_ID);
    public static final RegistryObject<MenuType<RedstoneFactoryMenu>> TYPE = REGISTRY.register(RedstoneFactoryBlock.ID,
            () -> IForgeMenuType.create(RedstoneFactoryMenu::clientMenu));

    private static final int FIRST_FEED_Y = 16;
    private static final int SLOT_SIZE = 18;
    private static final int LEFT_RAIL_CENTER = 18;
    private static final int MIN_ENERGY_BAR_HEIGHT = 16;
    private static final int RAIL_GAP = 2;

    private final RedstoneFactoryTile tile;
    private final ContainerData data;
    private final Variant variant;
    private final State upgrades;
    private final List<Slot> stockAugments;
    private final Direction facing;
    private final GameProfile owner;
    private final SimpleContainer catalystView = new SimpleContainer(1);
    private final Slot catalystSlot;
    private final Slot chargeSlot;
    private final List<Slot> fluidContainers;
    private final Player viewer;
    private List<TankContents> tankContents = List.of();
    private final int playerStart;
    private final int playerEnd;

    private static RedstoneFactoryMenu clientMenu(int id, Inventory inventory, FriendlyByteBuf buffer) {
        Variant variant = buffer.readEnum(Variant.class);
        Direction facing = buffer.readEnum(Direction.class);
        GameProfile owner = buffer.readBoolean() ? new GameProfile(buffer.readUUID(), buffer.readUtf(32)) : null;
        int augments = Math.min(9, buffer.readUnsignedByte());
        return new RedstoneFactoryMenu(id, inventory, variant, null, new ItemStackHandler(variant.inventorySize()),
                new SimpleContainerData(dataFields(variant.lines())), facing, owner, augments);
    }

    public RedstoneFactoryMenu(int id, Inventory inventory, Variant variant, RedstoneFactoryTile tile, ItemStackHandler items, ContainerData data) {
        this(id, inventory, variant, tile, items, data, tile.facing(), tile.owner(), tile.stockAugmentSlots());
    }

    private RedstoneFactoryMenu(int id, Inventory inventory, Variant variant, RedstoneFactoryTile tile, ItemStackHandler items,
                                ContainerData data, Direction facing, GameProfile owner, int stockSlots) {
        super(TYPE.get(), id);
        this.tile = tile;
        this.data = data;
        this.variant = variant;
        this.facing = facing;
        this.owner = owner;
        viewer = inventory.player;
        for (int row = 0; row < variant.feedRows(); row++) {
            for (int lane = 0; lane < lines(); lane++) {
                addSlot(new FactoryFeedSlot(items, row * lines() + lane, laneX(lane), feedY() + row * SLOT_SIZE));
            }
        }
        catalystSlot = variant.hasCatalyst() ? addSlot(new Slot(catalystView, 0, railX(), catalystY()) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        }) : null;

        for (int lane = 0; lane < lines(); lane++) {
            for (int index = 0; index < visibleOutputRows(); index++) {
                addSlot(new SlotItemHandler(items, variant.outputStart(lane) + index, laneX(lane), outputY() + index * SLOT_SIZE) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
            }
        }
        var buckets = new ArrayList<Slot>(variant.tankCount());
        if (variant.hasFluidTanks()) {
            var containers = tile == null ? new ItemStackHandler(variant.tankCount()) : tile.fluidStorage().containers();
            for (int tank = 0; tank < variant.tankCount(); tank++) {
                buckets.add(addSlot(new SlotItemHandler(containers, tank, tankX(tank), bucketY()) {
                    @Override public int getMaxStackSize() { return 1; }
                    @Override public boolean mayPlace(ItemStack stack) {
                        return !stack.isEmpty() && FactoryFluidStorage.acceptsContainer(variant, stack);
                    }
                }));
            }
        }
        fluidContainers = List.copyOf(buckets);
        playerStart = slots.size();
        int playerX = inventoryX();
        int playerY = inventoryLabelY() + 12;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, playerX + col * SLOT_SIZE, playerY + row * SLOT_SIZE));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, playerX + col * SLOT_SIZE, playerY + 58));
        }
        playerEnd = slots.size();
        upgrades = new State(MachineParts.get(tile), inventory.player, MachineParts.FACTORY_UPGRADES);
        addSlot(upgrades.input());
        addSlot(upgrades.output());
        var nativeSlots = new ArrayList<Slot>(stockSlots);
        if (stockSlots > 0) {
            var augments = tile == null ? new SimpleContainer(stockSlots) : tile.stockAugments();
            for (int i = 0; i < stockSlots; i++) {
                nativeSlots.add(addSlot(FactoryAugmentSlots.create(augments, i, variant, tile)));
            }
        }
        stockAugments = List.copyOf(nativeSlots);
        var charger = tile == null ? new ItemStackHandler(1) : tile.chargeInventory();
        chargeSlot = addSlot(new SlotItemHandler(charger, 0, railX(), chargeY()) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
            @Override public boolean mayPlace(ItemStack stack) { return RedstoneFactoryTile.acceptsChargeItem(stack); }
        });
        addDataSlots(data);
        upgrades.trackers().forEach(this::addDataSlot);
        refreshMachineSlots();
    }

    @Override public State thermalUpgrades() { return upgrades; }

    public static int dataFields(int lines) { return 16 + lines; }
    public List<Slot> stockAugments() { return stockAugments; }
    public Direction facing() { return facing; }
    public GameProfile owner() { return owner; }
    public int controls() { return readInteger(8 + lines()); }
    public boolean sorting() { return FactoryControls.sorting(controls()); }
    public int currentUse() { return readInteger(10 + lines()); }
    public int maximumUse() { return readInteger(12 + lines()); }
    public double efficiency() { return readInteger(14 + lines()) / 1000.0; }
    public int lines() { return variant.lines(); }
    public Variant variant() { return variant; }
    public int feedY() { return variant.hasFluidTanks() ? 24 : FIRST_FEED_Y; }
    public int railX() { return LEFT_RAIL_CENTER - 8; }
    public int panelWidth() {
        int extra = variant.hasFluidTanks() ? 67 + 21 * variant.tankCount() : 78;
        int width = Math.max(176, extra + (lines() - 1) * panelLanePitch());
        return width + width % 2;
    }
    public int panelHeight() { return inventoryLabelY() + 94; }
    public int inventoryX() { return (panelWidth() - 176) / 2 + 8; }
    public int inventoryLabelY() { return Math.max(73, machineBottom() + 4) - 1; }
    public int machineBottom() { return outputY() + Math.max(visibleOutputRows(), 1) * SLOT_SIZE - 1; }
    private int catalystGap() { return variant.process() == Process.INDUCTION ? 33 : 19; }
    public int catalystY() {
        int natural = machineBottom() - 17;
        return xp() > 0 ? Math.max(natural, xpY() + catalystGap()) : natural;
    }
    private int normalXpY() {
        return variant.hasCatalyst() ? machineBottom() - 17 - catalystGap() : machineBottom() - 15;
    }
    public int xpY() {
        return xp() > 0 ? Math.max(normalXpY(), chargeY() + SLOT_SIZE - 1) : normalXpY();
    }
    public int chargeY() {
        return xp() > 0 ? flameY() + flameHeight() + RAIL_GAP + 1 : normalXpY() + 1;
    }
    public int energyY() { return compactFluidRail() ? FIRST_FEED_Y : feedY() - 1; }
    public int flameY() {
        int normal = normalEnergyHeight();
        return normalFlameY(normal) - (normal - energyHeight());
    }
    private int normalFlameY(int normalEnergyHeight) {
        return switch (variant.process()) {
            case INDUCTION -> feedY() + 48;
            case PULVERIZING -> feedY() + 34;
            default -> energyY() + normalEnergyHeight + 3;
        };
    }
    public int flameHeight() {
        return variant.process() == Process.INDUCTION ? 16 : compactFluidRail() ? 10 : 12;
    }
    public int energyHeight() {
        int normal = normalEnergyHeight();
        if (xp() <= 0) {
            return normal;
        }
        int needed = normalFlameY(normal) + flameHeight() + RAIL_GAP + SLOT_SIZE - normalXpY();
        // Keep the meter legible in the shortest panels. The XP control and tool slot can use the spare rail space below.
        return Math.max(Math.min(normal, MIN_ENERGY_BAR_HEIGHT), normal - Math.max(4, needed));
    }
    private int normalEnergyHeight() {
        if (variant.hasFluidTanks()) {
            return Math.min(30, normalXpY() - energyY() - flameHeight() - 5);
        }
        return switch (variant.process()) {
            case INDUCTION -> 42;
            case PULVERIZING -> 32;
            default -> machineBottom() + 1 - feedY() - 32;
        };
    }
    public int catalystCount() { return data.get(6 + lines()); }
    public int catalystAvailable() { return data.get(7 + lines()); }
    public Slot catalystSlot() { return catalystSlot; }
    public Slot chargeSlot() { return chargeSlot; }

    private int panelLanePitch() {
        return switch (lines()) {
            case 3 -> 36;
            case 5 -> 26;
            case 7 -> 21;
            default -> 20;
        };
    }
    public int laneX(int lane) {
        int pitch = variant.hasFluidTanks() ? SLOT_SIZE + 1 : panelLanePitch();
        int rowWidth = (lines() - 1) * pitch + SLOT_SIZE;
        int right = variant.hasFluidTanks() ? 45 + 21 * variant.tankCount() : 54;
        return 35 + (panelWidth() - right - rowWidth) / 2 + lane * pitch;
    }
    public int progressY() {
        return variant.hasFluidTanks() ? bucketY() - 20 : feedY() + variant.feedRows() * SLOT_SIZE;
    }
    public int outputY() {
        if (variant.hasFluidTanks()) {
            return bucketY();
        }
        return progressY() + (variant.process() == Process.SMELTING ? 26 : 14);
    }

    public int tankX(int tank) { return panelWidth() - 5 - (variant.tankCount() - tank) * 21; }
    public int tankY() { return feedY(); }
    public boolean tallTanks() { return variant.feedRows() > 1; }
    private int bucketY() { return tankY() + (tallTanks() ? 62 : 42) + 4; }

    private boolean compactFluidRail() {
        return variant.hasFluidTanks() && variant.hasCatalyst() && !tallTanks() && visibleOutputRows() == 1;
    }
    public int fluidRole(Slot slot) { return fluidContainers.indexOf(slot); }
    public List<TankContents> tankContents() { return tankContents; }

    public FluidStack transferInputFluid() {
        if (tile != null) {
            return tile.availableInputFluid();
        }
        return variant.hasFluidInput() && !tankContents.isEmpty() ? tankContents.get(0).fluid() : FluidStack.EMPTY;
    }

    public ItemStack transferSharedItem() {
        if (tile != null) {
            return tile.catalystDisplay();
        }
        return catalystSlot == null ? ItemStack.EMPTY : catalystSlot.getItem();
    }

    public int sharedTransferRoom(ItemStack stack) {
        int room = Math.max(0, variant.sharedStackLimit(stack) - catalystCount());
        if (tile == null || room == 0) {
            return room;
        }
        return room - tile.insertCatalyst(stack.copyWithCount(room), true).getCount();
    }

    public boolean insertSharedRecipeItem(ItemStack stack) {
        return tile != null && !ThermalEndpoints.isSlotSeal(stack) && tile.insertCatalyst(stack, true).isEmpty()
                && tile.insertCatalyst(stack, false).isEmpty();
    }

    public boolean canLoadRecipeLine(int lane) {
        if (tile != null ? !tile.isLaneIdle(lane) : progress(lane) != 0) {
            return false;
        }
        for (int row = 0; row < variant.feedRows(); row++) {
            if (getSlot(row * lines() + lane).hasItem()) {
                return false;
            }
        }
        return true;
    }

    public void setTankContents(List<TankContents> contents) {
        if (variant.hasFluidTanks() && contents.size() == variant.tankCount()) {
            tankContents = contents;
        }
    }

    private int visibleOutputRows() {
        return switch (variant.process()) {
            case MELTING, BREWING -> 0;
            case SMELTING, REFINING, BOTTLING, CRYSTALLIZING, CHILLING, PRESSING -> 1;
            case SAWING, PYROLYZING, WET_SIEVING -> 2;
            case PULVERIZING, INDUCTION, CENTRIFUGING, INSOLATING -> 3;
        };
    }

    @Override
    public void broadcastFullState() {
        refreshMachineSlots();
        super.broadcastFullState();
        syncTanks(true);
    }

    @Override
    public void broadcastChanges() {
        refreshMachineSlots();
        super.broadcastChanges();
        syncTanks(false);
    }

    private void syncTanks(boolean force) {
        if (tile == null || tile.fluidStorage() == null || !(viewer instanceof ServerPlayer player)
                || player.containerMenu != this) {
            return;
        }
        var contents = tile.fluidStorage().contents();
        boolean changed = force || contents.size() != tankContents.size();
        for (int tank = 0; !changed && tank < contents.size(); tank++) {
            changed = !contents.get(tank).matches(tankContents.get(tank));
        }
        if (changed) {
            tankContents = contents;
            FactoryFluidSync.send(player, containerId, contents);
        }
    }

    @Override
    public void setData(int index, int value) {
        super.setData(index, value);
        if (index == 2 + lines() || index == 3 + lines()) {
            refreshRailSlots();
        }
    }

    private void refreshRailSlots() {
        chargeSlot.y = chargeY();
        if (catalystSlot != null) {
            catalystSlot.y = catalystY();
        }
    }

    private void refreshMachineSlots() {
        refreshRailSlots();
        if (tile != null) {
            tile.refillOutputRows(visibleOutputRows());
            if (catalystSlot != null) {
                tile.refillCatalysts();
                catalystView.setItem(0, tile.catalystDisplay());
            }
        }
    }

    public int energy() { return readInteger(0); }
    public int xp() { return readInteger(2 + lines()); }
    public int energyCapacity() { return Math.max(variant.capacity(), readInteger(4 + lines())); }
    public int progress(int lane) { return data.get(2 + lane); }

    private int readInteger(int index) {
        return (data.get(index) & 0xFFFF) | (data.get(index + 1) & 0xFFFF) << 16;
    }

    @Override
    public boolean stillValid(Player player) {
        if (tile == null) {
            return true;
        }
        var pos = tile.getBlockPos();
        return !tile.isRemoved() && tile.getLevel() == player.level() && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == tile && tile.canAccess(player)
                && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!stillValid(player)) {
            return false;
        }
        if (button == 0) {
            return tile != null && tile.claimXp(player);
        }
        if (button >= FactoryControls.REDSTONE_BUTTON && button <= FactoryControls.SORTING_ON_BUTTON) {
            return tile != null && tile.changeControls(player, button);
        }
        return upgrades.handleButton(player, button);
    }

    @Override
    public void clicked(int index, int button, ClickType click, Player player) {
        if (!stillValid(player)) {
            return;
        }
        if (catalystSlot != null && index == catalystSlot.index) {
            if (tile != null) {
                clickCatalyst(player, button, click);
                refreshMachineSlots();
            }
            return;
        }
        super.clicked(index, button, click, player);
    }

    private void clickCatalyst(Player player, int button, ClickType click) {
        switch (click) {
            case PICKUP -> {
                ItemStack carried = getCarried();
                if (carried.isEmpty()) {
                    ItemStack visible = tile.extractCatalyst(Integer.MAX_VALUE, true);
                    int amount = button == 1 ? (visible.getCount() + 1) / 2 : visible.getCount();
                    setCarried(tile.extractCatalyst(amount, false));
                } else if (button == 0) {
                    setCarried(tile.insertCatalyst(carried, false));
                } else if (button == 1 && tile.insertCatalyst(carried.copyWithCount(1), false).isEmpty()) {
                    carried.shrink(1);
                }
            }
            case QUICK_MOVE -> quickMoveStack(player, catalystSlot.index);
            case THROW -> {
                if (getCarried().isEmpty()) {
                    player.drop(tile.extractCatalyst(button == 0 ? 1 : Integer.MAX_VALUE, false), true);
                }
            }
            case SWAP -> {
                ItemStack held = player.getInventory().getItem(button);
                ItemStack result = held.isEmpty() ? tile.extractCatalyst(Integer.MAX_VALUE, false) : tile.insertCatalyst(held, false);
                player.getInventory().setItem(button, result);
            }
            default -> { }
        }
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot != catalystSlot && super.canDragTo(slot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot != catalystSlot && !upgrades.isUpgradeSlot(slot) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (slot == catalystSlot) {
            if (tile == null) {
                return ItemStack.EMPTY;
            }
            ItemStack transfer = tile.extractCatalyst(Integer.MAX_VALUE, true);
            ItemStack original = transfer.copy();
            if (transfer.isEmpty() || !moveItemStackTo(transfer, playerStart, playerEnd, true)) {
                return ItemStack.EMPTY;
            }
            tile.extractCatalyst(original.getCount() - transfer.getCount(), false);
            return original;
        }
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < playerStart || index >= playerEnd) {
            moved = moveItemStackTo(stack, playerStart, playerEnd, true);
        } else if (ThermalEndpoints.isSlotSeal(stack)) {
            return ItemStack.EMPTY;
        } else if (upgrades.input().mayPlace(stack)) {
            int target = upgrades.input().index;
            moved = moveItemStackTo(stack, target, target + 1, false);
        } else if (!stockAugments.isEmpty() && ThermalEndpoints.available()
                && stockAugments.stream().anyMatch(target -> target.mayPlace(stack))) {
            int first = stockAugments.get(0).index;
            moved = moveItemStackTo(stack, first, first + stockAugments.size(), false);
        } else if (!fluidContainers.isEmpty() && FactoryFluidStorage.acceptsContainer(variant, stack) && moveFluidContainer(stack)) {
            moved = true;
        } else if (variant.hasCatalyst() && ThermalEndpoints.available()
                && RedstoneFactoryThermal.validCatalyst(variant, stack)) {
            ItemStack remainder = tile == null ? stack : tile.insertCatalyst(stack, false);
            moved = remainder.getCount() < stack.getCount();
            if (moved) {
                stack.setCount(remainder.getCount());
            }
        } else {
            moved = moveItemStackTo(stack, 0, variant.feedSlots(), false)
                    || chargeSlot.mayPlace(stack) && moveItemStackTo(stack, chargeSlot.index, chargeSlot.index + 1, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }
    private boolean moveFluidContainer(ItemStack stack) {
        var contained = FactoryFluidStorage.containedFluid(variant, stack);
        if (variant.hasFluidInput() && !contained.isEmpty() && ThermalEndpoints.available()
                && RedstoneFactoryThermal.validFluidInput(variant, contained)) {
            int input = fluidContainers.get(0).index;
            return moveItemStackTo(stack, input, input + 1, false);
        }
        if (contained.isEmpty()) {
            for (int tank = variant.outputTankStart(); tank < tankContents.size(); tank++) {
                if (!tankContents.get(tank).fluid().isEmpty()) {
                    int output = fluidContainers.get(tank).index;
                    if (moveItemStackTo(stack, output, output + 1, false)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
