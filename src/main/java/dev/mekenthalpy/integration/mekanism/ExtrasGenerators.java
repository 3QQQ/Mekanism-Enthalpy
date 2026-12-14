package dev.mekenthalpy.integration.mekanism;

import net.neoforged.fml.ModList;

/** Extras 1.4.x registers its reactor content only when Mekanism Generators is present. */
public final class ExtrasGenerators {
    private ExtrasGenerators() {}

    public static boolean missing() {
        var mods = ModList.get();
        if (mods == null || mods.isLoaded("mekanismgenerators")) return false;
        var extras = mods.getModContainerById("mekanism_extras");
        if (extras.isEmpty()) return false;
        String version = extras.get().getModInfo().getVersion().toString();
        return version.equals("1.4.1") || version.equals("1.4.2");
    }
}
