package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.util.Locale;
import java.util.Optional;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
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

/** Paired fuels and process fluids. All ratios use 10,000 units for a factor of one. */
public record ElementalRecipe(Kind kind, SizedFluidIngredient fluid, Optional<SizedIngredient> reactant, int ticks,
                              int rate, boolean elemental, int power, int energy, int primary, int secondary, int chance,
                              int heatShare, int joulesPerDose, int heatCost, int assistedChance)
        implements Recipe<ElementalRecipe.Input> {
    public static final int SCALE = 10_000;
    public static final int CAPACITY = 8_000;
    private static final String ID = "elemental";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<ElementalRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    private static final Codec<Integer> FACTOR = Codec.intRange(SCALE, 4 * SCALE);
    public static final MapCodec<ElementalRecipe> CODEC = RecordCodecBuilder.<ElementalRecipe>mapCodec(b -> b.group(
            StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(ElementalRecipe::kind),
            SizedFluidIngredient.FLAT_CODEC.fieldOf("fluid").forGetter(ElementalRecipe::fluid),
            SizedIngredient.FLAT_CODEC.optionalFieldOf("reactant").forGetter(ElementalRecipe::reactant),
            Codec.intRange(1, DynamoFuelRecipe.MAX_BURN_TICKS).optionalFieldOf("burn_ticks", 1).forGetter(ElementalRecipe::ticks),
            Codec.intRange(1, DynamoFuelRecipe.MAX_ENERGY_PER_TICK).optionalFieldOf("energy_per_tick", 1).forGetter(ElementalRecipe::rate),
            Codec.BOOL.optionalFieldOf("elemental", false).forGetter(ElementalRecipe::elemental),
            Codec.intRange(SCALE, 5 * SCALE).optionalFieldOf("power_multiplier", SCALE).forGetter(ElementalRecipe::power),
            FACTOR.optionalFieldOf("energy_multiplier", SCALE).forGetter(ElementalRecipe::energy),
            FACTOR.optionalFieldOf("primary_multiplier", SCALE).forGetter(ElementalRecipe::primary),
            FACTOR.optionalFieldOf("secondary_multiplier", SCALE).forGetter(ElementalRecipe::secondary),
            Codec.intRange(0, SCALE).optionalFieldOf("chance_per_10000", 0).forGetter(ElementalRecipe::chance),
            Codec.intRange(0, 7500).optionalFieldOf("heat_share", 0).forGetter(ElementalRecipe::heatShare),
            Codec.intRange(1, 100_000_000).optionalFieldOf("joules_per_dose", 1).forGetter(ElementalRecipe::joulesPerDose),
            Codec.intRange(0, 100_000).optionalFieldOf("heat_cost", 0).forGetter(ElementalRecipe::heatCost),
            Codec.intRange(0, SCALE).optionalFieldOf("assisted_chance", 0).forGetter(ElementalRecipe::assistedChance)
    ).apply(b, ElementalRecipe::new)).validate(ElementalRecipe::validate);

    private static DataResult<ElementalRecipe> validate(ElementalRecipe recipe) {
        if (recipe.fluid.amount() > CAPACITY || recipe.reactant.map(SizedIngredient::count).orElse(0) > 64) {
            return DataResult.error(() -> "Elemental dose exceeds machine capacity");
        }
        boolean reaction = recipe.kind == Kind.REACTION;
        if (!reaction && recipe.heatShare != 0 || recipe.kind != Kind.MEDIATION && (recipe.heatCost != 0 || recipe.assistedChance != 0)
                || (recipe.heatCost > 0) != (recipe.assistedChance > recipe.chance)
                || recipe.assistedChance > 0 && recipe.heatCost == 0) {
            return DataResult.error(() -> "Heat recovery requires a reaction, extra cooling requires positive heat and a higher rate");
        }
        if (reaction != recipe.reactant.isPresent() || !reaction && (recipe.elemental || recipe.ticks != 1 || recipe.rate != 1)
                || !recipe.elemental && recipe.power != SCALE || reaction && !recipe.elemental && recipe.energy != SCALE
                || (recipe.kind == Kind.MEDIATION) != (recipe.chance > 0)
                || recipe.kind == Kind.MEDIATION && recipe.energy != SCALE
                || !recipe.kind.ore() && (recipe.primary != SCALE || recipe.secondary != SCALE)) {
            return DataResult.error(() -> "Invalid reactant, coolant or specialization settings for " + recipe.kind);
        }
        return DataResult.success(recipe);
    }

    public enum Kind implements StringRepresentable {
        REACTION, MEDIATION, SMELTING, MILLING, ISENTROPIC, CLOSED_LOOP;

        public boolean ore() {
            return this == SMELTING || this == MILLING;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Input(ItemStack item, FluidStack fluid) implements RecipeInput {
        @Override public ItemStack getItem(int slot) {
            if (slot != 0) throw new IndexOutOfBoundsException(slot);
            return item;
        }

        @Override public int size() { return 1; }
        @Override public boolean isEmpty() { return fluid.isEmpty() && item.isEmpty(); }
    }

    @Override
    public boolean matches(Input input, Level level) {
        return fluid.test(input.fluid()) && reactant.map(item -> item.test(input.item())).orElse(true);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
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

    private static final class Serializer implements RecipeSerializer<ElementalRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, ElementalRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<ElementalRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ElementalRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
