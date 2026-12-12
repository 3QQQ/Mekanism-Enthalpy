package dev.mekenthalpy.client;

import cofh.lib.client.sounds.ConditionalSoundInstance;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.registries.ForgeRegistries;

public final class ThermalFactorySounds {
    private static final Map<RedstoneFactoryTile, WeakReference<ConditionalSoundInstance>> PLAYING = new WeakHashMap<>();
    private static final Map<RedstoneFactoryBlock.Process, ResourceLocation> SOUND_IDS =
            new java.util.EnumMap<>(RedstoneFactoryBlock.Process.class);

    private ThermalFactorySounds() {
    }

    public static void play(RedstoneFactoryTile tile) {
        var existing = PLAYING.get(tile);
        var instance = existing == null ? null : existing.get();
        if (instance != null && !instance.isStopped()) {
            return;
        }
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(SOUND_IDS.computeIfAbsent(tile.variant().process(), process -> soundId(process == RedstoneFactoryBlock.Process.WET_SIEVING ? "centrifuge" : process.machine())));
        if (sound != null) {
            var loop = new ConditionalSoundInstance(sound, SoundSource.AMBIENT, tile, () ->
                    !tile.isRemoved() && tile.getBlockState().getValue(BlockStateProperties.LIT)
                            && !tile.getBlockState().getValue(RedstoneFactoryBlock.MUFFLED));
            PLAYING.put(tile, new WeakReference<>(loop));
            Minecraft.getInstance().getSoundManager().play(loop);
        }
    }

    private static ResourceLocation soundId(String machine) {
        return new ResourceLocation("thermal", "block.machine_" + machine);
    }
}
