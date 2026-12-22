package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.FractionatorBlocks;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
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

public record FractionatingRecipe(SizedFluidIngredient feed, FluidStack light, FluidStack heavy, int ticks, int energyPerTick,
                                  Optional<Residue> residue, int experienceHundredths, int refluxAmount)
        implements Recipe<FractionatingRecipe.Input> {
    public static final int TANK_CAPACITY = 16_000;
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<FractionatingRecipe>> TYPE =
            TYPES.register("fractionating", () -> RecipeType.simple(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "fractionating")));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register("fractionating", Serializer::new);

    private static final MapCodec<FractionatingRecipe> FIELDS = RecordCodecBuilder.mapCodec(builder -> builder.group(
            SizedFluidIngredient.FLAT_CODEC.fieldOf("input").forGetter(FractionatingRecipe::feed),
            FluidStack.CODEC.fieldOf("light").forGetter(FractionatingRecipe::light),
            FluidStack.CODEC.optionalFieldOf("heavy", FluidStack.EMPTY).forGetter(FractionatingRecipe::heavy),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(FractionatingRecipe::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(FractionatingRecipe::energyPerTick),
            Residue.CODEC.optionalFieldOf("residue").forGetter(FractionatingRecipe::residue),
            Codec.intRange(0, 10_000).optionalFieldOf("experience_hundredths", 0).forGetter(FractionatingRecipe::experienceHundredths),
            Codec.intRange(0, TANK_CAPACITY).optionalFieldOf("reflux_mb", 0).forGetter(FractionatingRecipe::refluxAmount)
    ).apply(builder, FractionatingRecipe::new));
    public static final MapCodec<FractionatingRecipe> CODEC = FIELDS.validate(FractionatingRecipe::validate);
    // Experience is awarded at commit, so enabling or adjusting it must not invalidate the saved sample.
    public static final Codec<FractionatingRecipe> PROCESSING_SIGNATURE =
            CODEC.codec().xmap(Function.identity(), recipe -> new FractionatingRecipe(recipe.feed, recipe.light, recipe.heavy,
                    recipe.ticks, recipe.energyPerTick, recipe.residue, 0, 0));

    public FluidStack lightFraction(int extra) {
        return extra == 0 ? light : light.copyWithAmount(light.getAmount() + extra);
    }

    public FluidStack heavyFraction(int extra) {
        int left = Math.min(heavy.getAmount(), feed.amount() - light.getAmount() - extra);
        return left <= 0 ? FluidStack.EMPTY : heavy.copyWithAmount(left);
    }

    private static DataResult<FractionatingRecipe> validate(FractionatingRecipe recipe) {
        if (recipe.refluxAmount > recipe.feed.amount() - recipe.light.getAmount()) {
            return DataResult.error(() -> "Reflux cannot exceed the feed volume");
        }
        if (recipe.feed.amount() > TANK_CAPACITY) {
            return DataResult.error(() -> "Fractionating feed exceeds a line's tank capacity");
        }
        if (recipe.light.isEmpty() || !recipe.heavy.isEmpty() && FluidStack.isSameFluidSameComponents(recipe.light, recipe.heavy)) {
            return DataResult.error(() -> "Fractionating requires a primary fluid and a distinct secondary fluid when present");
        }
        if ((long) recipe.light.getAmount() + recipe.heavy.getAmount() > recipe.feed.amount()) {
            return DataResult.error(() -> "Fractionating output volume exceeds input volume");
        }
        return DataResult.success(recipe);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(Input input, Level level) {
        return feed.test(input.fluid());
    }

    @Override
    public ItemStack assemble(Input input, HolderLookup.Provider registries) {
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
        return new ItemStack(FractionatorBlocks.Variant.MACHINE.block().asItem());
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

    public record Input(FluidStack fluid) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            throw new IndexOutOfBoundsException(index);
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

    public record Residue(ItemStack result, int chance) {
        private static final Codec<Residue> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(Residue::result),
                Codec.intRange(0, 10_000).fieldOf("chance_per_10000").forGetter(Residue::chance)
        ).apply(builder, Residue::new));
    }

    private static final class Serializer implements RecipeSerializer<FractionatingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, FractionatingRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<FractionatingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, FractionatingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
