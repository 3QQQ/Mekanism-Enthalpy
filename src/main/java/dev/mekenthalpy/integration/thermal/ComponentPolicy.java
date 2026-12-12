package dev.mekenthalpy.integration.thermal;

import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-synchronized limits on new installations. Loading a save or taking out a part never consumes it. */
public final class ComponentPolicy {
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLED;
    private static final ForgeConfigSpec.BooleanValue NATIVE;
    private static final ForgeConfigSpec.BooleanValue SPECIALIZATIONS;
    private static final ForgeConfigSpec.IntValue SLOTS;
    private static final ForgeConfigSpec.IntValue SPEED;
    private static final ForgeConfigSpec.IntValue EFFICIENCY;
    private static final ForgeConfigSpec.DoubleValue CAPACITY;
    private static final ForgeConfigSpec.DoubleValue USAGE;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXCLUDED_MACHINES;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXCLUDED_PARTS;
    private static final Limits DEFAULT = new Limits(true, true, true, 5, 4, 4, 256, 0, Set.of(), Set.of());
    private static volatile Limits current = DEFAULT;

    static {
        var spec = new ForgeConfigSpec.Builder();
        spec.comment("Limits apply to new Thermal components on Mekanism devices. Existing inventory can always be recovered.")
                .push("components");
        ENABLED = spec.define("enabled", true);
        NATIVE = spec.comment("Include Mekanism and Mekanism Generators.").define("allowNativeMekanism", true);
        SPECIALIZATIONS = spec.comment("Allow filters, bulk ejection, extra buffers and generator specializations.")
                .define("allowSpecializations", true);
        SLOTS = spec.defineInRange("maxSlots", 5, 0, 5);
        SPEED = spec.defineInRange("maxSpeedAugments", 4, 0, 4);
        EFFICIENCY = spec.defineInRange("maxEfficiencyAugments", 4, 0, 4);
        CAPACITY = spec.comment("Maximum product of component and capacity augments. Does not include Holding.")
                .defineInRange("maxCapacityMultiplier", 256D, 1D, 256D);
        USAGE = spec.comment("Minimum energy fraction from efficiency augments alone.")
                .defineInRange("minEnergyUsageMultiplier", 0D, 0D, 1D);
        EXCLUDED_MACHINES = spec.defineListAllowEmpty("excludedMachines", List.<String>of(), ComponentPolicy::validId);
        EXCLUDED_PARTS = spec.defineListAllowEmpty("excludedParts", List.<String>of(), ComponentPolicy::validId);
        spec.pop();
        SPEC = spec.build();
    }

    private ComponentPolicy() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.getModEventBus().addListener(ComponentPolicy::onConfig);
        context.registerConfig(ModConfig.Type.SERVER, SPEC);
    }

    private static boolean validId(Object token) {
        return token instanceof String text && text.contains(":") && ResourceLocation.tryParse(text) != null;
    }

    private static void onConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) {
            current = event instanceof ModConfigEvent.Unloading ? DEFAULT : new Limits(ENABLED.get(), NATIVE.get(), SPECIALIZATIONS.get(),
                    SLOTS.get(), SPEED.get(), EFFICIENCY.get(), CAPACITY.get(), USAGE.get(),
                    Set.copyOf(EXCLUDED_MACHINES.get()), Set.copyOf(EXCLUDED_PARTS.get()));
        }
    }

    public static Limits limits() {
        return current;
    }

    public record Limits(boolean enabled, boolean nativeMachines, boolean specializations, int maxSlots, int speedLimit,
                         int efficiencyLimit, double capacityLimit, double minimumEnergy, Set<String> machines, Set<String> parts) {
        public boolean allows(BlockEntity machine, MekThermalPart part) {
            if (!enabled || part == null || parts.contains(part.id().toString())) {
                return false;
            }
            var id = ForgeRegistries.BLOCKS.getKey(machine.getBlockState().getBlock());
            if (id == null || machines.contains(id.toString()) || !nativeMachines
                    && (id.getNamespace().equals("mekanism") || id.getNamespace().equals("mekanismgenerators"))) {
                return false;
            }
            if (part.isComponent()) {
                return true;
            }
            return maxSlots > 0 && (specializations || part.isCoil() || part == MekThermalPart.EFFICIENCY || part == MekThermalPart.SPEED)
                    && limit(part) > 0;
        }

        int limit(MekThermalPart type) {
            return switch (type) {
                case SPEED -> speedLimit;
                case EFFICIENCY -> efficiencyLimit;
                default -> type.limit();
            };
        }
    }
}
