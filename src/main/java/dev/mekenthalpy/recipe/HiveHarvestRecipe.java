package dev.mekenthalpy.recipe;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.HarvestDeviceBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record HiveHarvestRecipe(TagKey<Block> hives, ItemStack result, FluidStack fluid) implements Recipe<SingleRecipeInput> {
    public static final int BASE_CAPACITY = 8_000;
    private static final String ID = "hive_harvesting";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<HiveHarvestRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<HiveHarvestRecipe> CODEC = RecordCodecBuilder.<HiveHarvestRecipe>mapCodec(builder -> builder.group(
            TagKey.codec(Registries.BLOCK).fieldOf("hives").forGetter(HiveHarvestRecipe::hives),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(HiveHarvestRecipe::result),
            FluidStack.CODEC.fieldOf("fluid").forGetter(HiveHarvestRecipe::fluid)
    ).apply(builder, HiveHarvestRecipe::new)).validate(recipe -> recipe.fluid().isEmpty() || recipe.fluid().getAmount() > BASE_CAPACITY
            ? DataResult.error(() -> "A hive harvest must fit in the base fluid tank") : DataResult.success(recipe));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return input.item().getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().is(hives);
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registry) {
        return result.copy();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(HarvestDeviceBlocks.HIVE.get());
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

    private static final class Serializer implements RecipeSerializer<HiveHarvestRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, HiveHarvestRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<HiveHarvestRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, HiveHarvestRecipe> streamCodec() {
            return STREAM;
        }
    }
}
