package dev.mekenthalpy.rail;

import dev.mekenthalpy.config.UpgradeServerConfig;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.EquipmentIntegral;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.item.filter.IngressFilter;
import dev.mekenthalpy.rail.RailTransport.Cart;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import java.util.Locale;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.container.slot.SlotOverlay;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

public final class RailMinecart extends Minecart {
    private static final String AIR_SAVE_KEY = "rail_air_supply";
    private static final int AIR_REFILL_RATE = 40;
    private static final int LOW_AIR = 600;
    private final Cart kind;
    private final RailInventory.Battery energy = new RailInventory.Battery(() -> {});
    private final RailInventory.CargoTank tank = new RailInventory.CargoTank(this::admitsFluid);
    private final BasicInventorySlot deposit;
    private final BasicInventorySlot withdraw;
    private @Nullable EquipmentIntegral integral;
    private @Nullable EquipmentAugment augment;
    private ItemEnchantments enchantments = ItemEnchantments.EMPTY;
    private UpgradeServerConfig.Limits appliedLimits;
    private int airReserve = RailTransport.AIR_CAPACITY;
    private int respirationFactor = 1;

    RailMinecart(EntityType<?> type, Level level, Cart kind) {
        super(type, level);
        this.kind = kind;
        deposit = cargoSlot(kind, true, 54);
        withdraw = cargoSlot(kind, false, 106);
    }

    Cart kind() {
        return kind;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    public FluidTank tank() {
        return tank;
    }

    private boolean admitsFluid(FluidStack stack) {
        var preset = EquipmentAugment.filter(integral != null, augment, IngressFilter.Kind.FLUID);
        return preset == null || preset.admits(stack);
    }

    void readItem(ItemStack stack) {
        setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        integral = kind == Cart.UNDERWATER ? null : RailCartItem.fittedIntegral(stack);
        augment = kind == Cart.UNDERWATER ? null : stack.get(RailTransport.AUGMENT);
        configureCapacity();
        if (kind == Cart.ENERGY) {
            energy.loadCargo(stack.getOrDefault(RailTransport.ENERGY, 0));
        } else if (kind == Cart.FLUID) {
            tank.loadCargo(stack.getOrDefault(RailTransport.FLUID, SimpleFluidContent.EMPTY).copy());
        } else {
            loadAir(stack.getOrDefault(RailTransport.AIR, RailTransport.AIR_CAPACITY));
        }
        readCargo(stack.getOrDefault(RailTransport.CARGO, ItemContainerContents.EMPTY));
    }

    private void loadAir(int stored) {
        airReserve = Math.clamp(stored, 0, RailTransport.AIR_CAPACITY);
        respirationFactor = 1 + registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(Enchantments.RESPIRATION)
                .map(enchantments::getLevel).orElse(0);
    }

    static MutableComponent airStatus(int reserve) {
        return Component.translatable("message.mekenthalpy.rail.air_supply", reserve, RailTransport.AIR_CAPACITY);
    }

    private void configureCapacity() {
        appliedLimits = UpgradeServerConfig.limits();
        if (kind == Cart.ENERGY) {
            energy.resize(cargoCapacity(RailTransport.ENERGY_CAPACITY, augment), transferRate());
        } else if (kind == Cart.FLUID) {
            tank.setCapacity(cargoCapacity(RailTransport.FLUID_CAPACITY, augment));
        }
    }

    private int cargoCapacity(int base, @Nullable EquipmentAugment part) {
        return Holding.capacity(enchantments, base, EquipmentAugment.capacity(base, profile().capacityMultiplier(), part));
    }

    private int transferRate() {
        return RailCartItem.transferRate(profile(), augment);
    }

    private EquipmentIntegral.Profile profile() {
        return integral == null ? EquipmentIntegral.Profile.BASE : integral.profile();
    }

    int capacity() {
        return kind == Cart.ENERGY ? energy.getMaxEnergyStored() : tank.getCapacity();
    }

    public ItemStack installedPart() {
        return augment == null ? ItemStack.EMPTY : augment.part().copy();
    }

    ItemStack integralPart() {
        return integral == null ? ItemStack.EMPTY : integral.part().copy();
    }

    public boolean cargoAccessibleTo(Player player) {
        return !player.isSpectator() && isAlive() && player.level() == level() && player.distanceToSqr(this) <= 64;
    }

    public boolean editInstalledFilter(Player player, ItemStack expected, IngressFilter preset) {
        if (!(level() instanceof ServerLevel) || !cargoAccessibleTo(player) || augment == null) {
            return false;
        }
        var updated = augment.editFilter(expected, preset);
        if (updated == null) {
            return false;
        }
        augment = updated;
        return true;
    }

    ItemStack removeAugment() {
        if (augment == null || (kind == Cart.ENERGY ? energy.getEnergyStored() > cargoCapacity(RailTransport.ENERGY_CAPACITY, null)
                : tank.getFluidAmount() > cargoCapacity(RailTransport.FLUID_CAPACITY, null))) {
            return ItemStack.EMPTY;
        }
        var removed = installedPart();
        augment = null;
        configureCapacity();
        return removed;
    }

    ItemStack removeIntegral() {
        if (integral == null || augment != null) {
            return ItemStack.EMPTY;
        }
        int base = kind == Cart.ENERGY ? RailTransport.ENERGY_CAPACITY : RailTransport.FLUID_CAPACITY;
        int stored = kind == Cart.ENERGY ? energy.getEnergyStored() : tank.getFluidAmount();
        if (stored > Holding.capacity(enchantments, base, base)) {
            return ItemStack.EMPTY;
        }
        var removed = integralPart();
        integral = null;
        configureCapacity();
        return removed;
    }

    List<BasicInventorySlot> cargoSlots() {
        return List.of(deposit, withdraw);
    }

    static BasicInventorySlot cargoSlot(Cart type, boolean input, int x) {
        var slot = BasicInventorySlot.at(stack -> acceptsCargo(type, stack, input), null, x, 33, 1);
        slot.setSlotType(ContainerSlotType.INPUT);
        slot.setSlotOverlay(input ? SlotOverlay.MINUS : SlotOverlay.PLUS);
        return slot;
    }

    private static boolean acceptsCargo(Cart type, ItemStack stack, boolean input) {
        if (stack.isEmpty() || stack.getItem() instanceof RailCartItem) {
            return false;
        }
        if (type == Cart.ENERGY) {
            var handler = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            return handler != null && (input ? handler.canExtract() : handler.canReceive());
        }
        return type == Cart.FLUID && FluidUtil.getFluidHandler(stack).isPresent();
    }

    private void transferCargo() {
        if (kind == Cart.ENERGY) {
            var input = deposit.getStack().getCapability(Capabilities.EnergyStorage.ITEM);
            var output = withdraw.getStack().getCapability(Capabilities.EnergyStorage.ITEM);
            if (input != null && acceptsCargo(kind, deposit.getStack(), true)) {
                RailInventory.moveEnergy(input, energy, transferRate());
            }
            if (output != null && acceptsCargo(kind, withdraw.getStack(), false)) {
                RailInventory.moveEnergy(energy, output, transferRate());
            }
        } else if (kind == Cart.FLUID) {
            var input = deposit.getStack();
            var output = withdraw.getStack();
            int rate = profile().transfer(RailTransport.FLUID_RATE);
            if (acceptsCargo(kind, input, true)) {
                var emptied = FluidUtil.tryEmptyContainer(input, tank, rate, null, true);
                if (emptied.isSuccess()) {
                    deposit.setStackUnchecked(emptied.getResult());
                }
            }
            if (acceptsCargo(kind, output, false)) {
                var filled = FluidUtil.tryFillContainer(output, tank, rate, null, true);
                if (filled.isSuccess()) {
                    withdraw.setStackUnchecked(filled.getResult());
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) {
            return;
        }
        if (kind == Cart.UNDERWATER) {
            supplyAir();
        } else {
            if (appliedLimits != UpgradeServerConfig.limits()) {
                configureCapacity();
            }
            transferCargo();
        }
    }

    private void supplyAir() {
        if (!isInWater()) {
            airReserve = Math.min(RailTransport.AIR_CAPACITY, airReserve + AIR_REFILL_RATE);
            return;
        }
        for (var rider : getPassengers()) {
            if (airReserve <= 0) {
                return;
            }
            if (rider instanceof LivingEntity living && living.isEyeInFluid(FluidTags.WATER)
                    && living.getAirSupply() < living.getMaxAirSupply()) {
                living.setAirSupply(living.getAirSupply() + 1);
                if (random.nextInt(respirationFactor) == 0) {
                    airReserve--;
                    if ((airReserve == LOW_AIR || airReserve == 0) && living instanceof ServerPlayer player) {
                        player.displayClientMessage(airStatus(airReserve), true);
                    }
                }
            }
        }
    }

    @Override
    public boolean canBeRiddenUnderFluidType(FluidType type, Entity rider) {
        return kind == Cart.UNDERWATER && type == Fluids.WATER.getFluidType() || super.canBeRiddenUnderFluidType(type, rider);
    }

    @Override
    protected double getMaxSpeed() {
        return kind == Cart.UNDERWATER && isInWater() ? 0.4 : super.getMaxSpeed();
    }

    @Override
    public BlockState getDefaultDisplayBlockState() {
        return switch (kind) {
            case ENERGY -> MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState();
            case FLUID -> MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState();
            case UNDERWATER -> Blocks.CYAN_STAINED_GLASS.defaultBlockState();
        };
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (kind == Cart.UNDERWATER) {
            if (player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty() && cargoAccessibleTo(player)) {
                if (!level().isClientSide) {
                    player.displayClientMessage(airStatus(airReserve), true);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            return super.interact(player, hand);
        }
        var held = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && held.is(EquipmentIntegral.COMPONENTS)) {
            if (level() instanceof ServerLevel server && cargoAccessibleTo(player)) {
                var target = fittedStack(kind.item());
                var result = kind.item().installIntegral(server, target, held);
                if (result == MachineUpgrades.InstallResult.INSTALLED) {
                    var previous = integralPart();
                    integral = target.get(RailTransport.INTEGRAL);
                    configureCapacity();
                    held.consume(1, player);
                    if (!previous.isEmpty()) {
                        player.getInventory().placeItemBackInInventory(previous);
                    }
                    player.displayClientMessage(Component.translatable("message.mekenthalpy.field.hardened"), true);
                } else {
                    player.displayClientMessage(Component.translatable("message.mekenthalpy.install." + result.name().toLowerCase(Locale.ROOT)), true);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player.isShiftKeyDown() && level() instanceof ServerLevel server && MachineUpgrades.isEquipmentAugment(server, held)) {
            var target = fittedStack(kind.item());
            var result = MachineUpgrades.installEquipmentAugment(server, target, 0, player.hasInfiniteMaterials() ? held.copy() : held);
            if (result == MachineUpgrades.InstallResult.INSTALLED) {
                augment = kind.item().installedAugment(target);
                configureCapacity();
            } else {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.install." + result.name().toLowerCase(Locale.ROOT)), true);
            }
            return InteractionResult.CONSUME;
        }
        if (kind == Cart.ENERGY && !held.isEmpty()) {
            var other = held.getCapability(Capabilities.EnergyStorage.ITEM);
            if (other != null) {
                if (!level().isClientSide) {
                    if (player.isShiftKeyDown()) {
                        RailInventory.moveEnergy(energy, other, transferRate());
                    } else {
                        RailInventory.moveEnergy(other, energy, transferRate());
                    }
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
        } else if (kind == Cart.FLUID && !held.isEmpty() && FluidUtil.getFluidHandler(held).isPresent()) {
            if (!level().isClientSide) {
                FluidUtil.interactWithFluidHandler(player, hand, tank);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        if (!held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator()) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new RailCargoMenu(id, inventory, this), getDisplayName()),
                    buffer -> buffer.writeBoolean(kind == Cart.ENERGY));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected Item getDropItem() {
        return kind.item();
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(kind.item());
    }

    @Override
    public void destroy(Item item) {
        if (isRemoved()) {
            return;
        }
        var drop = fittedStack(item);
        drop.set(DataComponents.CUSTOM_NAME, getCustomName());
        if (!enchantments.isEmpty()) {
            drop.set(DataComponents.ENCHANTMENTS, enchantments);
        }
        var cargo = saveCargo();
        if (cargo != ItemContainerContents.EMPTY) {
            drop.set(RailTransport.CARGO, cargo);
        }
        if (kind == Cart.ENERGY && energy.getEnergyStored() > 0) {
            drop.set(RailTransport.ENERGY, energy.getEnergyStored());
        } else if (kind == Cart.FLUID && !tank.isEmpty()) {
            drop.set(RailTransport.FLUID, SimpleFluidContent.copyOf(tank.getFluid()));
        } else if (kind == Cart.UNDERWATER && airReserve < RailTransport.AIR_CAPACITY) {
            drop.set(RailTransport.AIR, airReserve);
        }
        kill();
        if (level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            spawnAtLocation(drop);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        var ops = registryAccess().createSerializationContext(NbtOps.INSTANCE);
        if (integral != null) {
            EquipmentIntegral.CODEC.encodeStart(ops, integral).result().ifPresent(value -> tag.put("rail_integral", value));
        }
        if (!enchantments.isEmpty()) {
            ItemEnchantments.CODEC.encodeStart(ops, enchantments).result().ifPresent(value -> tag.put("rail_enchantments", value));
        }
        if (augment != null) {
            EquipmentAugment.CODEC.encodeStart(ops, augment).result().ifPresent(value -> tag.put("rail_augment", value));
        }
        var cargo = saveCargo();
        if (cargo != ItemContainerContents.EMPTY) {
            ItemContainerContents.CODEC.encodeStart(ops, cargo).result().ifPresent(value -> tag.put("rail_cargo", value));
        }
        if (kind == Cart.ENERGY) {
            tag.putInt("rail_energy", energy.getEnergyStored());
        } else if (kind == Cart.FLUID) {
            tank.writeToNBT(registryAccess(), tag);
        } else {
            tag.putInt(AIR_SAVE_KEY, airReserve);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var ops = registryAccess().createSerializationContext(NbtOps.INSTANCE);
        enchantments = tag.contains("rail_enchantments") ? ItemEnchantments.CODEC.parse(ops, tag.get("rail_enchantments"))
                .result().orElse(ItemEnchantments.EMPTY) : ItemEnchantments.EMPTY;
        integral = kind != Cart.UNDERWATER && tag.contains("rail_integral")
                ? EquipmentIntegral.CODEC.parse(ops, tag.get("rail_integral")).result().orElse(null) : null;
        if (kind != Cart.UNDERWATER && integral == null && tag.getBoolean("rail_hardened")) {
            integral = RailCartItem.legacyIntegral();
        }
        augment = kind != Cart.UNDERWATER && tag.contains("rail_augment")
                ? EquipmentAugment.CODEC.parse(ops, tag.get("rail_augment")).result().orElse(null) : null;
        configureCapacity();
        if (kind == Cart.ENERGY) {
            energy.loadCargo(tag.getInt("rail_energy"));
        } else if (kind == Cart.FLUID) {
            tank.readFromNBT(registryAccess(), tag);
            tank.loadCargo(tank.getFluid());
        } else {
            loadAir(tag.contains(AIR_SAVE_KEY, Tag.TAG_INT) ? tag.getInt(AIR_SAVE_KEY) : RailTransport.AIR_CAPACITY);
        }
        readCargo(tag.contains("rail_cargo") ? ItemContainerContents.CODEC.parse(ops, tag.get("rail_cargo"))
                .result().orElse(ItemContainerContents.EMPTY) : ItemContainerContents.EMPTY);
    }

    private ItemStack fittedStack(Item item) {
        var stack = new ItemStack(item);
        if (integral != null) {
            stack.set(RailTransport.INTEGRAL, integral);
        }
        if (augment != null) {
            stack.set(RailTransport.AUGMENT, augment);
        }
        return stack;
    }

    private ItemContainerContents saveCargo() {
        if (deposit.isEmpty() && withdraw.isEmpty()) {
            return ItemContainerContents.EMPTY;
        }
        return ItemContainerContents.fromItems(List.of(deposit.getStack(), withdraw.getStack()));
    }

    private void readCargo(ItemContainerContents cargo) {
        var contents = NonNullList.withSize(2, ItemStack.EMPTY);
        cargo.copyInto(contents);
        deposit.setStackUnchecked(contents.get(0));
        withdraw.setStackUnchecked(contents.get(1));
    }
}
