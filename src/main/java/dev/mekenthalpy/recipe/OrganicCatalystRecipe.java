package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record OrganicCatalystRecipe(Ingredient ingredient, Optional<Ingredient> substitutes,
                                    int harvestMultiplier, int byproductMultiplier, int energyMultiplier,
                                    int minimumChance, int useChance) implements Recipe<SingleRecipeInput> {
    public static final int UNIT = 10_000;
    public static final OrganicCatalystRecipe NEUTRAL =
            new OrganicCatalystRecipe(Ingredient.EMPTY, Optional.empty(), UNIT, UNIT, UNIT, 0, UNIT);
    private static final String ID = "organic_catalyst";
    private static final Codec<Integer> MULTIPLIER = Codec.intRange(1, 4 * UNIT);
    private static final Codec<Integer> CHANCE = Codec.intRange(0, UNIT);
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<OrganicCatalystRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);
    public static final MapCodec<OrganicCatalystRecipe> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(OrganicCatalystRecipe::ingredient),
            Ingredient.CODEC_NONEMPTY.optionalFieldOf("substitutes_for").forGetter(OrganicCatalystRecipe::substitutes),
            MULTIPLIER.optionalFieldOf("harvest_multiplier", UNIT).forGetter(OrganicCatalystRecipe::harvestMultiplier),
            MULTIPLIER.optionalFieldOf("byproduct_multiplier", UNIT).forGetter(OrganicCatalystRecipe::byproductMultiplier),
            MULTIPLIER.optionalFieldOf("energy_multiplier", UNIT).forGetter(OrganicCatalystRecipe::energyMultiplier),
            CHANCE.optionalFieldOf("minimum_chance", 0).forGetter(OrganicCatalystRecipe::minimumChance),
            CHANCE.fieldOf("use_chance").forGetter(OrganicCatalystRecipe::useChance)
    ).apply(builder, OrganicCatalystRecipe::new));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    public boolean canSubstituteFor(Ingredient required) {
        return substitutes.isPresent() && Arrays.stream(substitutes.orElseThrow().getItems()).anyMatch(required);
    }

    public int energyPerTick(int base) {
        return (int) Math.min(Integer.MAX_VALUE, Math.ceilDiv((long) base * energyMultiplier, UNIT));
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ingredient.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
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
    public RecipeType<?> getType() {
        return TYPE.get();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<OrganicCatalystRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, OrganicCatalystRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<OrganicCatalystRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, OrganicCatalystRecipe> streamCodec() {
            return STREAM;
        }
    }
}
