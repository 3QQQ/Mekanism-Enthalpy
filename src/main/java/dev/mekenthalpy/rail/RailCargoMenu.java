package dev.mekenthalpy.rail;

import dev.mekenthalpy.menu.IngressFilterMenu;

import dev.mekenthalpy.rail.RailTransport.Cart;
import java.util.List;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RailCargoMenu extends MekanismContainer {
    public static final int REMOVE_AUGMENT = 0;
    public static final int EDIT_FILTER = 1;
    public static final int REMOVE_INTEGRAL = 2;

    private final @Nullable RailMinecart cart;
    private final Cart kind;
    private final List<BasicInventorySlot> cargo;
    private final IExtendedFluidTank fluid;
    private int clientCapacity;
    private int clientEnergy;
    private ItemStack clientPart = ItemStack.EMPTY;
    private ItemStack clientIntegral = ItemStack.EMPTY;

    static RailCargoMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        return new RailCargoMenu(id, inventory, null, data.readBoolean() ? Cart.ENERGY : Cart.FLUID);
    }

    RailCargoMenu(int id, Inventory inventory, RailMinecart cart) {
        this(id, inventory, cart, cart.kind());
    }

    private RailCargoMenu(int id, Inventory inventory, @Nullable RailMinecart cart, Cart kind) {
        super(RailTransport.CARGO_MENU, id, inventory);
        this.cart = cart;
        this.kind = kind;
        this.cargo = cart == null ? List.of(RailMinecart.cargoSlot(kind, true, 54), RailMinecart.cargoSlot(kind, false, 106)) : cart.cargoSlots();
        clientCapacity = energyCart() ? RailTransport.ENERGY_CAPACITY : RailTransport.FLUID_CAPACITY;
        fluid = VariableCapacityFluidTank.input(this::capacity, stack -> true, null);
        addSlotsAndOpen();
        track(SyncableInt.create(this::capacity, value -> clientCapacity = value));
        if (energyCart()) {
            track(SyncableInt.create(this::storedEnergy, value -> clientEnergy = value));
        } else {
            track(SyncableFluidStack.create(() -> cart == null ? fluid.getFluid() : cart.tank().getFluid(), fluid::setStackUnchecked));
        }
        track(SyncableItemStack.create(this::augment, value -> clientPart = value));
        track(SyncableItemStack.create(this::integral, value -> clientIntegral = value));
    }

    @Override
    protected void addSlots() {
        for (var slot : cargo) {
            addSlot(slot.createContainerSlot());
        }
    }

    public boolean energyCart() {
        return kind == Cart.ENERGY;
    }

    public int storedEnergy() {
        return cart == null ? clientEnergy : cart.energy().getEnergyStored();
    }

    public int capacity() {
        return cart == null ? clientCapacity : cart.capacity();
    }

    public IExtendedFluidTank displayFluid() {
        return fluid;
    }

    public ItemStack augment() {
        return cart == null ? clientPart : cart.installedPart();
    }

    public ItemStack integral() {
        return cart == null ? clientIntegral : cart.integralPart();
    }

    @Override
    public boolean stillValid(Player player) {
        return player == inv.player && !player.isSpectator() && (cart == null ? player.level().isClientSide() : cart.cargoAccessibleTo(player));
    }

    @Override
    public boolean canPlayerAccess(Player player) {
        return stillValid(player);
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (stillValid(player)) {
            super.clicked(slot, button, type, player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return stillValid(player) ? super.quickMoveStack(player, index) : ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (cart == null || !(player instanceof ServerPlayer owner)
                || owner.containerMenu != this || !stillValid(owner)) {
            return false;
        }
        if (button == EDIT_FILTER) {
            return getCarried().isEmpty() && IngressFilterMenu.openRail(owner, cart);
        }
        if (button == REMOVE_INTEGRAL && getCarried().isEmpty()) {
            var part = cart.removeIntegral();
            if (part.isEmpty()) {
                owner.displayClientMessage(Component.translatable("message.mekenthalpy.rail.integral_remove"), true);
            } else {
                owner.getInventory().placeItemBackInInventory(part);
            }
            return true;
        }
        if (button != REMOVE_AUGMENT) {
            return false;
        }
        var part = cart.removeAugment();
        if (part.isEmpty()) {
            owner.displayClientMessage(Component.translatable("message.mekenthalpy.rail.augment_remove"), true);
        } else {
            owner.getInventory().placeItemBackInInventory(part);
        }
        return true;
    }
}
