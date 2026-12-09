package dev.mekenthalpy.fluid;

import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ExperienceFluid {
    public static final int MILLIBUCKETS_PER_POINT = 20;
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Enthalpy.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Enthalpy.MOD_ID);
    public static final DeferredHolder<FluidType, FluidType> TYPE = TYPES.register("experience",
            () -> new FluidType(FluidType.Properties.create().descriptionId("fluid.mekenthalpy.experience")));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SOURCE = FLUIDS.register("experience",
            () -> new BaseFlowingFluid.Source(properties()));
    private static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING = FLUIDS.register("flowing_experience",
            () -> new BaseFlowingFluid.Flowing(properties()));

    private ExperienceFluid() {
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }

    private static BaseFlowingFluid.Properties properties() {
        // With no block or bucket supplied, this resource stays inside machine and item tanks.
        return new BaseFlowingFluid.Properties(TYPE, SOURCE, FLOWING);
    }
}
