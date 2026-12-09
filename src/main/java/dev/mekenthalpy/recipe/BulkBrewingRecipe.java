package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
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

public record BulkBrewingRecipe(int batchVolume, int ticks, int energyPerTick, Optional<Transformation> transformation)
        implements Recipe<BulkBrewingRecipe.Input> {
    public static final int TANK_CAPACITY = 8_000;
    private static final String ID = "bulk_brewing";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<BulkBrewingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);
    public static final MapCodec<BulkBrewingRecipe> CODEC = RecordCodecBuilder.<BulkBrewingRecipe>mapCodec(builder -> builder.group(
            Codec.intRange(1, TANK_CAPACITY).fieldOf("batch_volume").forGetter(BulkBrewingRecipe::batchVolume),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(BulkBrewingRecipe::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(BulkBrewingRecipe::energyPerTick),
            Transformation.CODEC.optionalFieldOf("transformation").forGetter(BulkBrewingRecipe::transformation)
    ).apply(builder, BulkBrewingRecipe::new)).validate(recipe -> {
        if (recipe.transformation.filter(rule -> rule.input.amount() != recipe.batchVolume
                || rule.output.getAmount() != recipe.batchVolume || rule.reagent.count() > 64).isPresent()) {
            return DataResult.error(() -> "Bulk brewing must conserve batch volume and use a reagent count within one slot");
        }
        return DataResult.success(recipe);
    });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    public boolean acceptsLiquid(FluidStack liquid) {
        return transformation.map(rule -> rule.input.ingredient().test(liquid)).orElseGet(() -> basePotion(liquid).isPresent());
    }

    public boolean acceptsReagent(ItemStack reagent, Level level) {
        if (transformation.isPresent()) {
            return transformation.orElseThrow().reagent.ingredient().test(reagent);
        }
        var brewing = level.potionBrewing();
        return brewing.isPotionIngredient(reagent) || brewing.getRecipes().stream().anyMatch(recipe -> recipe.isIngredient(reagent));
    }

    public int reagentCount() {
        return transformation.map(rule -> rule.reagent.count()).orElse(1);
    }

    public FluidStack brew(Input input, Level level) {
        if (transformation.isPresent()) {
            var rule = transformation.orElseThrow();
            return rule.input.ingredient().test(input.liquid()) && rule.reagent.ingredient().test(input.reagent())
                    ? rule.output.copy() : FluidStack.EMPTY;
        }
        var potion = basePotion(input.liquid());
        if (potion.isEmpty() || input.reagent().isEmpty()) {
            return FluidStack.EMPTY;
        }
        ItemStack bottle = PotionContents.createItemStack(Items.POTION, potion.orElseThrow());
        var brewing = level.potionBrewing();
        if (!brewing.hasMix(bottle, input.reagent())) {
            return FluidStack.EMPTY;
        }
        ItemStack mixed = brewing.mix(input.reagent(), bottle);
        var contents = mixed.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        // Container-only mixes cannot be represented by a liquid; use the vanilla stand for those.
        return mixed.is(Items.POTION) && named(contents).filter(result -> !result.equals(potion.orElseThrow())).isPresent()
                ? PotionFluid.dose(contents, batchVolume) : FluidStack.EMPTY;
    }

    private static Optional<Holder<Potion>> basePotion(FluidStack liquid) {
        return liquid.is(FluidTags.WATER) ? Optional.of(Potions.WATER) : named(PotionFluid.contents(liquid));
    }

    private static Optional<Holder<Potion>> named(PotionContents contents) {
        return contents.customColor().isEmpty() && contents.customEffects().isEmpty() ? contents.potion() : Optional.empty();
    }

    @Override
    public boolean matches(Input input, Level level) {
        return input.liquid().getAmount() >= batchVolume && input.reagent().getCount() >= reagentCount()
                && !brew(input, level).isEmpty();
    }

    @Override
    public ItemStack assemble(Input input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getToastSymbol() {
        return SolidProcessorBlocks.Variant.BREWER.block().asItem().getDefaultInstance();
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

    public record Input(FluidStack liquid, ItemStack reagent) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            if (index != 0) {
                throw new IndexOutOfBoundsException(index);
            }
            return reagent;
        }

        @Override
        public int size() {
            return 1;
        }
    }

    public record Transformation(SizedFluidIngredient input, SizedIngredient reagent, FluidStack output) {
        private static final Codec<Transformation> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                SizedFluidIngredient.FLAT_CODEC.fieldOf("input").forGetter(Transformation::input),
                SizedIngredient.FLAT_CODEC.fieldOf("reagent").forGetter(Transformation::reagent),
                FluidStack.CODEC.fieldOf("output").forGetter(Transformation::output)
        ).apply(builder, Transformation::new));
    }

    private static final class Serializer implements RecipeSerializer<BulkBrewingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, BulkBrewingRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<BulkBrewingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, BulkBrewingRecipe> streamCodec() {
            return STREAM;
        }
    }
}
