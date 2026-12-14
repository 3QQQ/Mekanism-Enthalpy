package dev.mekenthalpy.api.mining;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side adapter for a mod that owns its own deposits, random rolls and depletion.
 * Register once during common setup with VeinSources.register, then opt in via a region's providers.
 * Implementations must never load chunks, generate deposits, or mutate world state during lookup.
 */
public interface VeinSource {
    ResourceLocation costId();

    default boolean available(ServerLevel level) {
        return true;
    }

    /** Return an actual column in the same square, or null for no known deposit. Exact by default. */
    @Nullable
    default BlockPos locate(ServerLevel level, BlockPos origin, int regionWidth) {
        return origin;
    }

    /** Always recheck the precise column, including before spending a paid cycle. */
    @Nullable Site lookup(ServerLevel level, BlockPos column);

    interface Site {
        ResourceLocation mineralId();

        /** Stable identity of the deposit(s) at this column, independent of the remaining balance. */
        String fingerprint();

        /** Zero is exhausted, -1 is infinite. */
        long remaining();

        /** Filterable ores. Each entry in outcomes is one complete possible delivery, including any byproducts.
         * Use immutable snapshots, never live inventory stacks. All outcomes must fit before a roll is made. */
        List<ItemStack> ores();
        List<List<ItemStack>> outcomes();

        /** One native attempt. Return null for a paid miss. Do not debit until commit. */
        @Nullable Draw draw();
    }

    interface Draw {
        /** One declared outcome. An empty list consumes a native attempt without an item. */
        List<ItemStack> delivery();

        /** Debit precisely the deposit that was rolled. Return false if it became unavailable. */
        boolean deplete();
    }
}
