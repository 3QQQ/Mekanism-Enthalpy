package dev.mekenthalpy.miner;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Server-side protection hook. Cancelling rejects a survey or pauses mining without loading the target chunk. */
public final class VeinAccessEvent extends Event implements ICancellableEvent {
    private final ServerLevel level;
    private final BlockPos target;
    private final UUID owner;
    private final boolean remote;

    public VeinAccessEvent(ServerLevel level, BlockPos target, UUID owner, boolean remote) {
        this.level = level;
        this.target = target.immutable();
        this.owner = owner;
        this.remote = remote;
    }

    public ServerLevel level() { return level; }
    public BlockPos target() { return target; }
    public UUID owner() { return owner; }
    public boolean remote() { return remote; }
}
