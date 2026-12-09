package dev.mekenthalpy.recipe;

import com.google.common.collect.MapMaker;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.crafting.Recipe;

/** Retain the exact pre-unification definitions only for machines looking up a paid recipe signature. */
public final class MaterialRecipeHistory {
    public static final String FIELD = "mekenthalpy:previous_material_fields";
    private static final Map<Recipe<?>, List<? extends Recipe<?>>> PREVIOUS = new MapMaker().weakKeys().makeMap();

    private MaterialRecipeHistory() {
    }

    @SuppressWarnings("unchecked")
    static <R extends Recipe<?>> List<R> previous(R current) {
        // A serializer records only recipes decoded by the same codec as the key.
        return (List<R>) PREVIOUS.getOrDefault(current, List.of());
    }

    static <R extends Recipe<?>> void carryOver(R before, R after) {
        var variants = previous(before);
        if (!variants.isEmpty()) PREVIOUS.put(after, variants);
    }

    static <R extends Recipe<?>> MapCodec<R> readWith(MapCodec<R> codec) {
        return codec.mapResult(new MapCodec.ResultFunction<>() {
            @Override
            public <T> DataResult<R> apply(DynamicOps<T> ops, MapLike<T> input, DataResult<R> result) {
                T patches = input.get(FIELD);
                if (patches == null) return result;
                return result.map(current -> {
                    var variants = ops.getStream(patches).result().stream().flatMap(stream -> stream.limit(2))
                            .flatMap(patch -> ops.getMap(patch).result().filter(map -> map.entries().findAny().isPresent()).stream())
                            .map(prior -> ops.createMap(input.entries().map(entry -> Pair.of(entry.getFirst(),
                                    Objects.requireNonNullElse(prior.get(entry.getFirst()), entry.getSecond())))))
                            .distinct().flatMap(data -> codec.codec().parse(ops, data).result().stream()).filter(prior -> !prior.equals(current)).toList();
                    if (!variants.isEmpty()) PREVIOUS.put(current, variants);
                    return current;
                });
            }

            @Override
            public <T> RecordBuilder<T> coApply(DynamicOps<T> ops, R input, RecordBuilder<T> output) {
                return output;
            }
        });
    }
}
