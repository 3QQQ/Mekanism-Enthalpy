package dev.mekenthalpy.integration.thermal;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Supplier;
import mekanism.common.lib.MekanismSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

public final class BfrCacheStorage {
    public static final String NAME = "mekenthalpy_bfr_fusionreactor";
    private static final Logger LOGGER = LogUtils.getLogger();

    private BfrCacheStorage() {
    }

    public static <T extends MekanismSavedData> T open(Supplier<T> factory) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            throw new IllegalStateException("Better Fusion requires the active server's saved data");
        }
        return server.overworld().getDataStorage().computeIfAbsent(tag -> {
            var data = factory.get();
            data.load(tag);
            return data;
        }, () -> {
            var data = factory.get();
            importLegacy(server, data);
            return data;
        }, "mekanism_" + NAME);
    }

    private static void importLegacy(MinecraftServer server, MekanismSavedData data) {
        var path = server.getWorldPath(LevelResource.ROOT).resolve("data/mekanism_fusionreactor.dat");
        if (!Files.isRegularFile(path)) {
            return;
        }
        try {
            var saved = NbtIo.readCompressed(path.toFile()).getCompound("data");
            var recovered = betterFusionRecords(saved);
            var caches = recovered.getList("cache", Tag.TAG_COMPOUND);
            if (!caches.isEmpty()) {
                data.load(recovered);
                data.setDirty();
                LOGGER.info("Copied {} Better Fusion reactor caches into separate saved data", caches.size());
            }
        } catch (IOException error) {
            LOGGER.warn("Could not read Better Fusion reactor caches from {}", path, error);
        }
    }

    // Both upstream managers use the same original filename. The reactivity and laser fields identify BFR records.
    static CompoundTag betterFusionRecords(CompoundTag source) {
        var recovered = new ListTag();
        var records = source.getList("cache", Tag.TAG_COMPOUND);
        for (int index = 0; index < records.size(); index++) {
            var record = records.getCompound(index);
            if (record.hasUUID("inventoryID") && record.contains("current_reactivity", Tag.TAG_FLOAT)
                    && record.contains("laser_shoot_countdown", Tag.TAG_INT)) {
                recovered.add(record.copy());
            }
        }
        var filtered = new CompoundTag();
        filtered.put("cache", recovered);
        return filtered;
    }
}

