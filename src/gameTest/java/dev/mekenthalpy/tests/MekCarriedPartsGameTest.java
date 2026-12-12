package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import java.util.List;
import mekanism.api.NBTConstants;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.inventory.BinMekanismInventory;
import mekanism.common.registries.MekanismGases;
import mekanism.common.registries.MekanismInfuseTypes;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekCarriedPartsGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void equippedStorageSurvivesNativeCrafting(GameTestHelper test) {
        verifyStorage(test, "mekanism", "basic", "advanced");
        if (ModList.get().isLoaded("mekanism_extras")) {
            verifyStorage(test, "mekanism_extras", "absolute", "supreme");
            verifyBin(test, "mekanism:ultimate_bin", "mekanism_extras:bin/absolute");
            verifyCappedStorage(test);
        }
        if (ModList.get().isLoaded("evolvedmekanism")) {
            verifyStorage(test, "evolvedmekanism", "overclocked", "quantum");
            if (ModList.get().isLoaded("mekanismgenerators")) {
                verifyEnergy(test, "evolvedmekanism:overclocked_lunar_generator",
                        "evolvedmekanism:lunar_generators/quantum_generator", false);
            }
        }
        System.out.println("MKE_CARRIED_STORAGE_OK native crafting, item capabilities, retained charge and stocks");
        test.succeed();
    }

    private static void verifyCappedStorage(GameTestHelper test) {
        var bin = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ResourceLocation.parse("mekanism_extras:infinite_bin"));
        var slot = bin.getInventorySlots(null).get(0);
        int nativeLimit = slot.getLimit(new ItemStack(Items.STONE));
        var parts = MekComponentHostGameTest.install(test, bin, false);
        slot.setStack(new ItemStack(Items.STONE, nativeLimit));
        test.assertTrue(!parts.remove(0).isEmpty() && slot.getCount() == nativeLimit,
                "A bin at its original capacity must allow removal even at Integer.MAX_VALUE");

        var tank = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ResourceLocation.parse("mekanism_extras:infinite_fluid_tank"));
        var water = tank.getFluidTanks(null).get(0);
        int original = water.getCapacity();
        var tankParts = MekComponentHostGameTest.install(test, tank, false);
        if (water.getCapacity() > original) {
            water.setStack(new FluidStack(Fluids.WATER, original + 1));
            test.assertTrue(tankParts.remove(0).isEmpty(), "An extra mB prevents removing the component");
        }
        water.setStack(new FluidStack(Fluids.WATER, original));
        test.assertTrue(!tankParts.remove(0).isEmpty() && water.getFluidAmount() == original,
                "A saturated tank retains all water at its original capacity");
        System.out.println("MKE_CARRIED_SATURATION_OK bin=" + nativeLimit + " fluid=" + original);
    }

    private static void verifyStorage(GameTestHelper test, String mod, String from, String to) {
        String prefix = mod + ":" + from + "_";
        verifyEnergy(test, prefix + "energy_cube", mod + ":energy_cube/" + to, true);
        var tank = place(test, prefix + "fluid_tank");
        var fluid = tank.getFluidTanks(null).get(0);
        int capacity = fluid.getCapacity();
        fluid.setStack(new FluidStack(Fluids.WATER, capacity - 1));
        var drop = harvest(test, tank);
        var held = drop.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(IllegalStateException::new);
        test.assertTrue(held.getTankCapacity(0) == capacity, "The carried fluid tank has its expanded capacity");
        var upgraded = craftAndPlace(test, tank, drop, mod + ":fluid_tank/" + to);
        var water = upgraded.getFluidTanks(null).get(0);
        test.assertTrue(water.getFluid().getFluid() == Fluids.WATER && water.getFluidAmount() == capacity - 1,
                "Retain the entire fluid stock in " + mod);

        var chemical = place(test, prefix + "chemical_tank");
        var gas = chemical.getGasTanks(null).get(0);
        long gasCapacity = gas.getCapacity();
        gas.setStack(MekanismGases.HYDROGEN.getStack(gasCapacity - 1));
        var gasDrop = harvest(test, chemical);
        test.assertTrue(gasDrop.getCapability(Capabilities.GAS_HANDLER).orElseThrow(IllegalStateException::new).getTankCapacity(0) == gasCapacity,
                "The carried chemical tank has its expanded capacity");
        var next = craftAndPlace(test, chemical, gasDrop, mod + ":chemical_tank/" + to);
        var hydrogen = next.getGasTanks(null).get(0);
        test.assertTrue(hydrogen.getType() == MekanismGases.HYDROGEN.getChemical() && hydrogen.getStored() == gasCapacity - 1,
                "Retain the entire chemical stock in " + mod);
        verifyBin(test, prefix + "bin", mod + ":bin/" + to);
        System.out.println("MKE_CARRIED_STORAGE_FAMILY " + mod);
    }

    private static void verifyEnergy(GameTestHelper test, String from, String recipeId, boolean cube) {
        var tile = place(test, from);
        var container = tile.getEnergyContainers(null).get(0);
        var expected = container.getMaxEnergy().multiply(0.8);
        container.setEnergy(expected);
        var donor = harvest(test, tile);
        if (cube) {
            var item = donor.getCapability(Capabilities.STRICT_ENERGY).orElseThrow(IllegalStateException::new);
            test.assertTrue(item.getEnergy(0).equals(expected) && item.getMaxEnergy(0).equals(container.getMaxEnergy()),
                    "Match the original energy capacity in item form");
        }
        var upgraded = craftAndPlace(test, tile, donor, recipeId);
        var output = upgraded.getEnergyContainers(null).get(0);
        test.assertTrue(output.getEnergy().equals(expected) && output.getEnergy().smallerOrEqual(output.getMaxEnergy()),
                "The crafted " + recipeId + " must retain the exact charge, got " + output.getEnergy() + " for " + expected);
        System.out.println("MKE_CARRIED_CHARGE " + from + " " + expected + " -> " + output.getEnergy());
    }

    private static void verifyBin(GameTestHelper test, String from, String recipeId) {
        var bin = place(test, from);
        var slot = bin.getInventorySlots(null).get(0);
        int limit = slot.getLimit(new ItemStack(Items.STONE));
        slot.setStack(new ItemStack(Items.STONE, limit - 1));
        var tag = slot.serializeNBT();
        tag.put(NBTConstants.LOCK_STACK, new ItemStack(Items.STONE).serializeNBT());
        slot.deserializeNBT(tag);
        var drop = harvest(test, bin);
        var inventory = BinMekanismInventory.create(drop);
        if (inventory != null) {
            test.assertTrue(inventory.getBinSlot().getLimit(new ItemStack(Items.STONE)) == limit, "Carried bin capacity");
        }
        var upgraded = craftAndPlace(test, bin, drop, recipeId);
        var result = upgraded.getInventorySlots(null).get(0);
        test.assertTrue(result.getCount() == limit - 1 && result.getStack().is(Items.STONE)
                        && ItemStack.of(result.serializeNBT().getCompound(NBTConstants.LOCK_STACK)).is(Items.STONE),
                "Crafting retains the oversized stock and original bin lock on " + recipeId);
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rejectConflictingPartsAndKeepChargedIngredients(GameTestHelper test) {
        var cube = place(test, "mekanism:basic_energy_cube");
        var energy = cube.getEnergyContainers(null).get(0);
        var charge = energy.getMaxEnergy().multiply(0.8);
        energy.setEnergy(charge);
        var donor = harvest(test, cube);
        var recipe = recipe(test, "mekanism:energy_cube/advanced");
        var grid = grid(recipe, donor);
        var tablet = grid.getItem(1);
        test.assertTrue(tablet.is(MekanismItems.ENERGY_TABLET.get()), "Use the native charged tablet ingredient");
        StorageUtils.getEnergyContainer(tablet, 0).setEnergy(FloatingLong.create(1234));
        var result = recipe.assemble(grid, test.getLevel().registryAccess());
        test.assertTrue(StorageUtils.getStoredEnergyFromNBT(result).equals(charge.add(1234)),
                "Add the tablet charge exactly once, even above the next tier's bare capacity");
        var incompatible = recipe(test, "mekanism:induction/cell/basic");
        var otherGrid = grid(incompatible, donor);
        test.assertTrue(!incompatible.matches(otherGrid, test.getLevel()) && incompatible.assemble(otherGrid, test.getLevel().registryAccess()).isEmpty(),
                "The incompatible result cannot consume installed Thermal parts");
        var plain = grid(incompatible, new ItemStack(cube.getBlockState().getBlock()));
        test.assertTrue(incompatible.matches(plain, test.getLevel()), "The native recipe works with a bare device");
        if (ModList.get().isLoaded("mekanismgenerators")) {
            var panel = place(test, "mekanismgenerators:solar_generator");
            var solarPart = harvest(test, panel);
            var advanced = recipe(test, "mekanismgenerators:generator/advanced_solar");
            var panels = grid(advanced, solarPart);
            test.assertTrue(!advanced.matches(panels, test.getLevel()) && advanced.assemble(panels, test.getLevel().registryAccess()).isEmpty(),
                    "One output cannot take four installed sets of parts");
            for (int index : List.of(2, 3, 5)) {
                panels.setItem(index, new ItemStack(panel.getBlockState().getBlock()));
            }
            var single = advanced.assemble(panels, test.getLevel().registryAccess());
            test.assertTrue(advanced.matches(panels, test.getLevel()) && !single.isEmpty() && BlockItem.getBlockEntityData(single) != null,
                    "One equipped solar panel can contribute its parts to an advanced panel");
        }
        System.out.println("MKE_CARRIED_INPUTS_OK charged tablets and incompatible or duplicate donors");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void overCapacityProcessorsKeepPartsOnPickup(GameTestHelper test) {
        var processor = place(test, "mekanism:energized_smelter");
        var energy = processor.getEnergyContainers(null).get(0);
        var capacity = energy.getMaxEnergy().copy();
        var charge = capacity.multiply(0.8);
        energy.setEnergy(charge);
        var restored = replace(test, processor, harvest(test, processor));
        var stored = restored.getEnergyContainers(null).get(0);
        test.assertTrue(stored.getEnergy().equals(charge) && stored.getMaxEnergy().equals(capacity),
                "Keep the placed processor within its energy capacity");
        var parts = MachineParts.get(restored);
        var componentLimit = capacity.divide(6);
        stored.setEnergy(componentLimit.add(1));
        test.assertTrue(parts.remove(1).isEmpty(), "One extra joule must prevent removing the coil");
        stored.setEnergy(componentLimit);
        test.assertTrue(!parts.remove(1).isEmpty() && stored.getEnergy().equals(stored.getMaxEnergy()),
                "At the exact reduced capacity removal must leave the processor full");
        if (ModList.get().isLoaded("evolvedmekanism")) {
            var alloyer = place(test, "evolvedmekanism:fluid_alloyer");
            var tank = alloyer.getFluidTanks(null).get(3);
            int amount = tank.getCapacity() - 1;
            var metal = ForgeRegistries.FLUIDS.getValue(ResourceLocation.parse("evolvedmekanism:molten_signalum"));
            tank.setStackUnchecked(new FluidStack(metal, amount));
            var placed = replace(test, alloyer, harvest(test, alloyer));
            var output = placed.getFluidTanks(null).get(3);
            test.assertTrue(output.getFluidAmount() == amount && output.getCapacity() > amount && output.getFluid().getFluid() == metal,
                    "Retain the original fluid above the bare output capacity");
        }
        if (ModList.get().isLoaded("mekanism_extras")) {
            var factory = place(test, "mekanism_extras:absolute_infusing_factory");
            var infusion = factory.getInfusionTanks(null).get(0);
            long amount = infusion.getCapacity() - 1;
            infusion.setStack(MekanismInfuseTypes.CARBON.getStack(amount));
            var placed = replace(test, factory, harvest(test, factory));
            var stock = placed.getInfusionTanks(null).get(0);
            test.assertTrue(stock.getStored() == amount && stock.getCapacity() > amount, "Do not strand chemical contents above capacity");
        }
        System.out.println("MKE_CARRIED_PROCESSORS_OK charge, fluid and chemicals with no duplicate drops");
        test.succeed();
    }

    private static TileEntityMekanism place(GameTestHelper test, String device) {
        test.setBlock(POS, Blocks.AIR);
        var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ResourceLocation.parse(device));
        MekComponentHostGameTest.install(test, tile, MachineParts.get(tile).slots() == 2);
        return tile;
    }

    static ItemStack harvest(GameTestHelper test, TileEntityMekanism tile) {
        var drops = Block.getDrops(tile.getBlockState(), test.getLevel(), tile.getBlockPos(), tile,
                RedstoneFactoryGameTest.nearby(test), new ItemStack(Items.DIAMOND_PICKAXE));
        test.assertTrue(drops.size() == 1 && drops.get(0).is(tile.getBlockState().getBlock().asItem())
                        && BlockItem.getBlockEntityData(drops.get(0)) != null,
                "Expect one equipped device and no duplicate loose parts for " + tile.getBlockState());
        return drops.get(0);
    }

    private static CraftingRecipe recipe(GameTestHelper test, String recipeId) {
        return (CraftingRecipe) test.getLevel().getRecipeManager().byKey(ResourceLocation.parse(recipeId)).orElseThrow();
    }

    private static TransientCraftingContainer grid(CraftingRecipe recipe, ItemStack donor) {
        var grid = ThermalMaterialsGameTest.inventory();
        var ingredients = recipe.getIngredients();
        for (int index = 0; index < ingredients.size(); index++) {
            var ingredient = ingredients.get(index);
            if (!ingredient.isEmpty()) {
                grid.setItem(index, ingredient.test(donor) ? donor.copy() : ingredient.getItems()[0].copy());
            }
        }
        return grid;
    }

    static TileEntityMekanism craftAndPlace(GameTestHelper test, TileEntityMekanism tile, ItemStack donor, String recipeId) {
        var recipe = recipe(test, recipeId);
        var grid = grid(recipe, donor);
        var level = test.getLevel();
        test.assertTrue(recipe.matches(grid, level), "The actual crafting recipe accepts the equipped " + recipeId);
        var output = recipe.assemble(grid, level.registryAccess());
        test.assertTrue(output.is(recipe.getResultItem(level.registryAccess()).getItem()),
                "Craft " + recipeId + " with the equipped device, got " + output);
        test.assertTrue(ItemStack.matches(grid.getItem(4), donor), "Preserve the source while previewing " + recipeId);
        return replace(test, tile, output);
    }

    private static TileEntityMekanism replace(GameTestHelper test, TileEntityMekanism tile, ItemStack item) {
        var parts = MachineParts.get(tile).serializeNBT();
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var context = new DirectionalPlaceContext(level, pos, Direction.UP, item, Direction.UP);
        test.assertTrue(((BlockItem) item.getItem()).place(context).consumesAction(), "Place the carried device");
        var placed = (TileEntityMekanism) level.getBlockEntity(pos);
        test.assertTrue(placed != null && MachineParts.get(placed).serializeNBT().equals(parts), "Restore the exact Thermal parts");
        return placed;
    }
}
