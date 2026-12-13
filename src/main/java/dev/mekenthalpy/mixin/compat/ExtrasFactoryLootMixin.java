package dev.mekenthalpy.mixin.compat;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skip only the four orphaned factory tables supplied by the affected Extras builds. */
@Mixin(SimpleJsonResourceReloadListener.class)
abstract class ExtrasFactoryLootMixin {
    @Inject(method = "scanDirectory", at = @At("RETURN"))
    private static void mekenthalpy$skipMissingExtrasFactories(ResourceManager resources, String directory, Gson gson,
                                                                Map<ResourceLocation, JsonElement> entries, CallbackInfo ci) {
        if (!directory.equals(Registries.elementsDirPath(Registries.LOOT_TABLE))) {
            return;
        }
        var extras = ModList.get().getModContainerById("mekanism_extras");
        if (extras.isEmpty()) {
            return;
        }
        String version = extras.get().getModInfo().getVersion().toString();
        if (!version.equals("1.4.1") && !version.equals("1.4.2")) {
            return;
        }
        var files = FileToIdConverter.json(directory);
        for (String tier : List.of("absolute", "supreme", "cosmic", "infinite")) {
            var block = ResourceLocation.fromNamespaceAndPath("mekanism_extras", tier + "_chemical_infusing_factory");
            var table = block.withPrefix("blocks/");
            if (!entries.containsKey(table) || BuiltInRegistries.ITEM.containsKey(block) || BuiltInRegistries.BLOCK.containsKey(block)) {
                continue;
            }
            // A pack author can supply a valid replacement even when the matching block is absent.
            var resource = resources.getResource(files.idToFile(table));
            if (resource.isPresent() && resource.get().sourcePackId().equals("mod/mekanism_extras")) {
                entries.remove(table);
            }
        }
    }
}
