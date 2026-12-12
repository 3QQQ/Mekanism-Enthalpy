package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.api.math.FloatingLong;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThermalMaterialsGameTest {
    @GameTest(template = "empty")
    public static void commonMaterialsHaveOneCookingRecipePerSourceItem(GameTestHelper test) {
        for (var metal : List.of(new Metal("bronze", "mekanism:ingot_bronze", "thermal:bronze_ingot", .35F),
                new Metal("tin", "mekanism:ingot_tin", "thermal:tin_ingot", .3F),
                new Metal("lead", "mekanism:ingot_lead", "thermal:lead_ingot", .3F),
                new Metal("iron", "minecraft:iron_ingot", "minecraft:iron_ingot", .35F),
                new Metal("copper", "minecraft:copper_ingot", "minecraft:copper_ingot", .35F),
                new Metal("gold", "minecraft:gold_ingot", "minecraft:gold_ingot", .5F),
                new Metal("netherite", "minecraft:netherite_ingot", "minecraft:netherite_ingot", 1F))) {
            String dusts = "dusts/" + metal.name();
            var mek = item("mekanism:dust_" + metal.name());
            var thermal = item("thermal:" + metal.name() + "_dust");
            shared(test, dusts, mek, thermal);
            cooks(test, mek, metal.mekIngot(), metal.dustXp());
            cooks(test, thermal, metal.thermalIngot(), 0);
        }
        for (String metal : List.of("tin", "lead")) {
            String maker = "mekanism:ingot_" + metal;
            String thermalIngot = "thermal:" + metal + "_ingot";
            var mekRaw = item("mekanism:raw_" + metal);
            var thermalRaw = item("thermal:raw_" + metal);
            shared(test, "raw_materials/" + metal, mekRaw, thermalRaw);
            cooks(test, mekRaw, maker, .6F);
            cooks(test, thermalRaw, thermalIngot, .7F);
            for (String prefix : List.of("", "deepslate_")) {
                var mekOre = item("mekanism:" + prefix + metal + "_ore");
                var thermalOre = item("thermal:" + prefix + metal + "_ore");
                shared(test, "ores/" + metal, mekOre, thermalOre);
                cooks(test, mekOre, maker, .6F);
                cooks(test, thermalOre, thermalIngot, metal.equals("tin") ? .6F : .8F);
            }
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void occultismAndThermalKeepEachSourcesCookingResults(GameTestHelper test) {
        if (ModList.get().isLoaded("occultism")) {
            for (String metal : List.of("iron", "copper", "gold")) {
                cooks(test, item("occultism:" + metal + "_dust"), "minecraft:" + metal + "_ingot", .7F);
            }
            for (String input : List.of("silver_dust", "raw_silver", "silver_ore", "silver_ore_deepslate")) {
                cooks(test, item("occultism:" + input), "occultism:silver_ingot", .7F);
            }
            System.out.println("MKE_OCCULTISM_COOKING_OK native dust, raw silver and both ores");
        }
        cooks(test, item("thermal:silver_dust"), "thermal:silver_ingot", 0);
        cooks(test, item("thermal:raw_silver"), "thermal:silver_ingot", .7F);
        cooks(test, item("thermal:silver_ore"), "thermal:silver_ingot", 1);
        cooks(test, item("thermal:deepslate_silver_ore"), "thermal:silver_ingot", 1);
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void disassemblyKeepsOriginalProductsAndPackingAcceptsMixedSources(GameTestHelper test) {
        for (String metal : List.of("bronze", "lead", "tin")) {
            var mekIngot = item("mekanism:ingot_" + metal);
            var thermalIngot = item("thermal:" + metal + "_ingot");
            var mekNugget = item("mekanism:nugget_" + metal);
            var thermalNugget = item("thermal:" + metal + "_nugget");
            var mekBlock = item("mekanism:block_" + metal);
            var thermalBlock = item("thermal:" + metal + "_block");
            shared(test, "ingots/" + metal, mekIngot, thermalIngot);
            shared(test, "nuggets/" + metal, mekNugget, thermalNugget);
            shared(test, "storage_blocks/" + metal, mekBlock, thermalBlock);
            crafts(test, single(mekIngot), mekNugget.copyWithCount(9));
            crafts(test, single(thermalIngot), thermalNugget.copyWithCount(9));
            crafts(test, single(mekBlock), mekIngot.copyWithCount(9));
            crafts(test, single(thermalBlock), thermalIngot.copyWithCount(9));
            crafts(test, packed(mekIngot, thermalIngot), thermalBlock);
            crafts(test, packed(thermalIngot, mekIngot), mekBlock);
            crafts(test, packed(mekNugget, thermalNugget), thermalIngot);
            crafts(test, packed(thermalNugget, mekNugget), mekIngot);
            if (!metal.equals("bronze")) {
                var mekRaw = item("mekanism:raw_" + metal);
                var thermalRaw = item("thermal:raw_" + metal);
                var mekRawBlock = item("mekanism:block_raw_" + metal);
                var thermalRawBlock = item("thermal:raw_" + metal + "_block");
                shared(test, "storage_blocks/raw_" + metal, mekRawBlock, thermalRawBlock);
                crafts(test, single(mekRawBlock), mekRaw.copyWithCount(9));
                crafts(test, single(thermalRawBlock), thermalRaw.copyWithCount(9));
                crafts(test, packed(mekRaw, thermalRaw), thermalRawBlock);
                crafts(test, packed(thermalRaw, mekRaw), mekRawBlock);
            }
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void twoActualMachinesUseDisjointCookingRecipes(GameTestHelper test) {
        var mekPos = new BlockPos(0, 1, 0);
        var thermalPos = new BlockPos(2, 1, 0);
        var smelter = (TileEntityEnergizedSmelter) CrossSmelterGameTest.place(test, mekPos, ThermalEndpoints.ENERGIZED_SMELTER);
        var thermalFeed = item("thermal:raw_lead");
        var mekFeed = item("mekanism:raw_tin");
        smelter.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow().setStack(thermalFeed);
        var nativeOutput = smelter.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow();
        var nativeBudget = smelter.getEnergyContainer().getEnergyPerTick().multiply(smelter.getTicksRequired());
        smelter.getEnergyContainer().setEnergy(nativeBudget);

        test.setBlock(thermalPos, RedstoneFactoryBlock.BLOCK.get());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(thermalPos);
        var inventory = factory.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        var plan = RedstoneFactoryThermal.find(mekFeed);
        test.assertTrue(plan != null && plan.products().size() == 1 && ItemStack.matches(plan.products().get(0).stack(), expected(item("mekanism:ingot_tin")))
                        && inventory.insertItem(0, mekFeed, false).isEmpty(), "The Thermal recipe index must accept the MEK material with its expected result, got " + plan);
        var thermalEnergy = factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        test.assertTrue(thermalEnergy.receiveEnergy(plan.energy(), false) == plan.energy(), "The factory must be fed its exact recipe budget");
        test.runAfterDelay(smelter.getTicksRequired() + 8, () -> {
            test.assertTrue(ItemStack.matches(nativeOutput.getStack(), expected(item("thermal:lead_ingot")))
                            && ItemStack.matches(inventory.getStackInSlot(3), expected(item("mekanism:ingot_tin")))
                            && smelter.getEnergyContainer().getEnergy().isZero() && factory.energy() == 0,
                    "An MEK machine and a Thermal factory must process the opposite mod's materials with no duplicate batch or unpaid energy");
            System.out.println("MKE_PHASE7_MATERIALS mekanism=" + nativeOutput.getStack() + " thermal=" + inventory.getStackInSlot(3));
            test.succeed();
        });
    }

    private static ItemStack expected(ItemStack stack) {
        if (!ModList.get().isLoaded("almostunified")) {
            return stack;
        }
        try {
            Object runtime = Class.forName("com.almostreliable.unified.AlmostUnified").getMethod("getRuntime").invoke(null);
            Object map = ((java.util.Optional<?>) Class.forName("com.almostreliable.unified.AlmostUnifiedRuntime")
                    .getMethod("getReplacementMap").invoke(runtime)).orElseThrow();
            Object result = map.getClass().getMethod("getReplacementForItem", ResourceLocation.class)
                    .invoke(map, ForgeRegistries.ITEMS.getKey(stack.getItem()));
            return result instanceof ResourceLocation name ? item(name.toString()).copyWithCount(stack.getCount()) : stack;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot verify the live Almost Unified preference", error);
        }
    }

    private static ItemStack item(String id) {
        var product = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (product == null) {
            throw new IllegalStateException("Missing fixture item " + id);
        }
        return new ItemStack(product);
    }

    private static void shared(GameTestHelper test, String tag, ItemStack mek, ItemStack thermal) {
        var key = TagKey.create(Registries.ITEM, ResourceLocation.tryParse("forge:" + tag));
        test.assertTrue(mek.is(key) && thermal.is(key), "Both material variants must belong to Forge's shared tag " + tag);
    }

    private static void cooks(GameTestHelper test, ItemStack input, String output, float experience) {
        cooking(test, RecipeType.SMELTING, input, output, experience, 200);
        cooking(test, RecipeType.BLASTING, input, output, experience, 100);
    }

    private static <T extends AbstractCookingRecipe> void cooking(GameTestHelper test, RecipeType<T> type, ItemStack input, String output,
                                                                    float experience, int ticks) {
        var level = test.getLevel();
        var matches = level.getRecipeManager().getRecipesFor(type, new SimpleContainer(input), level);
        test.assertTrue(matches.size() == 1, "Expected one " + type + " recipe for " + input + ", saw " + matches.stream().map(AbstractCookingRecipe::getId).toList());
        var found = matches.get(0);
        if (ModList.get().isLoaded("almostunified") && ModList.get().isLoaded("occultism")
                && ForgeRegistries.ITEMS.getKey(input.getItem()).getNamespace().equals("thermal")
                && found.getId().getNamespace().equals("occultism") && found.getId().getPath().endsWith("_ingot_from_dust")) {
            // AU's default HigherRule merges equivalent raw tags before the recipe manager sees them.
            // The retained Occultism dust recipe is worth 0.7 XP, including the unified Thermal input.
            experience = 0.7F;
            System.out.println("MKE_AU_HIGHER_RULE input=" + input + " source=" + found.getId());
        }
        test.assertTrue(ItemStack.matches(found.getResultItem(level.registryAccess()), expected(item(output)))
                        && Float.compare(found.getExperience(), experience) == 0 && found.getCookingTime() == ticks,
                "Recipe for " + input + " must preserve its own expected output, experience and duration. Expected "
                        + expected(item(output)) + " / " + experience + " actual " + found.getResultItem(level.registryAccess()) + " / " + found.getExperience() + " source " + found.getId());
    }

    static TransientCraftingContainer inventory() {
        return new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        }, 3, 3);
    }

    private static TransientCraftingContainer single(ItemStack input) {
        var grid = inventory();
        grid.setItem(0, input);
        return grid;
    }

    private static TransientCraftingContainer packed(ItemStack outside, ItemStack center) {
        var grid = inventory();
        for (int slot = 0; slot < 9; slot++) {
            grid.setItem(slot, (slot == 4 ? center : outside).copy());
        }
        return grid;
    }

    private static void crafts(GameTestHelper test, TransientCraftingContainer grid, ItemStack output) {
        var level = test.getLevel();
        var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
        test.assertTrue(matches.size() == 1 && ItemStack.matches(matches.get(0).assemble(grid, level.registryAccess()), expected(output)),
                "Expected one stock packing or disassembly recipe with output " + output + ", saw " + matches.stream().map(r -> r.getId()).toList());
    }

    private record Metal(String name, String mekIngot, String thermalIngot, float dustXp) { }
}
