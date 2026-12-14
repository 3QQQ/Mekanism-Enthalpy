package dev.mekenthalpy.mixin.compat;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import dev.mekenthalpy.integration.mekanism.ExtrasGenerators;
import java.util.List;
import java.util.Map;
import mekanism.api.MekanismAPI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ignore known orphaned tables only in their original addon packs and affected releases. */
@Mixin(SimpleJsonResourceReloadListener.class)
abstract class ExtrasFactoryLootMixin {
    @Inject(method = "scanDirectory", at = @At("RETURN"))
    private static void mekenthalpy$skipMissingAddonTables(ResourceManager resources, String directory, Gson gson,
            Map<ResourceLocation, JsonElement> entries, CallbackInfo ci) {
        if (directory.equals(Registries.elementsDirPath(Registries.RECIPE)) && ExtrasGenerators.missing()) {
            var id = ResourceLocation.parse("mekanism_extras:processing/lategame/polonium");
            if (entries.containsKey(id) && !MekanismAPI.CHEMICAL_REGISTRY.containsKey(ResourceLocation.parse("mekanism_extras:polonium-208"))) {
                var resource = resources.getResource(FileToIdConverter.json(directory).idToFile(id));
                if (resource.isPresent() && resource.get().sourcePackId().equals("mod/mekanism_extras")) {
                    entries.remove(id);
                }
            }
            return;
        }
        if (!directory.equals(Registries.elementsDirPath(Registries.LOOT_TABLE))) {
            return;
        }
        var mods = ModList.get();
        var files = FileToIdConverter.json(directory);
        var extras = mods.getModContainerById("mekanism_extras");
        if (extras.isPresent()) {
            String version = extras.get().getModInfo().getVersion().toString();
            if (version.equals("1.4.1") || version.equals("1.4.2")) {
                for (var tier : List.of("absolute", "supreme", "cosmic", "infinite")) {
                    mekenthalpy$skipMissing(resources, files, entries, "mekanism_extras", tier + "_chemical_infusing_factory");
                }
            }
        }
        if (ExtrasGenerators.missing()) {
            for (String block : List.of("lead_coated_laser_focus_matrix", "naquadah_reactor_casing", "naquadah_reactor_port",
                    "naquadah_reactor_controller", "naquadah_reactor_logic_adapter")) {
                mekenthalpy$skipMissing(resources, files, entries, "mekanism_extras", block);
            }
        }
        var evolved = mods.getModContainerById("evolvedmekanism");
        if (evolved.isPresent() && !mods.isLoaded("mekanismgenerators")
                && evolved.get().getModInfo().getVersion().toString().equals("1.3.0-fix3")) {
            // These blocks are conditional on Generators, but their 26 bundled tables are unconditional.
            for (var tier : List.of("advanced", "elite", "ultimate", "overclocked", "quantum", "dense", "multiversal", "creative")) {
                for (var kind : List.of("wind", "solar", "lunar")) {
                    mekenthalpy$skipMissing(resources, files, entries, "evolvedmekanism", tier + "_" + kind + "_generator");
                }
            }
            mekenthalpy$skipMissing(resources, files, entries, "evolvedmekanism", "lunar_generator");
            mekenthalpy$skipMissing(resources, files, entries, "evolvedmekanism", "basic_advanced_lunar_generator");
        }
    }

    @Unique
    private static void mekenthalpy$skipMissing(ResourceManager resources, FileToIdConverter files,
            Map<ResourceLocation, JsonElement> entries, String namespace, String path) {
        var block = ResourceLocation.fromNamespaceAndPath(namespace, path);
        var table = block.withPrefix("blocks/");
        if (!entries.containsKey(table) || BuiltInRegistries.ITEM.containsKey(block) || BuiltInRegistries.BLOCK.containsKey(block)) return;
        // A pack author can supply a valid replacement even when the matching block is absent.
        var resource = resources.getResource(files.idToFile(table));
        if (resource.isPresent() && resource.get().sourcePackId().equals("mod/" + namespace)) {
            entries.remove(table);
        }
    }
}
