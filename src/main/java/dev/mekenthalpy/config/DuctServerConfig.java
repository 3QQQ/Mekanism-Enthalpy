package dev.mekenthalpy.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class DuctServerConfig {
    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue CRYO_RATE;

    static {
        var builder = new ModConfigSpec.Builder();
        CRYO_RATE = builder.defineInRange("cryoJoulesPerPortPerTick", 256000, 32000, 16000000);
        SPEC = builder.build();
    }

    public static void register(ModContainer mod) {
        mod.registerConfig(ModConfig.Type.SERVER, SPEC, "mekenthalpy-ducts-server.toml");
    }

    public static int cryoRate() {
        return SPEC.isLoaded() ? CRYO_RATE.get() : 256000;
    }

    private DuctServerConfig() {}
}
