package dev.mekenthalpy.integration.mekanism;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Supplier;
import mekanism.api.SerializationConstants;
import mekanism.common.lib.MekanismSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

public final class BetterFusionStorage {
    public static final String CACHE_NAME = "mekenthalpy_bfr_fusionreactor";
    private static final Logger LOGGER = LogUtils.getLogger();

    private BetterFusionStorage() {
    }

    public static MekanismSavedData open(Supplier<MekanismSavedData> factory) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new IllegalStateException("Better Fusion storage requires an active server");
        return MekanismSavedData.createSavedData(server.overworld().getDataStorage(), new SavedData.Factory<>(
                () -> importLegacy(server, factory.get()), (tag, registries) -> {
                    var handler = factory.get();
                    handler.load(tag, registries);
                    return handler;
                }), CACHE_NAME);
    }

    private static MekanismSavedData importLegacy(MinecraftServer server, MekanismSavedData handler) {
        // Both upstream managers used this filename. Only BFR's records contain its reactivity fields.
        var legacy = server.getWorldPath(LevelResource.ROOT).resolve("data/mekanism_fusionreactor.dat");
        if (!Files.isRegularFile(legacy)) return handler;
        try {
            var root = NbtIo.readCompressed(legacy, NbtAccounter.unlimitedHeap()).getCompound("data");
            var records = root.getList(SerializationConstants.CACHE, Tag.TAG_COMPOUND);
            var recovered = new ListTag();
            for (int i = 0; i < records.size(); i++) {
                var record = records.getCompound(i);
                if (record.hasUUID(SerializationConstants.INVENTORY_ID) && record.contains("current_reactivity", Tag.TAG_FLOAT)
                        && record.contains("laser_shoot_countdown", Tag.TAG_INT)) recovered.add(record);
            }
            if (!recovered.isEmpty()) {
                var restored = new CompoundTag();
                restored.put(SerializationConstants.CACHE, recovered);
                handler.load(restored, server.registryAccess());
                handler.setDirty();
                LOGGER.info("Imported {} Better Fusion reactor caches into their own saved data", recovered.size());
            }
        } catch (IOException error) {
            LOGGER.warn("Could not read legacy Better Fusion reactor caches from {}", legacy, error);
        }
        return handler;
    }
}
