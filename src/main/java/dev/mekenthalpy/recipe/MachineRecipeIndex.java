package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

/** Indexes the active recipe manager and keeps signatures stable across a save or tier change. */
public final class MachineRecipeIndex<I extends RecipeInput, R extends Recipe<I>> {
    // A fallback can finish paid work after a provider is installed, while new work uses the provider's recipe.
    static final Codec<Boolean> RESUME_ONLY = Codec.withAlternative(Codec.BOOL,
            ResourceLocation.CODEC.fieldOf("if_item_exists").codec(), BuiltInRegistries.ITEM::containsKey);

    private final Function<RecipeManager, List<RecipeHolder<R>>> source;
    private final Codec<R> codec;
    private RecipeManager indexedManager;
    private List<Entry<R>> recipes = List.of();

    public MachineRecipeIndex(Supplier<RecipeType<R>> type, Codec<R> codec) {
        this(manager -> manager.getAllRecipesFor(type.get()).stream().sorted(Comparator.comparing(RecipeHolder::id)).toList(), codec);
    }

    public MachineRecipeIndex(Function<RecipeManager, List<RecipeHolder<R>>> source, Codec<R> codec) {
        this.source = source;
        this.codec = codec;
    }

    public List<Entry<R>> entries(ServerLevel level) {
        RecipeManager manager = level.getRecipeManager();
        if (indexedManager != manager) {
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            recipes = source.apply(manager).stream()
                    .map(holder -> {
                        var previous = new ArrayList<Entry<R>>();
                        for (R prior : MaterialRecipeHistory.previous(holder.value())) {
                            previous.add(new Entry<>(new RecipeHolder<>(holder.id(), prior),
                                    codec.encodeStart(ops, prior).getOrThrow().toString(), List.of(), true));
                        }
                        return new Entry<>(holder, codec.encodeStart(ops, holder.value()).getOrThrow().toString(), List.copyOf(previous), false);
                    })
                    .toList();
            indexedManager = manager;
        }
        return recipes;
    }

    public record Entry<R extends Recipe<?>>(RecipeHolder<R> holder, String signature, List<Entry<R>> previous, boolean historical) {
        public Entry(RecipeHolder<R> holder, String signature) {
            this(holder, signature, List.of(), false);
        }

        @Nullable
        public Entry<R> paid(String saved) {
            if (signature.equals(saved)) return this;
            for (var prior : previous) if (prior.signature.equals(saved)) return prior;
            return null;
        }
    }
}
