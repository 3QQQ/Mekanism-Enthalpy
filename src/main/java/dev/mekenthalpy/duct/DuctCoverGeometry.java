package dev.mekenthalpy.duct;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Shared rendering and selection bounds in model pixels. */
public final class DuctCoverGeometry {
    private static final List<AABB>[][] BOXES = create();

    @SuppressWarnings("unchecked")
    private static List<AABB>[][] create() {
        var result = (List<AABB>[][]) new List<?>[6][2];
        for (var side : Direction.values()) {
            result[side.ordinal()][0] = List.of(box(side, 0, 0, 16, 16));
            result[side.ordinal()][1] = List.of(box(side, 0, 0, 16, 3), box(side, 0, 13, 16, 16),
                  box(side, 0, 3, 3, 13), box(side, 13, 3, 16, 13));
        }
        return result;
    }

    private static AABB box(Direction face, double u0, double v0, double u1, double v1) {
        double depth = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 15 : 0;
        return switch (face.getAxis()) {
            case X -> new AABB(depth, v0, u0, depth + 1, v1, u1);
            case Y -> new AABB(u0, depth, v0, u1, depth + 1, v1);
            case Z -> new AABB(u0, v0, depth, u1, v1, depth + 1);
        };
    }

    /** Coordinates are in model pixels (0-16). */
    public static List<AABB> boxes(Direction face, boolean opening) {
        return BOXES[face.ordinal()][opening ? 1 : 0];
    }

    private DuctCoverGeometry() {}
}
