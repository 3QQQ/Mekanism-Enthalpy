package dev.mekenthalpy.integration.thermal;

import cofh.thermal.core.util.managers.machine.BottlerRecipeManager;
import cofh.thermal.core.util.managers.machine.BrewerRecipeManager;
import cofh.thermal.core.util.managers.machine.FurnaceRecipeManager;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import com.google.common.hash.Hashing;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.FactorySpecialization;
import dev.mekenthalpy.factory.ThermalFactoryPlan;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

public final class FactoryRecipeTransfer {
    private FactoryRecipeTransfer() {
    }

    public enum Result {
        OK("changed"), NOT_APPLICABLE("changed"), HAND("cursor"), NO_LANE("lane"),
        MISSING_ITEMS("items"), MISSING_FLUID("fluid"), MISSING_SHARED("shared"), SHARED_OCCUPIED("shared_occupied"),
        SHARED_READY("shared_ready"), CHANGED("changed");

        private final String message;

        Result(String message) {
            this.message = message;
        }

        public Component message() {
            return Component.translatable("message.mekenthalpy.factory_recipe_transfer." + message);
        }
    }

    public static Result preview(RedstoneFactoryMenu menu, Player player, ThermalRecipe recipe, boolean allowSharedMove) {
        return prepare(menu, player, recipe, false, false, allowSharedMove).result();
    }

    static Result load(RedstoneFactoryMenu menu, Player player, ResourceLocation id, String fingerprint, boolean allLanes,
                       boolean allowSharedMove) {
        var recipe = resolveRecipe(menu.variant(), player, id, fingerprint);
        if (recipe == null) {
            return Result.CHANGED;
        }
        var plan = prepare(menu, player, recipe, allLanes, true, allowSharedMove);
        if (plan.result() == Result.OK && !plan.apply(menu, player.getInventory())) {
            return Result.CHANGED;
        }
        return plan.result();
    }

    // Thermal's generated furnace and potion recipes may get a different ID on each endpoint.
    public static String fingerprint(ThermalRecipe recipe) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeCollection(recipe.getInputItems(), (out, ingredient) -> ingredient.toNetwork(out));
            buffer.writeCollection(recipe.getInputFluids(), (out, ingredient) -> ingredient.toNetwork(out));
            buffer.writeCollection(recipe.getOutputItems(), FriendlyByteBuf::writeItem);
            buffer.writeCollection(recipe.getOutputItemChances(), FriendlyByteBuf::writeFloat);
            buffer.writeCollection(recipe.getOutputFluids(), FriendlyByteBuf::writeFluidStack);
            if (recipe instanceof WetSievingRecipe wet) {
                buffer.writeVarInt(wet.count());
                buffer.writeVarInt(wet.liquid(true));
            }
            buffer.writeVarInt(recipe.getEnergy());
            buffer.writeFloat(recipe.getXp());
            return Hashing.sha256().hashBytes(ByteBufUtil.getBytes(buffer)).toString();
        } finally {
            buffer.release();
        }
    }

    private static ThermalRecipe resolveRecipe(Variant variant, Player player, ResourceLocation id, String fingerprint) {
        var recipe = player.level().getRecipeManager().byKey(id).orElse(null);
        if (recipe instanceof ThermalRecipe thermal && matchesMachine(variant, thermal) && fingerprint(thermal).equals(fingerprint)) {
            return thermal;
        }
        List<? extends ThermalRecipe> converted = switch (variant.process()) {
            case SMELTING -> FurnaceRecipeManager.instance().getConvertedRecipes();
            case BOTTLING -> BottlerRecipeManager.instance().getConvertedRecipes();
            case BREWING -> BrewerRecipeManager.instance().getConvertedRecipes();
            default -> List.of();
        };
        return converted.stream().filter(candidate -> fingerprint(candidate).equals(fingerprint)).findFirst().orElse(null);
    }

    private static boolean matchesMachine(Variant variant, ThermalRecipe recipe) {
        var type = ForgeRegistries.RECIPE_TYPES.getKey(recipe.getType());
        String namespace = recipe instanceof WetSievingRecipe ? dev.mekenthalpy.Enthalpy.MOD_ID : "thermal";
        return type != null && type.getNamespace().equals(namespace) && type.getPath().equals(variant.process().machine());
    }

    private static TransferPlan prepare(RedstoneFactoryMenu menu, Player player, ThermalRecipe recipe,
                                        boolean allLanes, boolean validateNativeRecipe, boolean allowSharedMove) {
        var variant = menu.variant();
        var ingredients = recipe.getInputItems();
        boolean needsSharedItem = variant.usesSharedRecipeItem() && ingredients.size() == variant.feedRows() + 1;
        int feedCount = ingredients.size() - (needsSharedItem ? 1 : 0);
        if (!matchesMachine(variant, recipe) || feedCount > variant.feedRows() || recipe.getInputFluids().size() > 1
                || feedCount == 0 && (!needsSharedItem || !allowSharedMove)) {
            return TransferPlan.rejected(Result.NOT_APPLICABLE);
        }
        if (!menu.getCarried().isEmpty()) {
            return TransferPlan.rejected(Result.HAND);
        }

        var openLanes = new ArrayList<Integer>();
        for (int lane = 0; lane < menu.lines(); lane++) {
            if (menu.canLoadRecipeLine(lane)) {
                openLanes.add(lane);
            }
        }
        if (openLanes.isEmpty()) {
            return TransferPlan.rejected(Result.NO_LANE);
        }

        int batches = allLanes || feedCount == 0 ? openLanes.size() : 1;
        var fluid = menu.transferInputFluid();
        int fluidDose = 0;
        if (!recipe.getInputFluids().isEmpty()) {
            fluidDose = Arrays.stream(recipe.getInputFluids().get(0).getFluids())
                    .filter(required -> required.isFluidEqual(fluid))
                    .mapToInt(FluidStack::getAmount).min().orElse(0);
            if (fluidDose > 0 && recipe instanceof WetSievingRecipe wet) {
                fluidDose = wet.liquid(liquidAdjustment(menu));
            } else if (fluidDose > 0 && menu.variant().process() == dev.mekenthalpy.factory.RedstoneFactoryBlock.Process.BOTTLING
                    && liquidAdjustment(menu) && recipe.getOutputItems().size() == 1 && !ingredients.isEmpty()
                    && ingredients.get(0).test(new ItemStack(net.minecraft.world.item.Items.DIRT))) {
                fluidDose = FactorySpecialization.meteredWater(fluid, recipe.getOutputItems().get(0), fluidDose);
            }
            if (fluidDose <= 0 || fluid.getAmount() < fluidDose) {
                return TransferPlan.rejected(Result.MISSING_FLUID);
            }
            batches = Math.min(batches, fluid.getAmount() / fluidDose);
        }

        var stock = stockOf(player.getInventory());
        var currentShared = variant.usesSharedRecipeItem() ? menu.transferSharedItem() : ItemStack.EMPTY;
        var sharedOptions = List.of(SharedInput.unneeded(ThermalEndpoints.recipeInput(currentShared)));
        if (needsSharedItem) {
            var ingredient = ingredients.get(feedCount);
            int dose = itemDose(ingredient);
            if (dose <= 0 || dose > 64) {
                return TransferPlan.rejected(Result.NOT_APPLICABLE);
            }
            if (!currentShared.isEmpty() && (ThermalEndpoints.isSlotSeal(currentShared)
                    || !ingredient.test(currentShared.copyWithCount(dose)))) {
                return TransferPlan.rejected(allowSharedMove ? Result.SHARED_OCCUPIED : Result.MISSING_SHARED);
            }
            sharedOptions = sharedOptions(menu, stock, currentShared, ingredient, dose, allowSharedMove);
        }

        var choices = ingredients.subList(0, feedCount).stream().map(ingredient ->
                choices(ingredient, stock, recipe instanceof WetSievingRecipe wet ? wet.count() : itemDose(ingredient))).toList();
        int requiredFluid = fluidDose;
        Result failure = Result.MISSING_SHARED;
        for (var shared : sharedOptions) {
            int limit = !allLanes && feedCount == 0 ? Math.min(batches, shared.singleClickLimit()) : batches;
            int reserved = 0;
            var lines = new ArrayList<LineLoad>();
            for (int lane : openLanes.subList(0, limit)) {
                int needed = shared.requiredInsertion(lines.size() + 1);
                int addition = needed - reserved;
                if (!shared.reserve(addition, needed)) {
                    break;
                }
                var inputs = new ItemStack[variant.feedRows()];
                Arrays.fill(inputs, ItemStack.EMPTY);
                Predicate<List<ItemStack>> canLoad = feed -> !validateNativeRecipe
                        || canLoad(menu, lane, recipe, feed, shared, fluid, requiredFluid);
                if (!chooseBatch(choices, inputs, 0, canLoad)) {
                    shared.refund(addition);
                    failure = Result.MISSING_ITEMS;
                    break;
                }
                reserved = needed;
                lines.add(new LineLoad(lane, List.of(inputs)));
            }
            if (!lines.isEmpty()) {
                if (feedCount == 0 && reserved == 0) {
                    return TransferPlan.rejected(Result.SHARED_READY);
                }
                return new TransferPlan(Result.OK, lines, stock, shared.stack().copyWithCount(reserved));
            }
        }
        return TransferPlan.rejected(failure);
    }

    private static List<SharedInput> sharedOptions(RedstoneFactoryMenu menu, List<Stock> stock, ItemStack existing,
                                                  Ingredient ingredient, int dose, boolean allowSharedMove) {
        if (!existing.isEmpty()) {
            var supply = allowSharedMove ? stock.stream().filter(group -> sameStack(group.sample, existing)).findFirst().orElse(null) : null;
            return List.of(sharedInput(menu, existing, supply, dose));
        }
        if (!allowSharedMove) {
            return List.of();
        }
        return stock.stream().filter(group -> group.remaining >= dose && ingredient.test(group.sample.copyWithCount(dose)))
                .map(group -> sharedInput(menu, group.sample, group, dose)).toList();
    }

    private static SharedInput sharedInput(RedstoneFactoryMenu menu, ItemStack stack, Stock supply, int dose) {
        return new SharedInput(stack, supply, dose, menu.catalystAvailable(), supply == null ? 0 : menu.sharedTransferRoom(stack),
                RedstoneFactoryThermal.isReusableRecipeItem(menu.variant(), stack));
    }

    private static boolean canLoad(RedstoneFactoryMenu menu, int lane, ThermalRecipe recipe, List<ItemStack> inputs,
                                   SharedInput shared, FluidStack fluid, int requiredFluid) {
        for (int row = 0; row < inputs.size(); row++) {
            var stack = inputs.get(row);
            var destination = menu.getSlot(row * menu.lines() + lane);
            if (!stack.isEmpty() && (!destination.mayPlace(stack) || stack.getCount() > destination.getMaxStackSize())) {
                return false;
            }
        }
        var matched = RedstoneFactoryThermal.find(menu.variant(), inputs, shared.forRecipe(), fluid, null,
                liquidAdjustment(menu));
        if (matched == null || matched.requiredFluid().getAmount() != requiredFluid
                || (shared.dose() > 0 && matched.sharedIngredientCount() != shared.dose())
                || !matched.inputCounts().equals(inputs.stream().map(ItemStack::getCount).toList())) {
            return false;
        }
        var results = matched.fluid() == null ? List.<FluidStack>of() : matched.fluid().outputs();
        return matchesProducts(matched.products(), recipe)
                && results.size() == recipe.getOutputFluids().size()
                && java.util.stream.IntStream.range(0, results.size()).allMatch(index -> {
                    var result = results.get(index);
                    var expected = recipe.getOutputFluids().get(index);
                    return result.getAmount() == expected.getAmount() && result.isFluidEqual(expected);
                });
    }

    private static boolean matchesProducts(List<ThermalFactoryPlan.Product> products, ThermalRecipe recipe) {
        if (products.size() != recipe.getOutputItems().size() || products.size() != recipe.getOutputItemChances().size()) {
            return false;
        }
        for (int index = 0; index < products.size(); index++) {
            var product = products.get(index);
            // Thermal uses a negative sign to exempt a result chance from machine modifiers.
            float chance = Math.abs(recipe.getOutputItemChances().get(index));
            if (!ItemStack.matches(product.stack(), recipe.getOutputItems().get(index)) || product.chance() != chance) {
                return false;
            }
        }
        return true;
    }

    private static boolean chooseBatch(List<List<Dose>> choices, ItemStack[] inputs, int row, Predicate<List<ItemStack>> canLoad) {
        if (row == choices.size()) {
            return canLoad.test(Arrays.asList(inputs));
        }
        for (var dose : choices.get(row)) {
            if (dose.stock.remaining < dose.stack.getCount()) {
                continue;
            }
            // Thermal's multi-input lane treats duplicate item types as one material.
            if (Arrays.stream(inputs, 0, row).anyMatch(stack -> stack.is(dose.stack.getItem()))) {
                continue;
            }
            inputs[row] = dose.stack;
            dose.stock.remaining -= dose.stack.getCount();
            if (chooseBatch(choices, inputs, row + 1, canLoad)) {
                return true;
            }
            dose.stock.remaining += dose.stack.getCount();
        }
        inputs[row] = ItemStack.EMPTY;
        return false;
    }

    private static int itemDose(Ingredient ingredient) {
        var items = ingredient.getItems();
        return items.length == 0 ? 0 : items[0].getCount();
    }

    private static boolean liquidAdjustment(RedstoneFactoryMenu menu) {
        for (var slot : menu.stockAugments()) {
            var effect = FactorySpecialization.type(slot.getItem());
            if ((effect == FactorySpecialization.WASH || effect == FactorySpecialization.METER) && effect.supports(menu.variant())) {
                return true;
            }
        }
        return false;
    }

    private static List<Dose> choices(Ingredient ingredient, List<Stock> stock, int count) {
        if (count <= 0) {
            return List.of();
        }
        var choices = new ArrayList<Dose>();
        for (var group : stock) {
            if (count > group.sample.getMaxStackSize()) {
                continue;
            }
            var stack = group.sample.copyWithCount(count);
            if (ingredient.test(stack)) {
                choices.add(new Dose(group, stack));
            }
        }
        return choices;
    }

    private static List<Stock> stockOf(Inventory inventory) {
        var stock = new ArrayList<Stock>();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty() || ThermalEndpoints.isSlotSeal(stack)) {
                continue;
            }
            var group = stock.stream().filter(candidate -> sameStack(candidate.sample, stack)).findFirst().orElse(null);
            if (group == null) {
                group = new Stock(stack);
                stock.add(group);
            }
            group.slots.add(slot);
            group.remaining += stack.getCount();
        }
        return stock;
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        return ItemStack.isSameItemSameTags(first, second) && first.areCapsCompatible(second);
    }

    private static final class Stock {
        private final ItemStack sample;
        private final List<Integer> slots = new ArrayList<>();
        private int remaining;

        private Stock(ItemStack sample) {
            this.sample = sample;
        }

        private void withdraw(Inventory inventory) {
            int count = slots.stream().mapToInt(slot -> inventory.getItem(slot).getCount()).sum() - remaining;
            for (int slot : slots) {
                if (count == 0) {
                    break;
                }
                count -= inventory.removeItem(slot, count).getCount();
            }
        }
    }

    private record SharedInput(ItemStack stack, Stock supply, int dose, int available, int room, boolean reusable) {
        private static SharedInput unneeded(ItemStack stack) {
            return new SharedInput(stack, null, 0, 0, 0, false);
        }

        private ItemStack forRecipe() {
            return dose == 0 ? stack : stack.copyWithCount(dose);
        }

        private int singleClickLimit() {
            return reusable ? 1 : available / dose + 1;
        }

        private int requiredInsertion(int batches) {
            return Math.max(0, dose * (reusable ? 1 : batches) - available);
        }

        private boolean reserve(int addition, int needed) {
            if (addition == 0) {
                return true;
            }
            if (supply == null || needed > room || addition > supply.remaining) {
                return false;
            }
            supply.remaining -= addition;
            return true;
        }

        private void refund(int addition) {
            if (addition > 0) {
                supply.remaining += addition;
            }
        }
    }

    private record Dose(Stock stock, ItemStack stack) {}
    private record LineLoad(int lane, List<ItemStack> inputs) {}

    private record TransferPlan(Result result, List<LineLoad> lines, List<Stock> stock, ItemStack sharedInsertion) {
        private static TransferPlan rejected(Result failure) {
            return new TransferPlan(failure, List.of(), List.of(), ItemStack.EMPTY);
        }

        private boolean apply(RedstoneFactoryMenu menu, Inventory inventory) {
            if (!sharedInsertion.isEmpty() && !menu.insertSharedRecipeItem(sharedInsertion)) {
                return false;
            }
            stock.forEach(group -> group.withdraw(inventory));
            for (var line : lines) {
                for (int row = 0; row < line.inputs().size(); row++) {
                    var stack = line.inputs().get(row);
                    if (!stack.isEmpty()) {
                        menu.getSlot(row * menu.lines() + line.lane()).set(stack.copy());
                    }
                }
            }
            inventory.setChanged();
            menu.broadcastChanges();
            return true;
        }
    }
}

