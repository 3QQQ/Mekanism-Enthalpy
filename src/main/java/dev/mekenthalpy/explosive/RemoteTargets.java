package dev.mekenthalpy.explosive;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record RemoteTargets(List<GlobalPos> locations) {
    static final int CAPACITY = 16;
    static final RemoteTargets EMPTY = new RemoteTargets(List.of());
    public static final Codec<RemoteTargets> CODEC = GlobalPos.CODEC.listOf().validate(positions ->
            positions.size() <= CAPACITY ? DataResult.success(positions) : DataResult.error(() -> "A detonator can hold up to 16 targets"))
            .xmap(RemoteTargets::new, RemoteTargets::locations);
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteTargets> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public RemoteTargets {
        locations = List.copyOf(locations);
    }
}
