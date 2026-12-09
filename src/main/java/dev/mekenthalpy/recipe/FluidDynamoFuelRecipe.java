package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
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

public record FluidDynamoFuelRecipe(Kind generator, SizedFluidIngredient input, int burnTicks, int energyPerTick)
        implements Recipe<FluidDynamoFuelRecipe.Input> {
    public static final int TANK_CAPACITY = 8_000;
    private static final String ID = "fluid_dynamo_fuel";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<FluidDynamoFuelRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<FluidDynamoFuelRecipe> CODEC = RecordCodecBuilder.<FluidDynamoFuelRecipe>mapCodec(builder -> builder.group(
            StringRepresentable.fromEnum(Kind::values).fieldOf("generator").forGetter(FluidDynamoFuelRecipe::generator),
            SizedFluidIngredient.FLAT_CODEC.fieldOf("input").forGetter(FluidDynamoFuelRecipe::input),
            Codec.intRange(1, DynamoFuelRecipe.MAX_BURN_TICKS).fieldOf("burn_ticks").forGetter(FluidDynamoFuelRecipe::burnTicks),
            Codec.intRange(1, DynamoFuelRecipe.MAX_ENERGY_PER_TICK).fieldOf("energy_per_tick").forGetter(FluidDynamoFuelRecipe::energyPerTick)
    ).apply(builder, FluidDynamoFuelRecipe::new)).validate(recipe -> recipe.input().amount() <= TANK_CAPACITY
            ? DataResult.success(recipe) : DataResult.error(() -> "Fuel dose exceeds the dynamo's tank capacity"));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(Input batch, Level level) {
        return input.test(batch.fluid());
    }

    @Override
    public ItemStack assemble(Input batch, HolderLookup.Provider registries) {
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
        return new ItemStack(switch (generator) {
            case LAVA -> Variant.LAVA.block();
            case LIQUID -> Variant.LIQUID.block();
        });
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

    public enum Kind implements StringRepresentable {
        LAVA("lava"),
        LIQUID("liquid");

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public record Input(FluidStack fluid) implements RecipeInput {
        @Override
        public ItemStack getItem(int slot) {
            throw new IndexOutOfBoundsException(slot);
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public boolean isEmpty() {
            return fluid.isEmpty();
        }
    }

    private static final class Serializer implements RecipeSerializer<FluidDynamoFuelRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, FluidDynamoFuelRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<FluidDynamoFuelRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, FluidDynamoFuelRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
