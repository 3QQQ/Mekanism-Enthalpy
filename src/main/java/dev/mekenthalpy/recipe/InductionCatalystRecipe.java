package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.Function;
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
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record InductionCatalystRecipe(Ingredient ingredient, int primary, int secondary, int energy,
                                      int minimumChance, int useChance, boolean dryMilling) implements Recipe<MetalReclaimingRecipe.Input> {
    private static final String ID = "induction_catalyst";
    private static final String MILLING_ID = "dry_milling_catalyst";
    private static final int CERTAIN = MachineUpgrades.MAX_CHANCE;
    private static final Codec<Integer> MULTIPLIER = Codec.intRange(1, 4 * CERTAIN);
    private static final Codec<Integer> PROBABILITY = Codec.intRange(0, CERTAIN);
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<InductionCatalystRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    public static final DeferredHolder<RecipeType<?>, RecipeType<InductionCatalystRecipe>> MILLING_TYPE =
            TYPES.register(MILLING_ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, MILLING_ID)));

    public static final MapCodec<InductionCatalystRecipe> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(InductionCatalystRecipe::ingredient),
            MULTIPLIER.optionalFieldOf("primary_multiplier", CERTAIN).forGetter(InductionCatalystRecipe::primary),
            MULTIPLIER.optionalFieldOf("secondary_multiplier", CERTAIN).forGetter(InductionCatalystRecipe::secondary),
            MULTIPLIER.optionalFieldOf("energy_multiplier", CERTAIN).forGetter(InductionCatalystRecipe::energy),
            PROBABILITY.optionalFieldOf("minimum_chance", 0).forGetter(InductionCatalystRecipe::minimumChance),
            PROBABILITY.fieldOf("use_chance").forGetter(InductionCatalystRecipe::useChance)
    ).apply(builder, (ingredient, primary, secondary, energy, minimum, used) ->
            new InductionCatalystRecipe(ingredient, primary, secondary, energy, minimum, used, false)));
    private static final MapCodec<InductionCatalystRecipe> MILLING_CODEC = CODEC.xmap(
            catalyst -> new InductionCatalystRecipe(catalyst.ingredient, catalyst.primary, catalyst.secondary, catalyst.energy,
                    catalyst.minimumChance, catalyst.useChance, true), Function.identity());
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, () -> new Serializer(CODEC));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> MILLING_SERIALIZER =
            SERIALIZERS.register(MILLING_ID, () -> new Serializer(MILLING_CODEC));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(MetalReclaimingRecipe.Input input, Level level) {
        return ingredient.test(input.flux());
    }

    @Override
    public ItemStack assemble(MetalReclaimingRecipe.Input input, HolderLookup.Provider registries) {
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
    public RecipeSerializer<?> getSerializer() {
        return (dryMilling ? MILLING_SERIALIZER : SERIALIZER).get();
    }

    @Override
    public RecipeType<?> getType() {
        return (dryMilling ? MILLING_TYPE : TYPE).get();
    }

    private static final class Serializer implements RecipeSerializer<InductionCatalystRecipe> {
        private final MapCodec<InductionCatalystRecipe> codec;
        private final StreamCodec<RegistryFriendlyByteBuf, InductionCatalystRecipe> stream;

        private Serializer(MapCodec<InductionCatalystRecipe> codec) {
            this.codec = codec;
            stream = ByteBufCodecs.fromCodecWithRegistries(codec.codec());
        }

        @Override
        public MapCodec<InductionCatalystRecipe> codec() {
            return codec;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, InductionCatalystRecipe> streamCodec() {
            return stream;
        }
    }
}
