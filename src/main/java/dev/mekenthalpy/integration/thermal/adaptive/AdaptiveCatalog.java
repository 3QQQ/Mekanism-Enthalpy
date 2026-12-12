package dev.mekenthalpy.integration.thermal.adaptive;

import cofh.lib.common.fluid.FluidIngredient;
import cofh.thermal.core.util.recipes.machine.ChillerRecipe;
import cofh.thermal.core.util.recipes.machine.CrucibleRecipe;
import cofh.thermal.core.util.recipes.machine.PressRecipe;
import cofh.thermal.core.util.recipes.machine.PulverizerRecipe;
import cofh.thermal.core.util.recipes.machine.SmelterRecipe;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.ingredients.creator.IngredientCreatorAccess;
import mekanism.common.recipe.impl.CrushingIRecipe;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.mekenthalpy.integration.thermal.adaptive.MaterialResolver.id;
import static dev.mekenthalpy.integration.thermal.adaptive.ProcessingRules.*;

/** Deterministic gaps only. Thermal indexes recipes by item and die, not by the required stack count. */
final class AdaptiveCatalog {
    private record Pair(Item feed, Item die) {}
    private record Cast(Fluid fluid, Item mold) {}
    private record Blast(ItemStack feed, ItemStack output, String metal, float experience) {}
    private record Pack(Item small, Item large, int count) {}
    private final ProcessingRules rules;
    private final MaterialResolver materials;
    private final RegistryAccess access;
    private final int normalized;
    private int deferred;
    private final List<Recipe<?>> sources;
    private final Map<ResourceLocation, Recipe<?>> added = new LinkedHashMap<>();
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final Set<ResourceLocation> originalIds = new HashSet<>();
    private final Set<Item> mills = new HashSet<>();
    private final Set<Item> furnaces = new HashSet<>();
    private final Set<Item> saws = new HashSet<>();
    private final Set<Item> melts = new HashSet<>();
    private final Map<Pair, List<ThermalRecipe>> presses = new HashMap<>();
    private final Set<Cast> casts = new HashSet<>();
    private final List<SmelterRecipe> alloyRecipes = new ArrayList<>();

    AdaptiveCatalog(ProcessingRules rules, RegistryAccess access, List<Recipe<?>> original) {
        this.rules = rules;
        this.access = access;
        this.materials = new MaterialResolver(rules);
        normalized = MaterialCompatibility.narrowOverlaps(original, access, rules, materials);
        sources = original.stream().sorted(Comparator.comparing(recipe -> recipe.getId().toString())).toList();
    }

    List<Recipe<?>> derive() {
        if (rules.enabled() && rules.maxRecipes() > 0) {
            // Occupancy is never filtered by the source allow-list. Excluding a mod must not override its recipes.
            sources.forEach(this::reserve);
            if (rules.active(CRUSHING)) {
                forSources(CrushingIRecipe.class, this::crushing);
            }
            if (rules.active(BLASTING) || rules.active(MILLING)) {
                metals();
            }
            if (rules.active(SAWING)) {
                forSources(ShapelessRecipe.class, this::sawing);
            }
            if (rules.active(PACKING)) {
                packing();
            }
            if (rules.active(ALLOYS)) {
                alloys();
            }
            if (rules.active(MELTING) || rules.active(CASTING)) {
                deferred = TinkersBridge.collect(sources, rules, this::melt, this::cast);
            }
        }
        return List.copyOf(added.values());
    }

    List<Recipe<?>> retryMetals() {
        sources.forEach(this::reserve);
        deferred = TinkersBridge.collect(sources, rules, this::melt, this::cast);
        return List.copyOf(added.values());
    }

    int deferred() { return deferred; }

    int normalized() { return normalized; }

    String summary() {
        return counts + ", narrowed overlaps=" + normalized + ", Almost Unified=" + materials.hasUnifier();
    }

    private <T extends Recipe<?>> void forSources(Class<T> type, Consumer<T> accept) {
        for (var recipe : sources) {
            if (added.size() >= rules.maxRecipes()) {
                return;
            }
            if (recipe.getClass() == type && rules.allows(recipe.getId())) {
                accept.accept(type.cast(recipe));
            }
        }
    }

    private void reserve(Recipe<?> recipe) {
        originalIds.add(recipe.getId());
        if (recipe instanceof SawmillRecipe saw) {
            saw.getInput().getRepresentations().forEach(stack -> saws.add(stack.getItem()));
        } else if (recipe instanceof ThermalRecipe thermal) {
            var inputs = thermal.getInputItems();
            if (thermal instanceof ChillerRecipe) {
                for (var liquid : thermal.getInputFluids()) {
                    for (var fluid : liquid.getFluids()) {
                        if (inputs.isEmpty()) {
                            casts.add(new Cast(fluid.getFluid(), Items.AIR));
                        } else {
                            for (var mold : inputs.get(0).getItems()) {
                                casts.add(new Cast(fluid.getFluid(), mold.getItem()));
                            }
                        }
                    }
                }
            }
            if (inputs.isEmpty()) {
                return;
            }
            if (thermal instanceof SmelterRecipe smelter && inputs.size() > 1) {
                alloyRecipes.add(smelter);
                return;
            }
            for (var input : inputs.get(0).getItems()) {
                if (thermal instanceof PulverizerRecipe) {
                    mills.add(input.getItem());
                } else if (thermal instanceof SmelterRecipe) {
                    furnaces.add(input.getItem());
                } else if (thermal instanceof CrucibleRecipe) {
                    melts.add(input.getItem());
                } else if (thermal instanceof PressRecipe && inputs.size() == 2) {
                    for (var die : inputs.get(1).getItems()) {
                        presses.computeIfAbsent(new Pair(input.getItem(), die.getItem()), ignored -> new ArrayList<>()).add(thermal);
                    }
                }
            }
        }
    }

    private boolean add(String rule, Recipe<?> recipe) {
        if (added.size() == rules.maxRecipes() || originalIds.contains(recipe.getId()) || added.putIfAbsent(recipe.getId(), recipe) != null) {
            return false;
        }
        counts.merge(rule, 1, Integer::sum);
        return true;
    }

    private static ResourceLocation key(String recipe, Item material) {
        var key = id(material);
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", "adaptive/" + recipe + "/" + key.getNamespace() + "/" + key.getPath());
    }

    private boolean plain(ItemStack stack) {
        return materials.allowed(stack) && !stack.isDamageableItem() && !stack.hasTag()
                && stack.getCount() >= 1 && stack.getCount() <= stack.getMaxStackSize();
    }

    private void crushing(CrushingIRecipe source) {
        for (var feed : source.getInput().getRepresentations()) {
            if (!plain(feed) || mills.contains(feed.getItem()) || !source.test(feed)) {
                continue;
            }
            var output = source.getOutput(feed);
            if (materials.allowed(output) && output.getCount() <= output.getMaxStackSize()) {
                mill(CRUSHING, feed, rules.costs().get(CRUSHING), List.of(materials.output(output)), List.of(1F));
            }
        }
    }

    private void mill(String rule, ItemStack feed, int energy, List<ItemStack> outputs, List<Float> chances) {
        if (!mills.contains(feed.getItem()) && add(rule, new PulverizerRecipe(key(rule, feed.getItem()), energy, 0,
                List.of(Ingredient.of(feed.copy())), List.of(), outputs, chances, List.of()))) {
            mills.add(feed.getItem());
        }
    }

    private void metals() {
        List<Blast> all = new ArrayList<>();
        Map<String, List<Item>> powders = new HashMap<>();
        forSources(BlastingRecipe.class, source -> {
            var product = source.getResultItem(access);
            if (!materials.allowed(product) || product.getCount() > product.getMaxStackSize() || source.getIngredients().size() != 1
                    || !source.getIngredients().get(0).isSimple() || !Float.isFinite(source.getExperience()) || source.getExperience() < 0) {
                return;
            }
            String metal = materials.material(product, "ingots");
            if (metal.isEmpty()) {
                return;
            }
            for (var input : source.getIngredients().get(0).getItems()) {
                if (!plain(input) || input.getCount() != 1 || input.is(product.getItem())) {
                    continue;
                }
                boolean dust = materials.is(input, "dusts", metal);
                if (!dust && !materials.is(input, "raw_materials", metal) && !materials.is(input, "ores", metal)) {
                    continue;
                }
                if (dust && product.getCount() == 1 && !product.hasTag()) {
                    powders.computeIfAbsent(metal, name -> new ArrayList<>()).add(input.getItem());
                }
                all.add(new Blast(input, product, metal, source.getExperience()));
            }
        });
        for (var recipe : all) {
            var item = recipe.feed().getItem();
            if (rules.active(BLASTING) && !furnaces.contains(item) && add(BLASTING, new SmelterRecipe(key(BLASTING, item),
                    rules.costs().get(BLASTING), recipe.experience(), List.of(Ingredient.of(item)), List.of(),
                    List.of(materials.output(recipe.output())), List.of(1F), List.of()))) {
                furnaces.add(item);
            }
            if (!rules.active(MILLING) || recipe.output().hasTag() || recipe.output().getCount() != 1) {
                continue;
            }
            var products = powders.get(recipe.metal());
            if (products == null || products.isEmpty()) {
                continue;
            }
            var owner = id(recipe.output().getItem()).getNamespace();
            var chosen = products.stream().min(Comparator.<Item>comparingInt(dust -> id(dust).getNamespace().equals(owner) ? 0 : 1)
                    .thenComparing(dust -> id(dust).toString())).orElseThrow();
            var dust = materials.output(new ItemStack(chosen));
            int energy = rules.costs().get(MILLING);
            mill(MILLING, recipe.output(), Math.max(1, energy / 2), List.of(dust), List.of(1F));
            if (materials.is(recipe.feed(), "raw_materials", recipe.metal())) {
                mill(MILLING, recipe.feed(), energy, List.of(dust, dust.copy()), List.of(1F, 0.25F));
            } else if (materials.is(recipe.feed(), "ores", recipe.metal())) {
                mill(MILLING, recipe.feed(), energy, List.of(dust.copyWithCount(2), new ItemStack(Items.GRAVEL)), List.of(1F, 0.20F));
            }
        }
    }

    private void sawing(ShapelessRecipe source) {
        var board = source.getResultItem(access);
        if (source.getIngredients().size() != 1 || !source.getIngredients().get(0).isSimple()
                || !plain(board) || !board.is(ItemTags.PLANKS) || board.getCount() * 3 / 2 > board.getMaxStackSize()) {
            return;
        }
        for (var log : source.getIngredients().get(0).getItems()) {
            if (plain(log) && log.getCount() == 1 && log.is(ItemTags.LOGS) && !saws.contains(log.getItem())
                    && add(SAWING, new AdaptiveSawingRecipe(key(SAWING, log.getItem()), IngredientCreatorAccess.item().from(Ingredient.of(log.getItem()), 1),
                    board.copyWithCount(board.getCount() * 3 / 2), new ItemStack(MekanismItems.SAWDUST.get()), 0.25))) {
                saws.add(log.getItem());
            }
        }
    }

    private void packing() {
        var compressed = new java.util.LinkedHashSet<Pack>();
        var unpacked = new HashSet<Pack>();
        for (var recipe : sources) {
            if ((recipe.getClass() != ShapedRecipe.class && recipe.getClass() != ShapelessRecipe.class) || !rules.allows(recipe.getId())) {
                continue;
            }
            var product = recipe.getResultItem(access);
            var inputs = recipe.getIngredients();
            int size = inputs.size();
            if (!plain(product) || product.hasCraftingRemainingItem() || size != 1 && size != 4 && size != 9) {
                continue;
            }
            if (recipe instanceof ShapedRecipe shaped && shaped.getWidth() != shaped.getHeight()) {
                continue;
            }
            if (inputs.stream().anyMatch(input -> input.isEmpty() || !input.isSimple())) {
                continue;
            }
            for (var one : inputs.get(0).getItems()) {
                if (!plain(one) || one.getCount() != 1 || product.is(one.getItem()) || one.hasCraftingRemainingItem()) {
                    continue;
                }
                if (size == 1 && (product.getCount() == 4 || product.getCount() == 9)) {
                    unpacked.add(new Pack(product.getItem(), one.getItem(), product.getCount()));
                } else if (size > 1 && one.getMaxStackSize() >= size && product.getCount() == 1
                        && inputs.stream().allMatch(ingredient -> ingredient.test(one))) {
                    compressed.add(new Pack(one.getItem(), product.getItem(), size));
                }
            }
        }
        var accepted = compressed.stream().filter(unpacked::contains).toList();
        var smallUses = new HashMap<String, Integer>();
        var largeUses = new HashMap<Item, Integer>();
        for (var pair : accepted) {
            smallUses.merge(id(pair.small()) + "/" + pair.count(), 1, Integer::sum);
            largeUses.merge(pair.large(), 1, Integer::sum);
        }
        for (var pair : accepted) {
            // A reversible conversion must have one unique result in both directions.
            if (smallUses.get(id(pair.small()) + "/" + pair.count()) != 1 || largeUses.get(pair.large()) != 1) {
                continue;
            }
            var small = new ItemStack(pair.small(), pair.count());
            var large = new ItemStack(pair.large());
            var forward = pressRecipe(small, large, pair.count() == 4 ? "packing_2x2" : "packing_3x3");
            var reverse = pressRecipe(large, small, "unpacking");
            if (forward == null || reverse == null) {
                continue;
            }
            var pending = List.of(forward, reverse).stream().filter(recipe -> !covered(recipe)).toList();
            // A pack cap or a deliberately claimed ID must not leave only one direction installed.
            if (added.size() + pending.size() <= rules.maxRecipes()
                    && pending.stream().noneMatch(recipe -> originalIds.contains(recipe.getId()) || added.containsKey(recipe.getId()))) {
                pending.forEach(recipe -> add(PACKING, recipe));
            }
        }
    }

    private boolean covered(PressRecipe recipe) {
        var items = recipe.getInputItems();
        return presses.containsKey(new Pair(items.get(0).getItems()[0].getItem(), items.get(1).getItems()[0].getItem()));
    }

    private PressRecipe pressRecipe(ItemStack input, ItemStack output, String mold) {
        var die = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("thermal", "press_" + mold + "_die"));
        if (die == null || die == Items.AIR) {
            return null;
        }
        for (var recipe : presses.getOrDefault(new Pair(input.getItem(), die), List.of())) {
            boolean compatible = recipe.getOutputItems().size() == 1 && recipe.getOutputFluids().isEmpty()
                    && recipe.getInputFluids().isEmpty() && ItemStack.matches(output, recipe.getOutputItems().get(0))
                    && recipe.getOutputItemChances().size() == 1 && Math.abs(recipe.getOutputItemChances().get(0)) == 1
                    && java.util.Arrays.stream(recipe.getInputItems().get(0).getItems()).anyMatch(stack -> ItemStack.matches(stack, input));
            if (!compatible) {
                return null;
            }
        }
        return new PressRecipe(key(PACKING + "/" + mold, input.getItem()), rules.costs().get(PACKING), 0,
                List.of(Ingredient.of(input.copy()), Ingredient.of(die)), List.of(), List.of(output.copy()), List.of(1F), List.of());
    }

    private void alloys() {
        // Only add the dust/ingot alternatives used by the matching 1.21 recipes. Existing machine pairs win.
        alloy("bronze", "copper", 3, "tin", 4);
        alloy("invar", "iron", 2, "nickel", 3);
        alloy("electrum", "gold", 1, "silver", 2);
        alloy("constantan", "copper", 1, "nickel", 2);
    }

    private void alloy(String result, String base, int count, String partner, int yield) {
        List<Item> options = members("ingots", result);
        if (options.isEmpty()) {
            return;
        }
        var output = materials.output(new ItemStack(options.get(0), yield));
        for (boolean firstDust : List.of(false, true)) {
            for (boolean secondDust : List.of(false, true)) {
                if (!firstDust && !secondDust && !result.equals("bronze")) {
                    continue;
                }
                for (var a : members(firstDust ? "dusts" : "ingots", base)) {
                    for (var b : members(secondDust ? "dusts" : "ingots", partner)) {
                        var first = new ItemStack(a, count);
                        var second = new ItemStack(b);
                        if (a == b || a == output.getItem() || b == output.getItem() || alloyExists(first, second)) {
                            continue;
                        }
                        var key = key(ALLOYS + "/" + result + "/" + id(a).getNamespace() + "/" + id(a).getPath(), b);
                        var recipe = new SmelterRecipe(key, rules.costs().get(ALLOYS), 0,
                                List.of(Ingredient.of(first), Ingredient.of(second)), List.of(), List.of(output.copy()), List.of(1F), List.of());
                        if (add(ALLOYS, recipe)) {
                            alloyRecipes.add(recipe);
                        }
                    }
                }
            }
        }
    }

    private boolean alloyExists(ItemStack a, ItemStack b) {
        for (var original : alloyRecipes) {
            var inputs = original.getInputItems();
            if (inputs.size() == 2 && (inputs.get(0).test(a) && inputs.get(1).test(b) || inputs.get(1).test(a) && inputs.get(0).test(b))) {
                return true;
            }
        }
        return false;
    }

    private List<Item> members(String form, String metal) {
        var key = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("forge", form + "/" + metal));
        return ForgeRegistries.ITEMS.tags().getTag(key).stream().filter(item -> plain(item.getDefaultInstance()))
                .sorted(Comparator.comparing(item -> id(item).toString())).toList();
    }

    private void melt(ItemStack feed, FluidStack product) {
        if (!plain(feed) || melts.contains(feed.getItem()) || product.isEmpty() || product.getAmount() > 8000
                || product.hasTag() || product.getFluid() == net.minecraft.world.level.material.Fluids.LAVA) {
            return;
        }
        if (add(MELTING, new CrucibleRecipe(key(MELTING, feed.getItem()), rules.costs().get(MELTING), 0,
                List.of(Ingredient.of(feed.copy())), List.of(), List.of(), List.of(), List.of(product.copy())))) {
            melts.add(feed.getItem());
        }
    }

    private void cast(FluidStack input, Item mold, ItemStack result) {
        var pair = new Cast(input.getFluid(), mold);
        if (input.isEmpty() || input.hasTag() || input.getAmount() > 8000 || casts.contains(pair) || !plain(result) || mold == Items.AIR) {
            return;
        }
        var fluid = ForgeRegistries.FLUIDS.getKey(input.getFluid());
        if (fluid == null) {
            return;
        }
        var key = key(CASTING + "/" + fluid.getNamespace() + "/" + fluid.getPath(), mold);
        if (add(CASTING, new ChillerRecipe(key, rules.costs().get(CASTING), 0,
                List.of(Ingredient.of(mold)), List.of(FluidIngredient.of(input.copy()).setAmount(input.getAmount())), List.of(materials.output(result)),
                List.of(1F), List.of()))) {
            casts.add(pair);
        }
    }
}
