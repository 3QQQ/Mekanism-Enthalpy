package dev.mekenthalpy.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class FieldToolServerConfig {
    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue PERMANENT_ICE;
    private static final ModConfigSpec.BooleanValue PERMANENT_OBSIDIAN;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("elementalCharges");
        PERMANENT_ICE = builder.comment("Allow freezing water sources into permanent ice.").define("permanentIce", false);
        PERMANENT_OBSIDIAN = builder.comment("Allow cooling lava sources into permanent obsidian.").define("permanentObsidian", false);
        builder.pop();
        SPEC = builder.build();
    }

    private FieldToolServerConfig() {
    }

    public static void register(ModContainer mod) {
        mod.registerConfig(ModConfig.Type.SERVER, SPEC, "mekenthalpy-field-tools-server.toml");
    }

    public static boolean permanentIce() {
        return PERMANENT_ICE.get();
    }

    public static boolean permanentObsidian() {
        return PERMANENT_OBSIDIAN.get();
    }
}
