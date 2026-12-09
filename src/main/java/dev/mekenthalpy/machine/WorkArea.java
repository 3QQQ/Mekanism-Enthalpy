package dev.mekenthalpy.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Inclusive block coordinates used by both processing and the engineer's preview. */
public record WorkArea(BlockPos min, BlockPos max) {
    public static WorkArea around(BlockPos center, int horizontal, int below, int above) {
        return new WorkArea(center.offset(-horizontal, -below, -horizontal), center.offset(horizontal, above, horizontal));
    }

    public Iterable<BlockPos> blocks() {
        return BlockPos.betweenClosed(min, max);
    }

    public AABB bounds() {
        return new AABB(Vec3.atLowerCornerOf(min), Vec3.atLowerCornerOf(max.offset(1, 1, 1)));
    }
}
