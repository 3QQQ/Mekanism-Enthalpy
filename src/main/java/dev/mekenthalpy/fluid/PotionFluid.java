package dev.mekenthalpy.fluid;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.NullifierTile;
import dev.mekenthalpy.machine.SolidProcessorTile;
import mekanism.api.security.IBlockSecurityUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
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

    public static FluidStack bottledFluid(ItemStack bottle) {
        var contents = bottle.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (contents.equals(new PotionContents(Potions.WATER))) {
            return new FluidStack(Fluids.WATER, BOTTLE);
        }
        return contents.potion().isPresent() || contents.hasEffects() ? dose(contents, BOTTLE) : FluidStack.EMPTY;
    }

    public static ItemStack fillBottle(FluidStack fluid) {
        if (fluid.getAmount() != BOTTLE) {
            return ItemStack.EMPTY;
        }
        if (fluid.is(FluidTags.WATER)) {
            return PotionContents.createItemStack(Items.POTION, Potions.WATER);
        }
        if (!hasContents(fluid)) {
            return ItemStack.EMPTY;
        }
        var bottle = new ItemStack(Items.POTION);
        bottle.set(DataComponents.POTION_CONTENTS, contents(fluid));
        return bottle;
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
        var tile = world.getBlockEntity(pos);
        boolean brewer = tile instanceof SolidProcessorTile processor && processor.brewedLiquid() != null;
        var tank = tile instanceof NullifierTile terminal ? terminal.stagingPort()
                : world.getCapability(Capabilities.FluidHandler.BLOCK, pos, event.getFace());
        if (tank == null) {
            return;
        }
        var simulated = filled ? bottledFluid(held) : tank.drain(BOTTLE, FluidAction.SIMULATE);
        if (simulated.isEmpty() || !brewer && !hasContents(simulated)) {
            return;
        }
        var output = filled ? new ItemStack(Items.GLASS_BOTTLE) : fillBottle(simulated);
        if (output.isEmpty()) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, world, pos)) {
            return;
        }
        if (filled) {
            if (tank.fill(simulated, FluidAction.SIMULATE) != BOTTLE || tank.fill(simulated, FluidAction.EXECUTE) != BOTTLE) {
                return;
            }
        } else {
            var drained = tank.drain(simulated, FluidAction.EXECUTE);
            if (drained.getAmount() != BOTTLE || !FluidStack.isSameFluidSameComponents(simulated, drained)) {
                if (!drained.isEmpty()) {
                    tank.fill(drained, FluidAction.EXECUTE);
                }
                return;
            }
        }
        player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(held, player, output));
        event.setCancellationResult(InteractionResult.CONSUME);
    }
}
