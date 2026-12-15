package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.OrganicInfuserBlocks.Variant;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.recipe.OrganicInfusingRecipe;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpycropqa")
@PrefixGameTestTemplate(false)
public final class AutomaticCropTest {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final String DIAMOND = "mysticalagriculture:diamond_seeds";
    private static final String PHANTOM = "mysticalagriculture:phantom_seeds";
    private static final String SCULK = "mysticalagriculture:sculk_seeds";
    private static final String CABBAGE = "farmersdelight:cabbage_seeds";
    private static final String ASPARAGUS = "pamhc2crops:asparagusseeditem";

    private static ItemStack item(String name) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElseThrow().getDefaultInstance();
    }

    private static List<RecipeHolder<OrganicInfusingRecipe>> matches(GameTestHelper test, String seed) {
        var input = item(seed);
        return test.getLevel().getRecipeManager().getAllRecipesFor(OrganicInfusingRecipe.TYPE.get()).stream()
                .filter(r -> !r.value().resumeOnly() && r.value().seed().ingredient().test(input)).toList();
    }

    @GameTest(template = "phase2", batch = "organicCatalog")
    public static void recognizeRealSeedsAndKeepExplicitRecipes(GameTestHelper test) {
        var recipes = test.getLevel().getRecipeManager().getAllRecipesFor(OrganicInfusingRecipe.TYPE.get());
        var counts = recipes.stream().filter(r -> !r.value().resumeOnly() && r.id().getPath().startsWith("organic_infusing/automatic/"))
                .collect(Collectors.groupingBy(r -> r.id().getPath().split("/")[2], Collectors.counting()));
        LogUtils.getLogger().info("MKE_AUTO_CROP_CATALOG {}", counts);
        int enabled = 0;
        int missing = 0;
        for (var seed : BuiltInRegistries.ITEM) {
            var essence = dev.mekenthalpy.integration.mysticalagriculture.MysticalCropAccess.harvest(seed, seed);
            if (essence == null) continue;
            enabled++;
            var key = BuiltInRegistries.ITEM.getKey(seed).toString();
            var found = matches(test, key);
            if (found.size() != 1 || !found.getFirst().value().harvest().is(essence)) {
                missing++;
                LogUtils.getLogger().warn("MKE_MISSING_CROP {} essence={} recipes={}", key, essence, found.size());
            }
        }
        LogUtils.getLogger().info("MKE_MYSTICAL_COVERAGE enabled={} missing={}", enabled, missing);
        test.assertTrue(enabled > 0 && missing == 0, "Every enabled resource seed should have one essence recipe");
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), test.getLevel().registryAccess());
        try {
            for (var holder : recipes) {
                if (holder.value().resumeOnly() || !holder.id().getPath().startsWith("organic_infusing/automatic/")) continue;
                RecipeHolder.STREAM_CODEC.encode(wire, holder);
                var read = RecipeHolder.STREAM_CODEC.decode(wire);
                test.assertTrue(!wire.isReadable() && read.id().equals(holder.id()) && read.value() instanceof OrganicInfusingRecipe restored
                                && restored.retainSeed() && restored.nutrient().isEmpty()
                                && ItemStack.matches(holder.value().harvest(), restored.harvest()),
                        "Recipe sync must preserve harvest and the seed policy for " + holder.id());
                wire.clear();
            }
        } finally {
            wire.release();
        }
        for (var pair : Map.of(DIAMOND, "mysticalagriculture:diamond_essence", "mysticalagriculture:inferium_seeds",
                "mysticalagriculture:inferium_essence", PHANTOM, "mysticalagriculture:phantom_essence",
                SCULK, "mysticalagriculture:sculk_essence", CABBAGE, "farmersdelight:cabbage",
                "farmersdelight:tomato_seeds", "farmersdelight:tomato", "farmersdelight:onion", "farmersdelight:onion",
                ASPARAGUS, "pamhc2crops:asparagusitem", "pamhc2crops:tomatoseeditem", "pamhc2crops:tomatoitem").entrySet()) {
            var result = matches(test, pair.getKey());
            test.assertTrue(result.size() == 1 && ItemStack.matches(result.getFirst().value().harvest(), item(pair.getValue())),
                    "Expected one correct recipe for " + pair + " found " + result);
        }
        var diamond = matches(test, DIAMOND).getFirst().value();
        var cabbage = matches(test, CABBAGE).getFirst().value();
        test.assertTrue(diamond.ticks() == 200 && diamond.energyPerTick() == 500 && diamond.liquid().amount() == 1_000
                && cabbage.ticks() == 80 && cabbage.energyPerTick() == 30, "Authored recipes must retain their own costs");
        var wheat = matches(test, "minecraft:wheat_seeds");
        test.assertTrue(wheat.size() == 1 && !wheat.getFirst().id().getPath().contains("/automatic/")
                && matches(test, "minecraft:stone").isEmpty() && matches(test, "minecraft:diamond").isEmpty(),
                "Never compete with the wheat recipe or grow unrelated blocks and products");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "organicFamilies")
    public static void additionalPlantFamiliesUseTheirActualHarvest(GameTestHelper test) {
        if (ModList.get().isLoaded("croptopia")) {
            checkPair(test, "croptopia:almond_sapling", "croptopia:almond");
            checkPair(test, "croptopia:apple_sapling", "minecraft:apple");
            checkPair(test, "croptopia:asparagus_seed", "croptopia:asparagus");
            test.assertTrue(matches(test, "croptopia:almond_crop").isEmpty(), "Internal fruit blocks must not enter JEI");
        }
        if (ModList.get().isLoaded("pamhc2trees")) {
            checkPair(test, "pamhc2trees:maple_sapling", "pamhc2trees:maplesyrupitem");
            checkPair(test, "pamhc2trees:apple_sapling", "minecraft:apple");
            test.assertTrue(matches(test, "pamhc2trees:pamapple").isEmpty(), "Fruit on a branch is not a new planting input");
        }
        if (ModList.get().isLoaded("herbsandharvest")) {
            checkPair(test, "herbsandharvest:rice", "herbsandharvest:rice_item");
            checkPair(test, "herbsandharvest:corn_kernels", "herbsandharvest:corn");
            checkPair(test, "herbsandharvest:grapes", "herbsandharvest:grapes");
            checkPair(test, "herbsandharvest:pinto_beans", "herbsandharvest:pinto_beans");
            checkPair(test, "herbsandharvest:avocado_fruit_sapling", "herbsandharvest:avocado");
            checkPair(test, "herbsandharvest:cherry_fruit_sapling", "herbsandharvest:cherries");
        }
        if (ModList.get().isLoaded("actuallyadditions")) {
            checkPair(test, "actuallyadditions:flax_seeds", "minecraft:string");
            test.assertTrue(matches(test, "actuallyadditions:empowered_canola_seed").isEmpty(), "Do not grow processed materials");
        }
        if (ModList.get().isLoaded("ars_nouveau")) {
            checkPair(test, "ars_nouveau:sourceberry_bush", "ars_nouveau:sourceberry_bush");
            checkPair(test, "ars_nouveau:bastion_pod", "ars_nouveau:bastion_pod");
            checkPair(test, "ars_nouveau:magebloom_crop", "ars_nouveau:magebloom");
            checkPair(test, "ars_nouveau:blue_archwood_sapling", "ars_nouveau:blue_archwood_log");
        }
        if (ModList.get().isLoaded("oreberriesreplanted")) {
            checkPair(test, "oreberriesreplanted:iron_oreberry_bush", "oreberriesreplanted:iron_oreberry");
            checkPair(test, "oreberriesreplanted:essence_berry_bush", "oreberriesreplanted:essence_berry");
        }
        if (ModList.get().isLoaded("immersiveengineering")) {
            checkPair(test, "immersiveengineering:seed", "immersiveengineering:hemp_fiber");
        }
        var seed = matches(test, ASPARAGUS);
        var edible = matches(test, "pamhc2crops:asparagusitem");
        test.assertTrue(seed.size() == 1 && edible.size() == 1 && seed.getFirst().id().equals(edible.getFirst().id()),
                "The two plantable forms must share one recipe and one JEI page");
        test.succeed();
    }

    private static void checkPair(GameTestHelper test, String seed, String result) {
        var recipes = matches(test, seed);
        test.assertTrue(recipes.size() == 1 && recipes.getFirst().value().harvest().is(item(result).getItem()),
                "Wrong or ambiguous crop match for " + seed + ", expected " + result);
    }

    @GameTest(template = "phase2", batch = "organicOtherCrops")
    public static void inferStagesAndRespectDistinctLootPools(GameTestHelper test) {
        var mods = ModList.get();
        checkPair(test, "farmersdelight:red_mushroom_colony", "minecraft:red_mushroom");
        checkPair(test, "farmersdelight:brown_mushroom_colony", "minecraft:brown_mushroom");
        if (mods.isLoaded("minecolonies")) {
            checkPair(test, "minecolonies:cabbage", "minecolonies:cabbage");
            checkPair(test, "minecolonies:rice", "minecolonies:rice");
        }
        if (mods.isLoaded("sushigocrafting")) checkPair(test, "sushigocrafting:avocado_sapling", "sushigocrafting:avocado");
        if (mods.isLoaded("autumnity")) checkPair(test, "autumnity:foul_berries", "autumnity:foul_berries");
        if (mods.isLoaded("deeperdarker")) checkPair(test, "deeperdarker:bloom_berries", "deeperdarker:bloom_berries");
        if (mods.isLoaded("irregular_implements")) checkPair(test, "irregular_implements:lotus_seeds", "irregular_implements:lotus_blossom");
        if (mods.isLoaded("tropicraft")) checkPair(test, "tropicraft:passionfruit_vine", "tropicraft:passionfruit");
        if (mods.isLoaded("silentgear")) {
            var flax = matches(test, "silentgear:flax_seeds").getFirst().value();
            test.assertTrue(flax.harvest().is(item("silentgear:flax_fiber").getItem())
                    && flax.byproduct().is(item("silentgear:flax_flowers").getItem()) && flax.alternateChance() == 0,
                    "Independent flax pools must both pay out");
        }
        if (mods.isLoaded("biomeswevegone")) {
            checkPair(test, "biomeswevegone:brown_oak_sapling", "minecraft:oak_log");
            checkPair(test, "biomeswevegone:blue_spruce_sapling", "minecraft:spruce_log");
            checkPair(test, "biomeswevegone:white_sakura_sapling", "biomeswevegone:sakura_log");
            var cap = matches(test, "biomeswevegone:white_puffball_spores").getFirst().value();
            test.assertTrue(cap.harvest().is(item("biomeswevegone:white_puffball_cap").getItem())
                    && cap.cultivation().orElseThrow().harvestWeight() == 5_000 && cap.seedReturn().isEmpty(),
                    "The spore roll cannot duplicate the retained input");
        }
        if (mods.isLoaded("stellaris")) checkPair(test, "stellaris:moon_berries", "stellaris:moon_berries");
        if (mods.isLoaded("enchanted")) {
            var source = item("enchanted:snowbell_seeds");
            var recipe = matches(test, "enchanted:snowbell_seeds").getFirst().value();
            test.assertTrue(recipe.alternateChance() == 5_000 && recipe.harvest().is(item("enchanted:icy_needle").getItem())
                    && recipe.byproduct().is(Items.SNOWBALL), "Snowbell payout must be one of its two non-seed products");
            var random = net.minecraft.util.RandomSource.create(9631);
            int snowballs = 0;
            var weights = recipe.yields(dev.mekenthalpy.recipe.OrganicCatalystRecipe.NEUTRAL);
            for (int i = 0; i < 10_000; i++) {
                var roll = recipe.sample(weights, random);
                test.assertTrue(roll.harvest() + roll.byproduct() == 1 && roll.seedReturn() == 0, "Impossible paired draw");
                snowballs += roll.byproduct();
            }
            test.assertTrue(snowballs > 4_700 && snowballs < 5_300, "Unexpected branch distribution");
            test.setBlock(POS, Variant.MACHINE.block());
            OrganicInfuserTile machine = test.getBlockEntity(POS);
            machine.getInventorySlots(null).get(0).setStack(source.copy());
            machine.liquid().setStack(new FluidStack(Fluids.WATER, 250));
            var level = test.getLevel();
            machine.energy().setEnergy(100);
            AddonPowerTest.tick(test, machine);
            var tag = machine.saveWithFullMetadata(level.registryAccess());
            var sample = tag.getCompound("mekenthalpy_organic_infusing_work").getCompound("sample");
            int main = sample.getInt("harvest");
            test.assertTrue(main + sample.getInt("byproduct") == 1, "Missing saved choice");
            var loaded = (OrganicInfuserTile) BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(), tag, level.registryAccess());
            level.setBlockEntity(loaded);
            for (int i = 1; i < 500; i++) {
                loaded.energy().setEnergy(100);
                AddonPowerTest.tick(test, loaded);
            }
            var inventory = loaded.getInventorySlots(null);
            test.assertTrue(inventory.get(2).getCount() == main && inventory.getLast().getCount() == 1 - main
                    && ItemStack.matches(source, inventory.get(0).getStack()), "Restart must not reroll the paid choice");
            LogUtils.getLogger().info("MKE_ORGANIC_EXCLUSIVE main={} alternate={} savedMain={}", 10_000 - snowballs, snowballs, main);
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "organicEachInput")
    public static void runAllAutomaticInputsThroughRealFactoryLanes(GameTestHelper test) {
        record Batch(ItemStack input, OrganicInfusingRecipe recipe) {}
        var cases = new ArrayList<Batch>();
        var inputs = new HashSet<net.minecraft.world.item.Item>();
        var manager = test.getLevel().getRecipeManager();
        for (var holder : manager.getAllRecipesFor(OrganicInfusingRecipe.TYPE.get())) {
            var recipe = holder.value();
            if (recipe.resumeOnly() || !holder.id().getPath().startsWith("organic_infusing/automatic/")) continue;
            for (var stack : recipe.seed().ingredient().getItems()) {
                test.assertTrue(inputs.add(stack.getItem()), "Multiple automatic recipes for " + stack);
                cases.add(new Batch(stack.copyWithCount(1), recipe));
            }
        }
        test.assertTrue(!cases.isEmpty(), "Missing all automatic recipes");
        test.setBlock(POS, Variant.ULTIMATE.block());
        OrganicInfuserTile tile = test.getBlockEntity(POS);
        var level = test.getLevel();
        var seedPort = level.getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                RelativeSide.LEFT.getDirection(tile.getDirection()));
        test.assertTrue(seedPort != null && seedPort.getSlots() == 9, "Missing factory input capability");
        var slots = tile.getInventorySlots(null);
        for (int start = 0; start < cases.size();) {
            // One shared byproduct slot: avoid mixing distinct secondary items in the same fixture.
            int lines = 1;
            while (lines < tile.lineCount() && start + lines < cases.size()
                    && cases.get(start + lines).recipe().byproduct().isEmpty()) lines++;
            for (int i = 0; i < lines; i++) {
                var input = cases.get(start + i).input();
                test.assertTrue(seedPort.insertItem(i, input.copy(), false).isEmpty(), "Seed refused by factory side " + input);
                tile.liquid(i).setStack(new FluidStack(Fluids.WATER, 250));
            }
            for (int tick = 0; tick < 500; tick++) {
                tile.energy().setEnergy(100L * lines);
                AddonPowerTest.tick(test, tile);
                test.assertTrue(tile.energy().getEnergy() == 0, "Incorrect energy bill at batch " + start + " tick " + tick);
            }
            for (int i = 0; i < lines; i++) {
                int index = i == 0 ? 0 : 3 * i + 1;
                var batch = cases.get(start + i);
                var recipe = batch.recipe();
                var result = slots.get(index + 2).getStack();
                var extra = slots.getLast().getStack();
                boolean main = ItemStack.matches(result, recipe.harvest());
                boolean secondary = !recipe.byproduct().isEmpty() && ItemStack.matches(extra, recipe.byproduct());
                boolean valid;
                if (recipe.alternateChance() != 0) {
                    valid = main && extra.isEmpty() || result.isEmpty() && secondary;
                } else {
                    boolean optional = recipe.cultivation().map(c -> c.harvestWeight() < 10_000).orElse(false);
                    valid = (main || optional && result.isEmpty()) && (recipe.byproduct().isEmpty() || secondary);
                }
                test.assertTrue(ItemStack.matches(slots.get(index).getStack(), batch.input()) && tile.liquid(i).isEmpty() && valid,
                        "Mismatched output, seed or liquid for " + batch.input());
                slots.get(index).setStack(ItemStack.EMPTY);
                slots.get(index + 2).setStack(ItemStack.EMPTY);
            }
            slots.getLast().setStack(ItemStack.EMPTY);
            start += lines;
        }
        LogUtils.getLogger().info("MKE_AUTO_REAL_BATCHES inputs={} totalEnergy={} totalWater={}",
                cases.size(), 50_000L * cases.size(), 250L * cases.size());
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "organicFactory")
    public static void threeCropsHarvestInParallelWithWaterAndKeepTheirSeeds(GameTestHelper test) {
        test.setBlock(POS, Variant.BASIC.block());
        OrganicInfuserTile tile = test.getBlockEntity(POS);
        var level = test.getLevel();
        var seeds = List.of(PHANTOM, SCULK, ASPARAGUS);
        var products = List.of("mysticalagriculture:phantom_essence", "mysticalagriculture:sculk_essence", "pamhc2crops:asparagusitem");
        var inlet = level.getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), RelativeSide.LEFT.getDirection(tile.getDirection()));
        for (int i = 0; i < 3; i++) {
            test.assertTrue(inlet != null && inlet.insertItem(i, item(seeds.get(i)), false).isEmpty(), "Automation rejected " + seeds.get(i));
            tile.liquid(i).setStack(new FluidStack(Fluids.WATER, 250));
        }
        long used = 0;
        for (int tick = 0; tick < 500; tick++) {
            if (tick == 213) {
                var loaded = (OrganicInfuserTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(),
                        tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                level.setBlockEntity(loaded);
                tile = loaded;
                test.assertTrue(tile.progressTicks(2) == tick, "Last lane retains paid work");
            }
            tile.energy().setEnergy(300);
            AddonPowerTest.tick(test, tile);
            used += 300 - tile.energy().getEnergy();
        }
        for (int i = 0; i < 3; i++) {
            int slot = i == 0 ? 0 : 3 * i + 1;
            var inventory = tile.getInventorySlots(null);
            test.assertTrue(ItemStack.matches(inventory.get(slot).getStack(), item(seeds.get(i))) && inventory.get(slot + 1).isEmpty()
                    && ItemStack.matches(inventory.get(slot + 2).getStack(), item(products.get(i))) && tile.liquid(i).isEmpty(),
                    "Incorrect output, nutrient, seed or water on " + seeds.get(i) + " output=" + inventory.get(slot + 2).getStack() + " used=" + used);
        }
        test.assertTrue(used == 150_000, "Three batches paid " + used);
        LogUtils.getLogger().info("MKE_AUTO_CROP_FACTORY ticks=500 energy={} water=750 seeds=3", used);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "organicCropsSingle")
    public static void fertilizerIsOptionalAndOutputBackpressurePreservesInputs(GameTestHelper test) {
        test.setBlock(POS, Variant.MACHINE.block());
        OrganicInfuserTile tile = test.getBlockEntity(POS);
        var slots = tile.getInventorySlots(null);
        slots.get(0).setStack(item(PHANTOM));
        slots.get(1).setStack(new ItemStack(Items.BONE_MEAL));
        slots.get(2).setStack(new ItemStack(Items.COAL));
        tile.liquid().setStack(new FluidStack(Fluids.WATER, 250));
        tile.energy().setEnergy(100);
        AddonPowerTest.tick(test, tile);
        test.assertTrue(tile.progressTicks() == 0 && tile.energy().getEnergy() == 100 && tile.liquid().getFluidAmount() == 250
                && slots.get(1).getCount() == 1, "No payment, fertilizer use or progress when the output is blocked");
        slots.get(2).setStack(ItemStack.EMPTY);
        long used = 0;
        for (int tick = 0; tick < 500; tick++) {
            tile.energy().setEnergy(100);
            AddonPowerTest.tick(test, tile);
            used += 100 - tile.energy().getEnergy();
        }
        var product = slots.get(2).getStack();
        test.assertTrue(used == 40_000 && tile.liquid().isEmpty() && ItemStack.matches(slots.get(0).getStack(), item(PHANTOM))
                && product.is(item("mysticalagriculture:phantom_essence").getItem()) && product.getCount() >= 1 && product.getCount() <= 2,
                "Bone meal may enhance a normal batch and must charge the correct amount " + used);
        LogUtils.getLogger().info("MKE_AUTO_CROP_FERTILIZER energy={} output={}", used, product);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "organicReload")
    public static void explicitSeedTagsAndExclusionsWinOnReload(GameTestHelper test) {
        var server = test.getLevel().getServer();
        var original = List.copyOf(server.getPackRepository().getSelectedIds());
        test.setBlock(POS, Variant.MACHINE.block());
        OrganicInfuserTile tile = test.getBlockEntity(POS);
        tile.getInventorySlots(null).get(0).setStack(item(PHANTOM));
        tile.liquid().setStack(new FluidStack(Fluids.WATER, 300));
        tile.energy().setEnergy(2_000);
        AddonPowerTest.tick(test, tile);
        test.assertTrue(tile.progressTicks() == 1, "Prime a real lane and the old recipe index");
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("mke-crop-rules");
        var root = pack.resolve("data/mekenthalpy");
        try {
            Files.createDirectories(root.resolve("recipe/integration/farmersdelight/organic_infusing"));
            Files.createDirectories(pack.resolve("data/c/tags/item/crops"));
            // Remove both the authored cabbage recipe and the usual harvest tag. Its mature
            // block loot table must supply a real fallback, without spawning a crop.
            Files.writeString(root.resolve("recipe/integration/farmersdelight/organic_infusing/cabbage.json"), """
                    {"neoforge:conditions":[{"type":"neoforge:mod_loaded","modid":"absent_crop_test_fixture"}]}""");
            Files.writeString(pack.resolve("data/c/tags/item/crops/cabbage.json"), """
                    {"replace":true,"values":[]}""");
            Files.createDirectories(root.resolve("tags/item"));
            Files.createDirectories(root.resolve("mekenthalpy"));
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"pack_format":48,"description":"MKE organic QA"}}""");
            Files.writeString(root.resolve("tags/item/selected.json"), """
                    {"values":["mysticalagriculture:phantom_seeds"]}""");
            Files.writeString(root.resolve("tags/item/automatic_crop_exclusions.json"), """
                    {"values":["mysticalagriculture:sculk_seeds"]}""");
            Files.writeString(root.resolve("recipe/diamond_test.json"), """
                    {"type":"mekenthalpy:organic_infusing","seed":{"tag":"mekenthalpy:selected","count":1},
                    "nutrient":{"item":"minecraft:bone_meal","count":1},"liquid":{"tag":"minecraft:water","amount":300},
                    "harvest":{"id":"minecraft:coal"},"ticks":35,"energy_per_tick":40}""");
            Files.writeString(root.resolve("mekenthalpy/automatic_crops.json"), """
                    {"water":400,"ticks":100,"energy_per_tick":50}""");
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        var selected = new ArrayList<>(original);
        selected.add("file/mke-crop-rules");
        server.getPackRepository().reload();
        try {
            server.reloadResources(selected).join();
            AddonPowerTest.tick(test, tile);
            test.assertTrue(tile.progressTicks() == 0 && tile.energy().getEnergy() == 1_900
                            && tile.getInventorySlots(null).get(2).isEmpty() && tile.liquid().getFluidAmount() == 300,
                    "Reload invalidates old cached matches and cannot bypass a pack's nutrient");
            var inferred = matches(test, CABBAGE);
            test.assertTrue(inferred.size() == 1 && inferred.getFirst().id().getPath().contains("/automatic/")
                    && ItemStack.matches(inferred.getFirst().value().harvest(), item("farmersdelight:cabbage")),
                    "Infer cabbage from age=7 loot without an authored recipe or crop tag " + inferred);
            var explicit = matches(test, PHANTOM);
            var other = matches(test, ASPARAGUS).getFirst().value();
            test.assertTrue(explicit.size() == 1 && explicit.getFirst().value().harvest().is(Items.COAL)
                    && explicit.getFirst().value().nutrient().isPresent() && matches(test, SCULK).isEmpty()
                    && other.ticks() == 100 && other.liquid().amount() == 400 && other.energyPerTick() == 50, "Reload priority and tuning " + explicit + " exclusions=" + matches(test, SCULK) + " options=" + other);
            try {
                Files.writeString(root.resolve("mekenthalpy/automatic_crops.json"), """
                        {"enabled":false}""");
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            server.reloadResources(selected).join();
            test.assertTrue(matches(test, ASPARAGUS).isEmpty() && matches(test, PHANTOM).size() == 1
                    && matches(test, DIAMOND).size() == 1, "Disabling automatic recipes must leave authored recipes available");
        } finally {
            server.reloadResources(original).join();
        }
        test.assertTrue(matches(test, PHANTOM).size() == 1 && matches(test, SCULK).size() == 1
                && matches(test, ASPARAGUS).getFirst().value().ticks() == 500, "Restore without duplicate recipes");
        test.succeed();
    }
}
