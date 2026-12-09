package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.recipe.OrganicInfusingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class OrganicCatalogueTest {
    @GameTest(template = "phase2", batch = "organicCatalogue", timeoutTicks = 140)
    public static void everyFixedCultureUsesItsOwnWaterEnergyAndHarvest(GameTestHelper test) {
        var crops = new ArrayList<Culture>();
        crops.addAll(group(250, 30, Items.ALLIUM, Items.AZURE_BLUET, Items.BLUE_ORCHID, Items.CORNFLOWER,
                Items.DANDELION, Items.GLOW_BERRIES, Items.GLOW_LICHEN, Items.KELP, Items.LILAC,
                Items.LILY_OF_THE_VALLEY, Items.LILY_PAD, Items.MOSS_BLOCK, Items.MOSS_CARPET, Items.ORANGE_TULIP,
                Items.OXEYE_DAISY, Items.PEONY, Items.PINK_TULIP, Items.POPPY, Items.RED_TULIP, Items.ROSE_BUSH,
                Items.SEA_PICKLE, Items.SUGAR_CANE, Items.SUNFLOWER, Items.TWISTING_VINES, Items.VINE,
                Items.WEEPING_VINES, Items.WHITE_TULIP, Items.WITHER_ROSE));
        crops.addAll(group(375, 45, Items.BRAIN_CORAL, Items.BRAIN_CORAL_FAN, Items.BUBBLE_CORAL,
                Items.BUBBLE_CORAL_FAN, Items.FIRE_CORAL, Items.FIRE_CORAL_FAN, Items.HORN_CORAL, Items.HORN_CORAL_FAN,
                Items.TUBE_CORAL, Items.TUBE_CORAL_FAN));
        crops.addAll(group(375, 15, Items.BROWN_MUSHROOM, Items.RED_MUSHROOM));
        crops.add(new Culture(Items.BAMBOO, 3, 250, 30));
        crops.add(new Culture(Items.CACTUS, 2, 125, 45));
        crops.add(new Culture(Items.NETHER_WART, 2, 250, 45));

        var level = test.getLevel();
        long registered = level.getRecipeManager().getAllRecipesFor(OrganicInfusingRecipe.TYPE.get()).stream()
                .filter(entry -> entry.id().getNamespace().equals("mekenthalpy")
                        && entry.id().getPath().startsWith("organic_infusing/catalog/")).count();
        test.assertTrue(registered == 43 && crops.size() == 43, "Exactly 43 catalogue recipes must be loaded");
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        var origin = new BlockPos(chunk.getMinBlockX() + 4, base.getY() + 192, chunk.getMinBlockZ() + 4);
        var machines = new ArrayList<OrganicInfuserTile>();
        for (int i = 0; i < crops.size(); i++) {
            var crop = crops.get(i);
            var pos = origin.offset(i % 7, 0, i / 7);
            level.setBlockAndUpdate(pos, OrganicInfuserBlocks.BLOCK.get().defaultBlockState());
            var tile = (OrganicInfuserTile) level.getBlockEntity(pos);
            var id = ResourceLocation.fromNamespaceAndPath("mekenthalpy", "organic_infusing/catalog/"
                    + BuiltInRegistries.ITEM.getKey(crop.item()).getPath());
            var rule = (OrganicInfusingRecipe) level.getRecipeManager().byKey(id).orElseThrow().value();
            test.assertTrue(rule.ticks() == 80 && rule.energyPerTick() == crop.rate()
                            && rule.liquid().amount() == crop.water()
                            && ItemStack.matches(rule.harvest(), new ItemStack(crop.item(), crop.count())),
                    "Unexpected authored culture rule " + id);
            feed(test, tile, 0, new ItemStack(crop.item()));
            fill(test, tile, crop.water());
            power(test, tile, 8L * crop.rate());
            machines.add(tile);
        }

        test.runAfterDelay(12, () -> {
            for (int i = 0; i < crops.size(); i++) {
                var crop = crops.get(i);
                var tile = machines.get(i);
                test.assertTrue(tile.progressTicks() == 8 && tile.energy().getEnergy() == 0
                                && tile.liquid().getFluidAmount() == crop.water()
                                && port(test, tile, RelativeSide.LEFT).getStackInSlot(0).is(crop.item())
                                && port(test, tile, RelativeSide.RIGHT).getStackInSlot(0).is(Items.BONE_MEAL)
                                && port(test, tile, RelativeSide.FRONT).getStackInSlot(0).isEmpty(),
                        "The partially paid batch must retain all materials for " + crop.item());
                power(test, tile, 72L * crop.rate());
            }
        });
        test.succeedWhen(() -> {
            for (int i = 0; i < crops.size(); i++) {
                var crop = crops.get(i);
                var tile = machines.get(i);
                test.assertTrue(port(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                                && port(test, tile, RelativeSide.RIGHT).getStackInSlot(0).isEmpty()
                                && tile.liquid().isEmpty() && tile.energy().getEnergy() == 0 && tile.progressTicks() == 0
                                && ItemStack.matches(port(test, tile, RelativeSide.FRONT).getStackInSlot(0),
                                        new ItemStack(crop.item(), crop.count())),
                        "Expected exact settlement for " + crop.item());
            }
        });
    }

    @GameTest(template = "phase2", batch = "organicCatalogue", timeoutTicks = 210)
    public static void factoryMetersMixedCulturesAndKeepsOriginalSamplesAfterSave(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, OrganicInfuserBlocks.Variant.BASIC.block());
        OrganicInfuserTile tile = test.getBlockEntity(pos);
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, EnthalpyItems.SEED_RECOVERY_AUGMENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED,
                "The existing factory specialist must install");
        var crops = List.of(Items.BAMBOO, Items.CACTUS, Items.BRAIN_CORAL);
        var originals = new ArrayList<ItemStack>();
        for (int line = 0; line < crops.size(); line++) {
            var sample = new ItemStack(crops.get(line));
            sample.set(DataComponents.CUSTOM_NAME, Component.literal("Original culture " + line));
            originals.add(sample.copy());
            feed(test, tile, line, sample);
        }
        tile.getInventorySlots(null).get(6).setStack(new ItemStack(Items.CACTUS, 63));
        fill(test, tile, 750);
        test.assertTrue(tile.liquid(0).getFluidAmount() == 250 && tile.liquid(1).getFluidAmount() == 125
                        && tile.liquid(2).getFluidAmount() == 375,
                "The rear port must distribute water according to each line's own recipe");
        power(test, tile, 9_600);

        test.runAfterDelay(90, () -> {
            var output = port(test, tile, RelativeSide.FRONT);
            test.assertTrue(ItemStack.matches(output.getStackInSlot(0), new ItemStack(Items.BAMBOO, 3))
                            && ItemStack.matches(output.getStackInSlot(2), new ItemStack(Items.BRAIN_CORAL, 2))
                            && output.getStackInSlot(1).getCount() == 63 && tile.liquid(1).getFluidAmount() == 125
                            && tile.progressTicks(1) == 0 && tile.energy().getEnergy() == 3_600,
                    "Only the blocked cactus line must retain its water and unpaid energy");
            var level = test.getLevel();
            var saved = tile.saveWithFullMetadata(level.registryAccess());
            var restored = (OrganicInfuserTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(),
                    saved, level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(port(test, restored, RelativeSide.FRONT).extractItem(1, 63, false).getCount() == 63,
                    "The blocked slot must be recoverable from the front after reading the save");
        });
        test.runAfterDelay(180, () -> {
            OrganicInfuserTile restored = test.getBlockEntity(pos);
            var seed = port(test, restored, RelativeSide.LEFT);
            var nutrient = port(test, restored, RelativeSide.RIGHT);
            var output = port(test, restored, RelativeSide.FRONT);
            for (int line = 0; line < crops.size(); line++) {
                test.assertTrue(ItemStack.matches(seed.getStackInSlot(line), originals.get(line))
                                && nutrient.getStackInSlot(line).isEmpty() && restored.liquid(line).isEmpty()
                                && ItemStack.matches(output.getStackInSlot(line),
                                        new ItemStack(crops.get(line), line == 0 ? 3 : 2)),
                        "A factory line must retain its original named culture and harvest only the configured yield");
            }
            test.assertTrue(restored.energy().getEnergy() == 0, "The recovered factory must charge exactly 9,600 J");
            test.succeed();
        });
    }

    private static List<Culture> group(int water, int rate, Item... items) {
        return Arrays.stream(items).map(item -> new Culture(item, 2, water, rate)).toList();
    }

    static IItemHandler port(GameTestHelper test, OrganicInfuserTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "Expected native item port " + side);
        return handler;
    }

    private static void feed(GameTestHelper test, OrganicInfuserTile tile, int line, ItemStack seed) {
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(line, seed, false).isEmpty()
                        && port(test, tile, RelativeSide.RIGHT).insertItem(line, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                "Native seed and nutrient ports must accept the tested culture");
    }

    static void fill(GameTestHelper test, OrganicInfuserTile tile, int water) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(),
                RelativeSide.BACK.getDirection(tile.getDirection()));
        test.assertTrue(port != null && port.fill(new FluidStack(Fluids.WATER, water), FluidAction.EXECUTE) == water,
                "The rear port must accept the measured batch water");
    }

    static void power(GameTestHelper test, OrganicInfuserTile tile, long joules) {
        var port = test.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), Direction.UP);
        int fe = EnergyUnit.FORGE_ENERGY.convertToAsInt(joules);
        test.assertTrue(port != null && port.receiveEnergy(fe, false) == fe && tile.energy().getEnergy() == joules,
                "MEK energy must match the value sent through the top port");
    }

    private record Culture(Item item, int count, int water, int rate) {
    }
}
