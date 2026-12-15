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
        if (directory.equals(Registries.elementsDirPath(Registries.RECIPE))) {
            var mods = ModList.get();
            if (!mods.isLoaded("ae2wtlib") && mods.getModContainerById("advanced_ae")
                    .filter(mod -> mod.getModInfo().getVersion().toString().equals("1.6.12-1.21.1")).isPresent()) {
                var files = FileToIdConverter.json(directory);
                for (String path : List.of("wt_combine_access", "wt_combine_crafting", "wt_combine_encoding", "wt_upgrade_quantum_crafter_terminal")) {
                    var id = ResourceLocation.fromNamespaceAndPath("advanced_ae", path);
                    var recipe = entries.get(id);
                    if (recipe == null || !recipe.isJsonObject()) continue;
                    var type = recipe.getAsJsonObject().get("type");
                    if (type == null || !type.isJsonPrimitive()) continue;
                    String serializer = type.getAsString();
                    if (!serializer.equals("ae2wtlib:combine") && !serializer.equals("ae2wtlib:upgrade")
                            || BuiltInRegistries.RECIPE_SERIALIZER.containsKey(ResourceLocation.parse(serializer))) continue;
                    var original = resources.getResource(files.idToFile(id));
                    if (original.isPresent() && original.get().sourcePackId().equals("mod/advanced_ae")) entries.remove(id);
                }
            }
            if (!ExtrasGenerators.missing()) return;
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
        if (mods.getModContainerById("mekenergistics")
                .filter(mod -> mod.getModInfo().getVersion().toString().equals("3.0.7")).isPresent()) {
            // The distributed block tables include optional families even if their blocks are not registered.
            for (var key : List.copyOf(entries.keySet())) {
                if (key.getNamespace().equals("mekenergistics") && key.getPath().startsWith("blocks/me_")) {
                    mekenthalpy$skipMissing(resources, files, entries, "mekenergistics", key.getPath().substring("blocks/".length()));
                }
            }
        }
        if (mods.getModContainerById("ae2lt")
                .filter(mod -> mod.getModInfo().getVersion().toString().equals("2.1.2-beta4")).isPresent()) {
            mekenthalpy$skipMissing(resources, files, entries, "ae2lt", "overloaded_power_supply");
        }
        if (mods.getModContainerById("extendedae")
                .filter(mod -> mod.getModInfo().getVersion().toString().equals("1.21-2.2.43-neoforge")).isPresent()) {
            mekenthalpy$skipMissing(resources, files, entries, "extendedae", "ex_emc_interface");
        }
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
