package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.mekenthalpy.fluid.ExperienceFluid;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;

/** The product is a normal registry-backed enchanted book, including pack-defined enchantments. */
public record ArcaneRecipe(SizedIngredient reagent, int experience, ItemStack result, int ticks, int energyPerTick)
        implements Recipe<ArcaneRecipe.Input> {
    private static final String ID = "arcane_infusing";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<ArcaneRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<ArcaneRecipe> CODEC = RecordCodecBuilder.<ArcaneRecipe>mapCodec(b -> b.group(
          SizedIngredient.FLAT_CODEC.fieldOf("reagent").forGetter(ArcaneRecipe::reagent),
          Codec.intRange(1, 800).fieldOf("experience").forGetter(ArcaneRecipe::experience),
          ItemStack.CODEC.fieldOf("result").forGetter(ArcaneRecipe::result),
          Codec.intRange(1, 1200).fieldOf("ticks").forGetter(ArcaneRecipe::ticks),
          Codec.intRange(1, 10000).fieldOf("energy_per_tick").forGetter(ArcaneRecipe::energyPerTick)
    ).apply(b, ArcaneRecipe::new)).validate(r -> {
        var enchantments = r.result.get(DataComponents.STORED_ENCHANTMENTS);
        if (!r.result.is(Items.ENCHANTED_BOOK) || r.result.getCount() != 1 || enchantments == null || enchantments.size() != 1
              || r.reagent.count() > 64 || (long) r.ticks * r.energyPerTick > 256000) {
            return DataResult.error(() -> "Expected one enchanted book and one payable batch");
        }
        return DataResult.success(r);
    });

    public FluidStack liquid() {
        return new FluidStack(ExperienceFluid.SOURCE.get(), experience * ExperienceFluid.MILLIBUCKETS_PER_POINT);
    }

    public record Input(ItemStack book, ItemStack reagent, FluidStack fluid) implements RecipeInput {
        public int size() { return 2; }
        public ItemStack getItem(int index) {
            return switch (index) { case 0 -> book; case 1 -> reagent; default -> throw new IndexOutOfBoundsException(index); };
        }
    }

    @Override
    public boolean matches(Input in, Level level) {
        return in.book.is(Items.BOOK) && reagent.test(in.reagent) && in.fluid.is(ExperienceFluid.SOURCE.get())
              && in.fluid.getAmount() >= experience * ExperienceFluid.MILLIBUCKETS_PER_POINT;
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public ItemStack assemble(Input batch, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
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

    private static final class Serializer implements RecipeSerializer<ArcaneRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, ArcaneRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<ArcaneRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ArcaneRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
