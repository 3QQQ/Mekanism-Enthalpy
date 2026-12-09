package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record DynamoFuelRecipe(Kind generator, SizedIngredient input, Optional<ItemStack> remainder,
                               int burnTicks, int energyPerTick, Optional<EnchantFuel> enchantments)
        implements Recipe<SingleRecipeInput> {
    public static final int MAX_BURN_TICKS = 72_000;
    public static final int MAX_ENERGY_PER_TICK = 128;
    private static final String ID = "combustion_fuel";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<DynamoFuelRecipe>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);

    public static final MapCodec<DynamoFuelRecipe> CODEC = RecordCodecBuilder.<DynamoFuelRecipe>mapCodec(builder -> builder.group(
            StringRepresentable.fromEnum(Kind::values).optionalFieldOf("generator", Kind.COMBUSTION).forGetter(DynamoFuelRecipe::generator),
            SizedIngredient.FLAT_CODEC.fieldOf("input").forGetter(DynamoFuelRecipe::input),
            ItemStack.STRICT_CODEC.optionalFieldOf("remainder").forGetter(DynamoFuelRecipe::remainder),
            Codec.intRange(1, MAX_BURN_TICKS).fieldOf("burn_ticks").forGetter(DynamoFuelRecipe::burnTicks),
            Codec.intRange(1, MAX_ENERGY_PER_TICK).fieldOf("energy_per_tick").forGetter(DynamoFuelRecipe::energyPerTick),
            EnchantFuel.CODEC.optionalFieldOf("enchantments").forGetter(DynamoFuelRecipe::enchantments)
    ).apply(builder, DynamoFuelRecipe::new)).validate(recipe -> {
        if (recipe.input().count() > 64) {
            return DataResult.error(() -> "Dynamo fuel exceeds the input slot's capacity");
        }
        if (recipe.remainder().isPresent() && recipe.generator() != Kind.FOOD) {
            return DataResult.error(() -> "Only the food dynamo has a container return slot");
        }
        if (recipe.enchantments().isPresent() && recipe.generator() != Kind.ENCHANTED) {
            return DataResult.error(() -> "Only the disenchantment dynamo supports enchantment-based burn time");
        }
        if (recipe.enchantments().isPresent()) {
            var rule = recipe.enchantments().orElseThrow();
            if (recipe.input().count() != 1 || recipe.burnTicks() + rule.maximumLevels() * rule.ticksPerLevel() > MAX_BURN_TICKS) {
                return DataResult.error(() -> "Enchanted fuel must be a single item and stay within the maximum burn duration");
            }
        }
        return DataResult.success(recipe);
    });

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return this.input.test(input.item()) && burnTicksFor(input.item()) > 0;
    }

    public boolean acceptsFuel(ItemStack stack) {
        return input.ingredient().test(stack) && burnTicksFor(stack) > 0;
    }

    public int burnTicksFor(ItemStack stack) {
        if (enchantments.isEmpty()) {
            return burnTicks;
        }
        var rule = enchantments.orElseThrow();
        int levels = rule.countLevels(stack);
        return levels == 0 ? 0 : burnTicks + levels * rule.ticksPerLevel();
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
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
            case COMBUSTION -> Variant.SOLID.block();
            case FOOD -> Variant.FOOD.block();
            case GEM -> Variant.GEM.block();
            case COIN -> Variant.COIN.block();
            case ENCHANTED -> Variant.ENCHANTED.block();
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
        COMBUSTION("combustion"),
        FOOD("food"),
        GEM("gem"),
        COIN("coin"),
        ENCHANTED("enchanted");

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public record EnchantFuel(int ticksPerLevel, int maximumLevels) {
        private static final Codec<EnchantFuel> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                Codec.intRange(1, MAX_BURN_TICKS).fieldOf("ticks_per_level").forGetter(EnchantFuel::ticksPerLevel),
                Codec.intRange(1, 255).fieldOf("maximum_levels").forGetter(EnchantFuel::maximumLevels)
        ).apply(builder, EnchantFuel::new));

        private int countLevels(ItemStack stack) {
            int levels = 0;
            for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
                var enchantment = entry.getKey();
                if (!enchantment.is(EnchantmentTags.CURSE)) {
                    levels += Math.min(entry.getIntValue(), enchantment.value().getMaxLevel());
                    if (levels >= maximumLevels) {
                        return maximumLevels;
                    }
                }
            }
            return levels;
        }
    }

    private static final class Serializer implements RecipeSerializer<DynamoFuelRecipe> {
        private static final StreamCodec<RegistryFriendlyByteBuf, DynamoFuelRecipe> STREAM_CODEC =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<DynamoFuelRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, DynamoFuelRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
