package dev.mekenthalpy.integration.thermal.adaptive;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/** A per-reload resolver. Never convert a tagged stack, a tool, a mould or one half of a reversible pair. */
final class MaterialResolver {
    private static final Set<String> FORMS = Set.of("ingots", "dusts", "nuggets", "plates", "gears", "rods", "gems", "wires");
    private final ProcessingRules rules;
    private final Map<ResourceLocation, Item> preferred = new HashMap<>();
    private final Map<Item, List<ResourceLocation>> itemTags = new HashMap<>();
    private Object unifier;
    private Method replacement;

    MaterialResolver(ProcessingRules rules) {
        this.rules = rules;
        if (rules.useAlmostUnified() && ModList.get().isLoaded("almostunified")) {
            try {
                Class<?> api = Class.forName("com.almostreliable.unified.AlmostUnified");
                if (Boolean.TRUE.equals(api.getMethod("isRuntimeLoaded").invoke(null))) {
                    Object runtime = api.getMethod("getRuntime").invoke(null);
                    Object map = Class.forName("com.almostreliable.unified.AlmostUnifiedRuntime")
                            .getMethod("getReplacementMap").invoke(runtime);
                    if (map instanceof Optional<?> optional && optional.isPresent()) {
                        unifier = optional.get();
                        replacement = unifier.getClass().getMethod("getReplacementForItem", ResourceLocation.class);
                    }
                }
            } catch (ReflectiveOperationException | LinkageError failure) {
                LogUtils.getLogger().warn("Cannot read Almost Unified's replacement map. Using explicit material priorities.", failure);
            }
        }
    }

    boolean hasUnifier() {
        return replacement != null;
    }

    boolean allowed(ItemStack stack) {
        return !stack.isEmpty() && !rules.excludedItems().contains(id(stack.getItem()));
    }

    List<ResourceLocation> tags(ItemStack stack) {
        return itemTags.computeIfAbsent(stack.getItem(), item -> stack.getTags().map(TagKey::location)
                .filter(key -> key.getNamespace().equals("forge") || key.getNamespace().equals("c"))
                .sorted(Comparator.comparing(ResourceLocation::toString)).toList());
    }

    String material(ItemStack stack, String form) {
        for (var tag : tags(stack)) {
            if (tag.getPath().startsWith(form + "/")) {
                String metal = tag.getPath().substring(form.length() + 1);
                if (!metal.contains("/") && !metal.isEmpty()) {
                    return metal;
                }
            }
        }
        return "";
    }

    boolean is(ItemStack stack, String form, String material) {
        return !material.isEmpty() && tags(stack).stream().anyMatch(tag -> tag.getPath().equals(form + "/" + material));
    }

    ItemStack output(ItemStack raw) {
        if (!allowed(raw) || raw.hasTag() || raw.isDamageableItem()) {
            return raw.copy();
        }
        var forms = tags(raw).stream().filter(tag -> {
            var path = tag.getPath();
            int slash = path.indexOf('/');
            return slash > 0 && slash == path.lastIndexOf('/') && FORMS.contains(path.substring(0, slash));
        }).toList();
        if (forms.isEmpty() || forms.stream().map(ResourceLocation::getPath).distinct().count() != 1) {
            return raw.copy();
        }
        if (replacement != null) {
            try {
                Object proposed = replacement.invoke(unifier, id(raw.getItem()));
                if (proposed instanceof ResourceLocation key && !rules.excludedItems().contains(key)) {
                    var item = ForgeRegistries.ITEMS.getValue(key);
                    if (fits(raw, item) && forms.stream().anyMatch(tag -> item.getDefaultInstance().is(TagKey.create(Registries.ITEM, tag)))) {
                        return new ItemStack(item, raw.getCount());
                    }
                }
            } catch (ReflectiveOperationException failure) {
                replacement = null;
                LogUtils.getLogger().warn("Almost Unified lookup failed. Using explicit material priorities.", failure);
            }
        }
        for (var form : forms) {
            var target = preferred.computeIfAbsent(form, this::choose);
            if (fits(raw, target)) {
                return new ItemStack(target, raw.getCount());
            }
        }
        return raw.copy();
    }

    private Item choose(ResourceLocation form) {
        var members = ForgeRegistries.ITEMS.tags().getTag(TagKey.create(Registries.ITEM, form));
        return members.stream().filter(item -> rules.priority().contains(id(item).getNamespace()))
                .filter(item -> !rules.excludedItems().contains(id(item)) && !item.getDefaultInstance().hasTag())
                .min(Comparator.<Item>comparingInt(item -> rules.priority().indexOf(id(item).getNamespace()))
                        .thenComparing(item -> id(item).toString())).orElse(Items.AIR);
    }

    private static boolean fits(ItemStack raw, Item item) {
        return item != null && item != Items.AIR && !item.getDefaultInstance().isDamageableItem()
                && !item.getDefaultInstance().hasTag() && raw.getCount() <= item.getDefaultInstance().getMaxStackSize();
    }

    static ResourceLocation id(Item item) {
        return ForgeRegistries.ITEMS.getKey(item);
    }
}
