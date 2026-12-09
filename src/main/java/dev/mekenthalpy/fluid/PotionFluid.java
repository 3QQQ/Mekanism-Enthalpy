package dev.mekenthalpy.fluid;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.NullifierTile;
import mekanism.api.security.IBlockSecurityUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class PotionFluid {
    public static final int BOTTLE = 250;
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Enthalpy.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Enthalpy.MOD_ID);
    public static final DeferredHolder<FluidType, FluidType> TYPE = TYPES.register("potion",
            () -> new FluidType(FluidType.Properties.create().descriptionId("fluid.mekenthalpy.potion")) {
                @Override
                public Component getDescription(FluidStack stack) {
                    var potion = contents(stack);
                    if (!hasContents(stack)) {
                        return super.getDescription(stack);
                    }
                    var bottle = new ItemStack(Items.POTION);
                    bottle.set(DataComponents.POTION_CONTENTS, potion);
                    return bottle.getHoverName();
                }
            });
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SOURCE =
            FLUIDS.register("potion", () -> new BaseFlowingFluid.Source(properties()));
    private static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING =
            FLUIDS.register("flowing_potion", () -> new BaseFlowingFluid.Flowing(properties()));

    private PotionFluid() {
    }

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TYPE, SOURCE, FLOWING);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
        NeoForge.EVENT_BUS.addListener(PotionFluid::transferBottle);
    }

    public static FluidStack dose(PotionContents contents, int amount) {
        var stack = new FluidStack(SOURCE.get(), amount);
        stack.set(DataComponents.POTION_CONTENTS, contents);
        return stack;
    }

    public static PotionContents contents(FluidStack stack) {
        return stack.is(SOURCE.get()) ? stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY) : PotionContents.EMPTY;
    }

    public static boolean hasContents(FluidStack stack) {
        var contents = contents(stack);
        return contents.potion().isPresent() || contents.hasEffects();
    }

    private static void transferBottle(PlayerInteractEvent.RightClickBlock event) {
        var world = event.getLevel();
        var player = event.getEntity();
        var pos = event.getPos();
        var held = event.getItemStack();
        boolean filled = held.is(Items.POTION);
        if (world.isClientSide() || player.isSpectator() || player.isSecondaryUseActive()
                || !filled && !held.is(Items.GLASS_BOTTLE)) {
            return;
        }
        var stored = held.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (filled && !stored.hasEffects() && stored.potion().filter(potion -> !potion.equals(Potions.WATER)).isEmpty()) {
            return;
        }
        var tank = world.getBlockEntity(pos) instanceof NullifierTile terminal ? terminal.stagingPort()
                : world.getCapability(Capabilities.FluidHandler.BLOCK, pos, event.getFace());
        if (tank == null) {
            return;
        }
        var simulated = filled ? dose(stored, BOTTLE) : tank.drain(BOTTLE, FluidAction.SIMULATE);
        if (!filled && (simulated.getAmount() != BOTTLE || !hasContents(simulated))) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, world, pos)) {
            return;
        }
        ItemStack output;
        if (filled) {
            if (tank.fill(simulated, FluidAction.SIMULATE) != BOTTLE || tank.fill(simulated, FluidAction.EXECUTE) <= 0) {
                return;
            }
            output = new ItemStack(Items.GLASS_BOTTLE);
        } else {
            var drained = tank.drain(simulated, FluidAction.EXECUTE);
            if (drained.getAmount() != BOTTLE || !hasContents(drained)) {
                if (!drained.isEmpty()) {
                    tank.fill(drained, FluidAction.EXECUTE);
                }
                return;
            }
            output = new ItemStack(Items.POTION);
            output.set(DataComponents.POTION_CONTENTS, contents(drained));
        }
        player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(held, player, output));
        event.setCancellationResult(InteractionResult.CONSUME);
    }
}
