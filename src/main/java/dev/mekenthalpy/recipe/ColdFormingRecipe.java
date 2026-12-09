package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.ColdFormerBlocks;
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
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record ColdFormingRecipe(SizedFluidIngredient liquid, Optional<Ingredient> mold, ItemStack output, int ticks, int energyPerTick,
                                boolean consumeMold)
        implements Recipe<ColdFormingRecipe.Input> {
    public static final int TANK_CAPACITY = 8_000;
    private static final String ID = "cold_forming";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<ColdFormingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<ColdFormingRecipe> CODEC = RecordCodecBuilder.<ColdFormingRecipe>mapCodec(builder -> builder.group(
            SizedFluidIngredient.FLAT_CODEC.fieldOf("liquid").forGetter(ColdFormingRecipe::liquid),
            Ingredient.CODEC_NONEMPTY.optionalFieldOf("mold").forGetter(ColdFormingRecipe::mold),
            ItemStack.STRICT_CODEC.fieldOf("output").forGetter(ColdFormingRecipe::output),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(ColdFormingRecipe::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(ColdFormingRecipe::energyPerTick),
            Codec.BOOL.optionalFieldOf("consume_mold", false).forGetter(ColdFormingRecipe::consumeMold)
    ).apply(builder, ColdFormingRecipe::new)).validate(recipe -> {
        if (recipe.liquid().amount() > TANK_CAPACITY) {
            return DataResult.error(() -> "Cold forming feed exceeds a single machine's tank capacity");
        }
        return recipe.consumeMold() && recipe.mold().isEmpty()
                ? DataResult.error(() -> "A consumable mold requires a mold ingredient") : DataResult.success(recipe);
    });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(Input batch, Level level) {
        return matchesMold(batch.mold()) && liquid.test(batch.liquid());
    }

    public boolean matchesMold(ItemStack stack) {
        return mold.map(ingredient -> ingredient.test(stack)).orElseGet(stack::isEmpty);
    }

    @Override
    public ItemStack assemble(Input batch, HolderLookup.Provider registries) {
        return output.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return output.copy();
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(ColdFormerBlocks.BLOCK.get());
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

    public record Input(ItemStack mold, FluidStack liquid) implements RecipeInput {
        @Override
        public boolean isEmpty() {
            return liquid.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            if (slot != 0) {
                throw new IndexOutOfBoundsException(slot);
            }
            return mold;
        }

        @Override
        public int size() {
            return 1;
        }
    }

    private static final class Serializer implements RecipeSerializer<ColdFormingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, ColdFormingRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<ColdFormingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ColdFormingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
