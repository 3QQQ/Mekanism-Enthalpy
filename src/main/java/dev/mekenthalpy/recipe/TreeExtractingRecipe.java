package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.ArborealExtractorBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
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

public record TreeExtractingRecipe(TagKey<Block> logs, TagKey<Block> leaves, TagKey<Block> soil, int height,
                                   int scanHeight, int leafCount, int ticks, FluidStack liquid)
        implements Recipe<SingleRecipeInput> {
    public static final int CAPACITY = 8_000;
    private static final String ID = "tree_extracting";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<TreeExtractingRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<TreeExtractingRecipe> CODEC = RecordCodecBuilder.<TreeExtractingRecipe>mapCodec(builder ->
            builder.group(
                    TagKey.codec(Registries.BLOCK).fieldOf("logs").forGetter(TreeExtractingRecipe::logs),
                    TagKey.codec(Registries.BLOCK).fieldOf("leaves").forGetter(TreeExtractingRecipe::leaves),
                    TagKey.codec(Registries.BLOCK).optionalFieldOf("soil", BlockTags.DIRT).forGetter(TreeExtractingRecipe::soil),
                    Codec.intRange(3, 32).fieldOf("minimum_height").forGetter(TreeExtractingRecipe::height),
                    Codec.intRange(3, 32).optionalFieldOf("scan_height", 16).forGetter(TreeExtractingRecipe::scanHeight),
                    Codec.intRange(4, 120).fieldOf("minimum_leaves").forGetter(TreeExtractingRecipe::leafCount),
                    Codec.intRange(20, 72_000).fieldOf("ticks").forGetter(TreeExtractingRecipe::ticks),
                    FluidStack.CODEC.fieldOf("output").forGetter(TreeExtractingRecipe::liquid)
            ).apply(builder, TreeExtractingRecipe::new)).validate(recipe -> {
                if (recipe.height > recipe.scanHeight) {
                    return DataResult.error(() -> "Minimum trunk height exceeds the scan height");
                }
                if (recipe.liquid.isEmpty() || recipe.liquid.getAmount() > CAPACITY / 2) {
                    return DataResult.error(() -> "Sap output must fit a fertilized batch");
                }
                return DataResult.success(recipe);
            });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level world) {
        return input.item().getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().is(logs);
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(ArborealExtractorBlock.BLOCK.get());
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
    public boolean isIncomplete() {
        return false;
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE.get();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<TreeExtractingRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, TreeExtractingRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<TreeExtractingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TreeExtractingRecipe> streamCodec() {
            return STREAM;
        }
    }
}
