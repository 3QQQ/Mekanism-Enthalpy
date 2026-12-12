package dev.mekenthalpy.integration.thermal;

import cofh.lib.common.fluid.FluidIngredient;
import cofh.thermal.lib.util.recipes.MachineProperties;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.ThermalFactoryPlan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.util.thread.EffectiveSide;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class WetSievingRecipe extends ThermalRecipe {
    public static final String NAME = "wet_sieving";
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, Enthalpy.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Enthalpy.MOD_ID);
    public static final RegistryObject<RecipeType<WetSievingRecipe>> TYPE = TYPES.register(NAME,
            () -> RecipeType.simple(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, NAME)));
    private static final RegistryObject<RecipeSerializer<WetSievingRecipe>> CODEC = SERIALIZERS.register(NAME, Serializer::new);
    public static final ResourceLocation RECOVERY = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "wash_water_recovery_augment");
    public static final int BASE_POWER = 24;
    private static volatile RecipeManager clientRecipes;
    private final int count;
    private final int amount;
    private final int minimum;

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    private WetSievingRecipe(ResourceLocation id, Ingredient input, int count, FluidIngredient liquid, int amount, int minimum,
                             ItemStack fine, ItemStack coarse, int energy) {
        super(id, energy, 0, new ArrayList<>(List.of(input)), new ArrayList<>(List.of(liquid)),
                new ArrayList<>(List.of(fine, coarse)), new ArrayList<>(List.of(1F, 1F)), new ArrayList<>());
        if (count < 1 || count > 64 || minimum < 1 || minimum > amount || amount > 4000 || energy < 1
                || fine.isEmpty() || coarse.isEmpty() || fine.getCount() > fine.getMaxStackSize() || coarse.getCount() > coarse.getMaxStackSize()) {
            throw new JsonSyntaxException("Invalid wet sieving amounts in " + id);
        }
        this.count = count;
        this.amount = amount;
        this.minimum = minimum;
    }

    public static void clientUpdate(RecipeManager manager) {
        clientRecipes = manager;
    }

    public static List<WetSievingRecipe> recipes() {
        var server = EffectiveSide.get().isServer() ? ServerLifecycleHooks.getCurrentServer() : null;
        var manager = server == null ? clientRecipes : server.getRecipeManager();
        return manager == null ? List.of() : manager.getAllRecipesFor(TYPE.get());
    }

    public static boolean isRecovery(ItemStack stack) {
        return !stack.isEmpty() && RECOVERY.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public int count() {
        return count;
    }

    public int liquid(boolean recovery) {
        return recovery ? Math.max(minimum, (amount * 7 + 9) / 10) : amount;
    }

    public boolean accepts(FluidStack fluid) {
        return !fluid.isEmpty() && Arrays.stream(getInputFluids().get(0).getFluids()).anyMatch(fluid::isFluidEqual);
    }

    public static ThermalFactoryPlan find(ItemStack feed, FluidStack fluid, MachineProperties properties, boolean recovery) {
        if (feed.isEmpty() || fluid.isEmpty()) {
            return null;
        }
        for (var recipe : recipes()) {
            if (recipe.getInputItems().get(0).test(feed) && recipe.accepts(fluid)) {
                var outputs = recipe.getOutputItems();
                int cost = properties == null ? recipe.getEnergy() : Math.max(1, Math.round(recipe.getEnergy() * properties.getEnergyMod()));
                return new ThermalFactoryPlan(List.of(recipe.count), List.of(new ThermalFactoryPlan.Product(outputs.get(0).copy(), 1),
                        new ThermalFactoryPlan.Product(outputs.get(1).copy(), 1)), cost, 0,
                        new ThermalFactoryPlan.FluidBatch(new FluidStack(fluid, recipe.liquid(recovery)), List.of()), 0);
            }
        }
        return null;
    }

    @Override public RecipeType<?> getType() { return TYPE.get(); }
    @Override public RecipeSerializer<?> getSerializer() { return CODEC.get(); }

    private static final class Serializer implements RecipeSerializer<WetSievingRecipe> {
        @Override
        public WetSievingRecipe fromJson(ResourceLocation id, JsonObject json) {
            var solid = GsonHelper.getAsJsonObject(json, "input");
            var wash = GsonHelper.getAsJsonObject(json, "liquid");
            int amount = GsonHelper.getAsInt(wash, "amount");
            var fluid = TagKey.create(Registries.FLUID, ResourceLocation.parse(GsonHelper.getAsString(wash, "tag")));
            return new WetSievingRecipe(id, Ingredient.fromJson(solid), GsonHelper.getAsInt(solid, "count", 1),
                    FluidIngredient.of(fluid, amount).setAmount(amount), amount, GsonHelper.getAsInt(json, "minimum_liquid", amount),
                    result(GsonHelper.getAsJsonObject(json, "fine")), result(GsonHelper.getAsJsonObject(json, "coarse")),
                    GsonHelper.getAsInt(json, "energy"));
        }

        private static ItemStack result(JsonObject result) {
            return new ItemStack(GsonHelper.getAsItem(result, "item"), GsonHelper.getAsInt(result, "count", 1));
        }

        @Override
        public WetSievingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new WetSievingRecipe(id, Ingredient.fromNetwork(buf), buf.readVarInt(), FluidIngredient.fromNetwork(buf),
                    buf.readVarInt(), buf.readVarInt(), buf.readItem(), buf.readItem(), buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, WetSievingRecipe recipe) {
            recipe.getInputItems().get(0).toNetwork(buf);
            buf.writeVarInt(recipe.count);
            recipe.getInputFluids().get(0).toNetwork(buf);
            buf.writeVarInt(recipe.amount);
            buf.writeVarInt(recipe.minimum);
            buf.writeItem(recipe.getOutputItems().get(0));
            buf.writeItem(recipe.getOutputItems().get(1));
            buf.writeVarInt(recipe.getEnergy());
        }
    }
}
