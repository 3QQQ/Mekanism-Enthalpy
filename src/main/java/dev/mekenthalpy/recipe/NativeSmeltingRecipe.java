package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import mekanism.api.recipes.basic.BasicSmeltingRecipe;
import mekanism.api.recipes.ingredients.ItemStackIngredient;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A Mekanism-native smelting recipe with an explicit processing cost. */
public final class NativeSmeltingRecipe extends BasicSmeltingRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register("native_smelting", Serializer::new);
    private static final MapCodec<NativeSmeltingRecipe> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            ItemStackIngredient.CODEC.fieldOf("input").forGetter(NativeSmeltingRecipe::getInput),
            ItemStack.STRICT_CODEC.fieldOf("output").forGetter(NativeSmeltingRecipe::getOutputRaw),
            Codec.intRange(1, 8).optionalFieldOf("energy_multiplier", 1).forGetter(NativeSmeltingRecipe::energyMultiplier),
            Codec.intRange(0, 10_000).optionalFieldOf("experience_hundredths", 0).forGetter(NativeSmeltingRecipe::experienceHundredths)
    ).apply(builder, NativeSmeltingRecipe::new));
    private final int energyMultiplier;
    private final int experienceHundredths;

    private NativeSmeltingRecipe(ItemStackIngredient input, ItemStack output, int energyMultiplier, int experienceHundredths) {
        super(input, output);
        this.energyMultiplier = energyMultiplier;
        this.experienceHundredths = experienceHundredths;
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    public int energyMultiplier() {
        return energyMultiplier;
    }

    public int experienceHundredths() {
        return experienceHundredths;
    }

    @Override
    public RecipeSerializer<BasicSmeltingRecipe> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<BasicSmeltingRecipe> {
        private static final MapCodec<BasicSmeltingRecipe> BASIC_CODEC =
                CODEC.xmap(recipe -> recipe, recipe -> (NativeSmeltingRecipe) recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, BasicSmeltingRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(BASIC_CODEC.codec());

        @Override
        public MapCodec<BasicSmeltingRecipe> codec() {
            return BASIC_CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, BasicSmeltingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
