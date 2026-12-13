package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.RockMelterBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record RockMeltingRecipe(SizedIngredient input, FluidStack output, int ticks, int energyPerTick,
                                long minimumEnergy, int heatRetentionTicks) implements Recipe<SingleRecipeInput> {
    public static final int TANK_CAPACITY = 8_000;
    public static final int MAX_TICKS = 72_000;
    private static final String ID = "rock_melting";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<RockMeltingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<RockMeltingRecipe> CODEC = RecordCodecBuilder.<RockMeltingRecipe>mapCodec(builder -> builder.group(
            SizedIngredient.FLAT_CODEC.fieldOf("input").forGetter(RockMeltingRecipe::input),
            FluidStack.CODEC.fieldOf("output").forGetter(RockMeltingRecipe::output),
            Codec.intRange(1, MAX_TICKS).fieldOf("ticks").forGetter(RockMeltingRecipe::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(RockMeltingRecipe::energyPerTick),
            Codec.LONG.fieldOf("minimum_batch_energy").forGetter(RockMeltingRecipe::minimumEnergy),
            Codec.intRange(0, MAX_TICKS).optionalFieldOf("heat_retention_ticks", 0).forGetter(RockMeltingRecipe::heatRetentionTicks)
    ).apply(builder, RockMeltingRecipe::new)).validate(recipe -> {
        if (recipe.input.count() > 64 || recipe.output.isEmpty() || recipe.output.getAmount() > TANK_CAPACITY) {
            return DataResult.error(() -> "Rock melting input or output exceeds slot or tank limits");
        }
        if (recipe.minimumEnergy < 1 || recipe.minimumEnergy > MAX_TICKS * 1_000_000_000L) {
            return DataResult.error(() -> "Rock melting minimum_batch_energy is outside the supported range");
        }
        return DataResult.success(recipe);
    });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(SingleRecipeInput inventory, Level level) {
        return input.test(inventory.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput inventory, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(RockMelterBlocks.BLOCK.get().asItem());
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
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE.get();
    }

    private static final class Serializer implements RecipeSerializer<RockMeltingRecipe> {
        private static final MapCodec<RockMeltingRecipe> SAVED_INPUTS_CODEC = MaterialRecipeHistory.readWith(CODEC);
        private static final StreamCodec<RegistryFriendlyByteBuf, RockMeltingRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<RockMeltingRecipe> codec() {
            return SAVED_INPUTS_CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, RockMeltingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
