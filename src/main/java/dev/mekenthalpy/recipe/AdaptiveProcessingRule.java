package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/** A synced data-pack policy for an adapter. Removing or disabling its named recipe disables the adapter. */
public record AdaptiveProcessingRule(boolean enabled, int ticks, int energyPerTick) implements Recipe<SingleRecipeInput> {
    private static final String ID = "adaptive_processing";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<AdaptiveProcessingRule>> TYPE =
            TYPES.register(ID, () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, ID)));
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register(ID, Serializer::new);
    private static final MapCodec<AdaptiveProcessingRule> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(AdaptiveProcessingRule::enabled),
            Codec.intRange(1, 72_000).fieldOf("ticks").forGetter(AdaptiveProcessingRule::ticks),
            Codec.intRange(1, 1_000_000_000).fieldOf("energy_per_tick").forGetter(AdaptiveProcessingRule::energyPerTick)
    ).apply(builder, AdaptiveProcessingRule::new));

    @Nullable
    static AdaptiveProcessingRule active(RecipeManager manager, String name) {
        var id = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "adaptive_processing/" + name);
        return manager.byKey(id).map(RecipeHolder::value)
                .filter(AdaptiveProcessingRule.class::isInstance).map(AdaptiveProcessingRule.class::cast)
                .filter(AdaptiveProcessingRule::enabled).orElse(null);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return false;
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

    private static final class Serializer implements RecipeSerializer<AdaptiveProcessingRule> {
        private static final StreamCodec<RegistryFriendlyByteBuf, AdaptiveProcessingRule> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<AdaptiveProcessingRule> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AdaptiveProcessingRule> streamCodec() {
            return STREAM;
        }
    }
}
