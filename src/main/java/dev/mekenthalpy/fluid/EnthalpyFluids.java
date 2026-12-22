package dev.mekenthalpy.fluid;

import dev.mekenthalpy.Enthalpy;
import java.util.List;
import mekanism.common.registration.impl.FluidDeferredRegister;
import mekanism.common.registration.impl.FluidDeferredRegister.MekanismFluidType;
import mekanism.common.registration.impl.FluidRegistryObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

public final class EnthalpyFluids {
    private static final FluidDeferredRegister FLUIDS = new FluidDeferredRegister(Enthalpy.MOD_ID);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> CONCENTRATED_BRINE =
            FLUIDS.register("concentrated_brine", properties -> properties.density(1_250).viscosity(1_350).canConvertToSource(false),
                    render -> render.texture(ResourceLocation.withDefaultNamespace("block/water_still"),
                            ResourceLocation.withDefaultNamespace("block/water_flow")).tint(0xFF8EBDAD));
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> BIOMASS_OIL =
            FLUIDS.register("biomass_oil", properties -> properties.density(900).viscosity(1_600).canConvertToSource(false),
                    render -> render.texture(ResourceLocation.withDefaultNamespace("block/water_still"),
                            ResourceLocation.withDefaultNamespace("block/water_flow")).tint(0xFFAD7829));

    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> LATEX = register("latex", 1060, 2100, 0xFFF2E4BB);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> RESIN = register("resin", 1100, 3800, 0xFFE3A15B);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> SAP = register("sap", 1020, 1250, 0xFFBFD88E);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> TREE_OIL = register("tree_oil", 860, 1450, 0xFFCCA552);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> CRUDE_OIL = register("crude_oil", 970, 2900, 0xFF343436);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> LIGHT_OIL = register("light_oil", 860, 1400, 0xFFE2A157);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> HEAVY_OIL = register("heavy_oil", 1070, 4200, 0xFF604C48);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> REFINED_FUEL = register("refined_fuel", 820, 950, 0xFFDBB656);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> CREOSOTE = register("creosote", 1080, 2000, 0xFF895939);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> REDSTONE =
            register("redstone", 1250, 2050, 0xFFE05255, 5);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> GLOWSTONE =
            register("glowstone", 800, 1280, 0xFFF4D071, 15);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> ENDER =
            register("ender", 1040, 1650, 0xFF46A995, 3);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> SYRUP =
            register("syrup", 1120, 3250, 0xFFAD7645);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> HONEY =
            register("honey", 1400, 5000, 0xFFE99737);

    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> PYROTHEUM =
            register("pyrotheum", 2000, 3500, 0xFFFF6B13, 15);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> CRYOTHEUM =
            register("cryotheum", 1500, 2500, 0xFF52E7FF, 6);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> AEROTHEUM =
            register("aerotheum", 250, 750, 0xFFCEFF81, 4);
    public static final FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> PETROTHEUM =
            register("petrotheum", 2600, 4000, 0xFFAF723E);

    private EnthalpyFluids() {
    }

    public static void register(IEventBus bus) {
        FLUIDS.register(bus);
        ExperienceFluid.register(bus);
        PotionFluid.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(FLUIDS::registerBucketDispenserBehavior));
    }

    public static FluidDeferredRegister registry() {
        return FLUIDS;
    }

    public static List<FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem>> entries() {
        return List.of(CONCENTRATED_BRINE, BIOMASS_OIL, LATEX, RESIN, SAP, TREE_OIL,
                CRUDE_OIL, LIGHT_OIL, HEAVY_OIL, REFINED_FUEL, CREOSOTE, REDSTONE, GLOWSTONE, ENDER, SYRUP, HONEY,
                PYROTHEUM, CRYOTHEUM, AEROTHEUM, PETROTHEUM);
    }

    private static FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> register(
            String name, int density, int viscosity, int tint) {
        return register(name, density, viscosity, tint, 0);
    }

    private static FluidRegistryObject<MekanismFluidType, BaseFlowingFluid.Source, BaseFlowingFluid.Flowing, LiquidBlock, BucketItem> register(
            String name, int density, int viscosity, int tint, int light) {
        return FLUIDS.register(name, properties -> properties.density(density).viscosity(viscosity).lightLevel(light)
                        .temperature(switch (name) {
                            case "pyrotheum" -> 4000;
                            case "cryotheum" -> 50;
                            default -> 300;
                        }).canConvertToSource(false),
                render -> render.texture(ResourceLocation.withDefaultNamespace("block/water_still"),
                        ResourceLocation.withDefaultNamespace("block/water_flow")).tint(tint));
    }
}
