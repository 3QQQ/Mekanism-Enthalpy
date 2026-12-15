package dev.mekenthalpy.integration.mysticalagriculture;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Query the crop itself so that addon crops can supply different namespaces and nonstandard essence names. */
public final class MysticalCropAccess {
    @Nullable
    private static final Binding API = bind();

    private MysticalCropAccess() {}

    private record Binding(Class<?> provider, Method crop, Method seeds, Method essence, Method enabled) {}

    @Nullable
    private static Binding bind() {
        if (!ModList.get().isLoaded("mysticalagriculture")) return null;
        try {
            var provider = Class.forName("com.blakebr0.mysticalagriculture.api.crop.ICropProvider");
            var crop = provider.getMethod("getCrop");
            var type = crop.getReturnType();
            return new Binding(provider, crop, type.getMethod("getSeedsItem"), type.getMethod("getEssenceItem"),
                    type.getMethod("isEnabled"));
        } catch (ReflectiveOperationException | LinkageError ex) {
            LogUtils.getLogger().warn("Cannot resolve Mystical Agriculture crop API", ex);
            return null;
        }
    }

    public static boolean isProvider(Object value) {
        return API != null && API.provider.isInstance(value);
    }

    @Nullable
    public static Item harvest(Object provider, Item seed) {
        if (!isProvider(provider)) return null;
        try {
            var crop = API.crop.invoke(provider);
            if (crop != null && Boolean.TRUE.equals(API.enabled.invoke(crop)) && API.seeds.invoke(crop) == seed
                    && API.essence.invoke(crop) instanceof Item item && item != seed) {
                return item;
            }
        } catch (ReflectiveOperationException | LinkageError ex) {
            LogUtils.getLogger().warn("Cannot resolve essence for {}", seed, ex);
        }
        return null;
    }
}
