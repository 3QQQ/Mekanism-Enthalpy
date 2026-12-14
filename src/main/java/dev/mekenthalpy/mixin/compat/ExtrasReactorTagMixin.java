package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.ExtrasGenerators;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import net.minecraft.tags.TagLoader.EntryWithSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TagLoader.class)
abstract class ExtrasReactorTagMixin {
    @Shadow @Final private String directory;

    @Inject(method = "load", at = @At("RETURN"))
    private void mekenthalpy$optionalReactorEntries(CallbackInfoReturnable<Map<ResourceLocation, List<EntryWithSource>>> callback) {
        if (!ExtrasGenerators.missing()) return;
        var tags = callback.getReturnValue();
        switch (directory) {
            case "tags/fluid" -> {
                mekenthalpy$optional(tags, "c:polonium-208");
                mekenthalpy$optional(tags, "c:polonium_containing_solution");
            }
            case "tags/item" -> {
                mekenthalpy$optional(tags, "c:buckets/polonium-208");
                mekenthalpy$optional(tags, "c:buckets/polonium_containing_solution");
            }
            case "tags/mekanism/chemical" -> {
                mekenthalpy$optional(tags, "mekanism_extras:polonium-208");
                mekenthalpy$optional(tags, "mekanism_extras:polonium_containing_steam");
            }
        }
    }

    @Unique
    private static void mekenthalpy$optional(Map<ResourceLocation, List<EntryWithSource>> tags, String name) {
        var entries = tags.get(ResourceLocation.parse(name));
        if (entries == null) return;
        // Keep required entries from every other pack, as well as removals and nested tag references.
        entries.replaceAll(value -> {
            var entry = value.entry();
            if (!value.remove() && value.source().equals("mod/mekanism_extras") && entry.isRequired()
                    && !entry.isTag() && entry.getId().getNamespace().equals("mekanism_extras")) {
                return new EntryWithSource(TagEntry.optionalElement(entry.getId()), value.source());
            }
            return value;
        });
    }
}
