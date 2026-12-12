package dev.mekenthalpy.integration.thermal.adaptive;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

public final class ProcessingReload {
    private static volatile Source pending;
    private static boolean retry;
    private static volatile ProcessingRules active = ProcessingRules.DISABLED;
    private static volatile List<Recipe<?>> generated = List.of();

    private ProcessingReload() {}

    public static int operationsLimit() {
        return active.maxOperations();
    }

    public static List<Recipe<?>> generated() {
        return generated;
    }

    public static void onReload(AddReloadListenerEvent event) {
        var manager = event.getServerResources().getRecipeManager();
        event.addListener((ResourceManagerReloadListener) resources -> {
            try {
                pending = new Source(manager, ProcessingRules.load(resources));
            } catch (RuntimeException | java.io.IOException failure) {
                // The new native recipe manager is still valid. Keep the last good set of limits and switches.
                pending = new Source(manager, active);
                LogUtils.getLogger().warn("Ignoring invalid mekenthalpy/processing_rules.json. Retaining the last valid settings.", failure);
            }
        });
    }

    public static void onTags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD || pending == null) {
            return;
        }
        var source = pending;
        pending = null;
        var manager = source.manager();
        // getRecipes() uses a set. Iterating IDs preserves the stock order within every recipe type.
        var originals = new ArrayList<Recipe<?>>();
        manager.getRecipeIds().forEach(id -> manager.byKey(id).ifPresent(originals::add));
        var rules = source.rules();
        try {
            var plans = new AdaptiveCatalog(rules, event.getRegistryAccess(), originals);
            var additions = plans.derive();
            if (!additions.isEmpty() || plans.normalized() > 0) {
                var updated = new ArrayList<Recipe<?>>(originals.size() + additions.size());
                updated.addAll(originals);
                updated.addAll(additions);
                manager.replaceRecipes(updated);
            }
            retry = plans.deferred() > 0;
            active = rules;
            generated = List.copyOf(additions);
            LogUtils.getLogger().info("MKE adaptive recipes added {} entries before Thermal refresh. {}",
                    additions.size(), plans.summary());
        } catch (RuntimeException failure) {
            generated = List.of();
            LogUtils.getLogger().error("Unable to derive adaptive recipes. Keeping the original recipe set.", failure);
        }
    }

    public static void onStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        // Mantle resolves tags with multiple valid fluids via its server config. On the first load the
        // config may not yet exist during tag binding. Only fill the remaining gaps before players join.
        if (!retry || generated.size() >= active.maxRecipes()) {
            return;
        }
        retry = false;
        var server = event.getServer();
        var manager = server.getRecipeManager();
        var current = new ArrayList<Recipe<?>>();
        manager.getRecipeIds().forEach(id -> manager.byKey(id).ifPresent(current::add));
        try {
            var catalog = new AdaptiveCatalog(active, server.registryAccess(), current);
            var extra = catalog.retryMetals().stream().limit(active.maxRecipes() - generated.size()).toList();
            if (!extra.isEmpty()) {
                current.addAll(extra);
                manager.replaceRecipes(current);
                var all = new ArrayList<>(generated);
                all.addAll(extra);
                generated = List.copyOf(all);
                cofh.thermal.lib.util.ThermalRecipeManagers.instance().refreshServer();
            }
            LogUtils.getLogger().info("MKE completed deferred Tinkers outputs. Added {} recipes, unresolved {}", extra.size(), catalog.deferred());
        } catch (RuntimeException failure) {
            LogUtils.getLogger().warn("Failed to finish deferred Tinkers recipes", failure);
        }
    }

    public static void onStop(ServerStoppedEvent event) {
        retry = false;
        pending = null;
        active = ProcessingRules.DISABLED;
        generated = List.of();
    }

    private record Source(RecipeManager manager, ProcessingRules rules) {}
}
