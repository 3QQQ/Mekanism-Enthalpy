package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.WetSieveBlocks;
import net.minecraft.core.HolderLookup;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record WetSievingRecipe(SizedIngredient input, SizedFluidIngredient liquid, int minimumLiquid,
                               ItemStack fine, ItemStack coarse, int ticks, int energyPerTick)
        implements Recipe<WetSievingRecipe.Input> {
    public static final int TANK_CAPACITY = 8_000;
    private static final String ID = "wet_sieving";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<WetSievingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<WetSievingRecipe> CODEC = RecordCodecBuilder.<WetSievingRecipe>mapCodec(builder -> builder.group(
            SizedIngredient.FLAT_CODEC.fieldOf("input").forGetter(WetSievingRecipe::input),
            SizedFluidIngredient.FLAT_CODEC.fieldOf("liquid").forGetter(WetSievingRecipe::liquid),
            Codec.intRange(1, TANK_CAPACITY).fieldOf("minimum_liquid").forGetter(WetSievingRecipe::minimumLiquid),
            ItemStack.STRICT_CODEC.fieldOf("fine").forGetter(WetSievingRecipe::fine),
            ItemStack.STRICT_CODEC.fieldOf("coarse").forGetter(WetSievingRecipe::coarse),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(WetSievingRecipe::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(WetSievingRecipe::energyPerTick)
    ).apply(builder, WetSievingRecipe::new)).validate(recipe -> {
        if (recipe.input().count() > 64 || recipe.liquid().amount() > TANK_CAPACITY
                || recipe.minimumLiquid() > recipe.liquid().amount()) {
            return DataResult.error(() -> "Wet sieving inputs or minimum liquid exceed the machine or batch limits");
        }
        return DataResult.success(recipe);
    });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    public boolean matches(Input batch, int liquidNeeded) {
        return input.test(batch.material()) && batch.liquid().getAmount() >= liquidNeeded && liquid.ingredient().test(batch.liquid());
    }

    @Override
    public boolean matches(Input batch, Level level) {
        return matches(batch, liquid.amount());
    }

    @Override
    public ItemStack assemble(Input batch, HolderLookup.Provider registries) {
        return fine.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return fine.copy();
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(WetSieveBlocks.BLOCK.get());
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

    public record Input(ItemStack material, FluidStack liquid) implements RecipeInput {
        @Override
        public ItemStack getItem(int slot) {
            if (slot != 0) {
                throw new IndexOutOfBoundsException(slot);
            }
            return material;
        }

        @Override
        public int size() {
            return 1;
        }
    }

    private static final class Serializer implements RecipeSerializer<WetSievingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, WetSievingRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<WetSievingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, WetSievingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
