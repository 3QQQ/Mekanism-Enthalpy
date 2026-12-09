package dev.mekenthalpy.rail;

import dev.mekenthalpy.integration.mekanism.EnthalpyEnergyDisplay;
import dev.mekenthalpy.item.AugmentableEquipment;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.EquipmentIntegral;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.item.filter.EquipmentFluidTank;
import dev.mekenthalpy.item.filter.IngressFilter;
import dev.mekenthalpy.rail.RailTransport.Cart;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import org.jetbrains.annotations.Nullable;

public final class RailCartItem extends Item implements AugmentableEquipment {
    private final Cart kind;

    RailCartItem(Cart kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    static ComponentEnergyStorage energy(ItemStack stack) {
        int rate = transferRate(profile(stack), stack.get(RailTransport.AUGMENT));
        return new ComponentEnergyStorage(stack, RailTransport.ENERGY.get(), cargoCapacity(stack, RailTransport.ENERGY_CAPACITY), rate) {
            @Override
            public int getEnergyStored() {
                return stack.getOrDefault(RailTransport.ENERGY, 0);
            }

            @Override
            protected void setEnergy(int energy) {
                stack.set(RailTransport.ENERGY, energy);
            }
        };
    }

    static FluidHandlerItemStack tank(ItemStack stack) {
        return new EquipmentFluidTank(RailTransport.FLUID, stack, cargoCapacity(stack, RailTransport.FLUID_CAPACITY),
                () -> EquipmentAugment.filter(profile(stack).capacityMultiplier() > 1, stack.get(RailTransport.AUGMENT), IngressFilter.Kind.FLUID));
    }

    static int transferRate(EquipmentIntegral.Profile profile, @Nullable EquipmentAugment augment) {
        return EquipmentAugment.transfer(profile.transfer(RailTransport.ENERGY_RATE), profile.capacityMultiplier() > 1, augment);
    }

    static EquipmentIntegral legacyIntegral() {
        return new EquipmentIntegral(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack(), EquipmentIntegral.Profile.HARDENED);
    }

    static @Nullable EquipmentIntegral fittedIntegral(ItemStack stack) {
        var integral = stack.get(RailTransport.INTEGRAL);
        return integral == null && stack.getOrDefault(RailTransport.HARDENED, false) ? legacyIntegral() : integral;
    }

    private static EquipmentIntegral.Profile profile(ItemStack stack) {
        var integral = stack.get(RailTransport.INTEGRAL);
        if (integral != null) {
            return integral.profile();
        }
        return stack.getOrDefault(RailTransport.HARDENED, false) ? EquipmentIntegral.Profile.HARDENED : EquipmentIntegral.Profile.BASE;
    }

    private static int cargoCapacity(ItemStack stack, int base) {
        return Holding.capacity(stack, base, EquipmentAugment.capacity(base, profile(stack).capacityMultiplier(), stack.get(RailTransport.AUGMENT)));
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return kind == Cart.UNDERWATER || stack.is(Holding.CONTAINERS) || super.isEnchantable(stack);
    }

    @Override
    public int getEnchantmentValue() {
        return kind == Cart.UNDERWATER ? 10 : 5;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return kind == Cart.UNDERWATER && enchantment.is(Enchantments.RESPIRATION) || super.supportsEnchantment(stack, enchantment);
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        return kind == Cart.UNDERWATER && enchantment.is(Enchantments.RESPIRATION) || super.isPrimaryItemFor(stack, enchantment);
    }

    @Override
    public boolean supportsHardening() {
        return kind != Cart.UNDERWATER;
    }

    @Override
    public boolean isHardened(ItemStack stack) {
        return profile(stack).capacityMultiplier() > 1;
    }

    @Override
    public ItemStack integralPart(ItemStack stack) {
        var integral = fittedIntegral(stack);
        return integral == null ? ItemStack.EMPTY : integral.part().copy();
    }

    @Override
    public InstallResult installIntegral(ServerLevel level, ItemStack stack, ItemStack source) {
        if (!supportsHardening() || !source.is(EquipmentIntegral.COMPONENTS)) {
            return InstallResult.WRONG_MACHINE;
        }
        var proposed = MachineUpgrades.equipmentIntegral(level, source).orElse(null);
        if (proposed == null) {
            return InstallResult.WRONG_MACHINE;
        }
        if (!proposed.expands(profile(stack))) {
            return InstallResult.OCCUPIED_SLOT;
        }
        stack.set(RailTransport.INTEGRAL, new EquipmentIntegral(source.copyWithCount(1), proposed));
        stack.remove(RailTransport.HARDENED);
        return InstallResult.INSTALLED;
    }

    @Override
    public void setHardened(ItemStack stack, boolean hardened) {
        if (hardened) {
            if (!stack.has(RailTransport.INTEGRAL)) {
                stack.set(RailTransport.HARDENED, true);
            }
        } else {
            stack.remove(RailTransport.HARDENED);
            stack.remove(RailTransport.INTEGRAL);
        }
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return installedAugment(stack) == null && fitsWithoutAugment(stack, 1);
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return kind == Cart.ENERGY && type == AugmentType.ENERGY
                || kind == Cart.FLUID && (type == AugmentType.FLUID || type == AugmentType.FLUID_FILTER);
    }

    @Override
    public EquipmentAugment installedAugment(ItemStack stack) {
        return stack.get(RailTransport.AUGMENT);
    }

    @Override
    public void fitAugment(ItemStack stack, EquipmentAugment augment) {
        stack.set(RailTransport.AUGMENT, augment);
    }

    @Override
    public boolean removeAugment(ItemStack stack) {
        if (installedAugment(stack) == null || !fitsWithoutAugment(stack, profile(stack).capacityMultiplier())) {
            return false;
        }
        stack.remove(RailTransport.AUGMENT);
        return true;
    }

    private boolean fitsWithoutAugment(ItemStack stack, int multiplier) {
        return switch (kind) {
            case ENERGY -> stack.getOrDefault(RailTransport.ENERGY, 0) <= Holding.capacity(stack, RailTransport.ENERGY_CAPACITY,
                    multiplier * RailTransport.ENERGY_CAPACITY);
            case FLUID -> stack.getOrDefault(RailTransport.FLUID, SimpleFluidContent.EMPTY).copy().getAmount()
                    <= Holding.capacity(stack, RailTransport.FLUID_CAPACITY, multiplier * RailTransport.FLUID_CAPACITY);
            case UNDERWATER -> true;
        };
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return RailVehiclePlacement.place(context, this::create);
    }

    private RailMinecart create(Level level, ItemStack stack) {
        var cart = kind.type().create(level);
        if (cart != null) {
            cart.readItem(stack);
        }
        return cart;
    }

    static void registerDispensers() {
        for (Cart kind : Cart.values()) {
            var item = kind.item();
            RailVehiclePlacement.registerDispenser(item, item::create);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (kind == Cart.ENERGY) {
            var storage = energy(stack);
            tooltip.add(EnthalpyEnergyDisplay.forgeStorage(storage.getEnergyStored(), storage.getMaxEnergyStored())
                    .withStyle(ChatFormatting.GRAY));
        } else if (kind == Cart.FLUID) {
            var storage = tank(stack);
            var fluid = storage.getFluid();
            tooltip.add(Component.translatable("message.mekenthalpy.rail.fluid", fluid.isEmpty()
                    ? Component.translatable("tooltip.mekenthalpy.field.empty") : fluid.getHoverName(),
                    fluid.getAmount(), storage.getTankCapacity(0)).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(RailMinecart.airStatus(stack.getOrDefault(RailTransport.AIR, RailTransport.AIR_CAPACITY))
                    .withStyle(ChatFormatting.GRAY));
        }
        var integral = integralPart(stack);
        if (!integral.isEmpty()) {
            tooltip.add(integral.getHoverName().copy().withStyle(ChatFormatting.GRAY));
        }
        var part = augmentPart(stack);
        if (!part.isEmpty()) {
            tooltip.add(part.getHoverName().copy().withStyle(ChatFormatting.GRAY));
        }
    }
}
