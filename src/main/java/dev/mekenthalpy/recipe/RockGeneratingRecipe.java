package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.EnvironmentalGeneratorBlocks;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record RockGeneratingRecipe(Holder<Block> adjacent, Optional<Holder<Block>> below, ItemStack result, int ticks, int priority)
        implements Recipe<RockGeneratingRecipe.Environment> {
    private static final String ID = "rock_generating";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<RockGeneratingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<RockGeneratingRecipe> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            BuiltInRegistries.BLOCK.holderByNameCodec().fieldOf("adjacent").forGetter(RockGeneratingRecipe::adjacent),
            BuiltInRegistries.BLOCK.holderByNameCodec().optionalFieldOf("below").forGetter(RockGeneratingRecipe::below),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(RockGeneratingRecipe::result),
            Codec.intRange(5, 72_000).optionalFieldOf("ticks", 20).forGetter(RockGeneratingRecipe::ticks),
            Codec.intRange(-1_000, 1_000).optionalFieldOf("priority", 0).forGetter(RockGeneratingRecipe::priority)
    ).apply(builder, RockGeneratingRecipe::new));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(Environment input, Level world) {
        return (below.isEmpty() || input.floor().is(below.orElseThrow()))
                && input.coolants().stream().anyMatch(state -> state.is(adjacent));
    }

    @Override
    public ItemStack assemble(Environment input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(EnvironmentalGeneratorBlocks.Variant.ROCK.block());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean isIncomplete() {
        return false;
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE.get();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    public record Environment(List<BlockState> coolants, BlockState floor) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            throw new IndexOutOfBoundsException(index);
        }

        @Override
        public int size() {
            return 0;
        }
    }

    private static final class Serializer implements RecipeSerializer<RockGeneratingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, RockGeneratingRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<RockGeneratingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, RockGeneratingRecipe> streamCodec() {
            return STREAM;
        }
    }
}
