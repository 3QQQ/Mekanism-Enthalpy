package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.DynamoFuelRecipe;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class AdvancedDynamoIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "phase2", timeoutTicks = 900)
    public static void mintingFeedsBothMetalsThroughAnActualMekanismTransporter(GameTestHelper test) {
        var dynamo = placeDynamo(test, CombustionDynamoBlocks.Variant.COIN);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var left = RelativeSide.LEFT.getDirection(dynamo.getDirection());
        var pressPos = pos.relative(left, 2);
        level.setBlockAndUpdate(pressPos, Attribute.setFacing(SolidProcessorBlocks.Variant.PRESS.block().defaultBlockState(), left.getOpposite()));
        var press = (SolidProcessorTile) level.getBlockEntity(pressPos);
        var pressInput = level.getCapability(Capabilities.ItemHandler.BLOCK, pressPos, RelativeSide.LEFT.getDirection(press.getDirection()));
        var coinInput = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, left);
        test.assertTrue(coinInput != null && pressInput != null
                        && coinInput.insertItem(0, new ItemStack(Items.COPPER_INGOT), false).is(Items.COPPER_INGOT)
                        && coinInput.insertItem(0, new ItemStack(Items.GOLD_INGOT), false).is(Items.GOLD_INGOT)
                        && pressInput.insertItem(0, new ItemStack(Items.COPPER_INGOT), false).isEmpty(),
                "The dynamo must require minted coins and the press's native side must accept copper");
        var die = EnthalpyItems.COIN_DIE.toStack();
        press.getInventorySlots(null).get(3).setStack(die.copy());
        press.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
        level.setBlockAndUpdate(pos.relative(left), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
        press.energy().setEnergy(4_000);
        long initialEnergy = dynamo.energy().getMaxEnergy() - 40;
        dynamo.energy().setEnergy(initialEnergy);

        test.runAfterDelay(170, () -> {
            var coinStack = dynamo.getInventorySlots(null).getFirst().getStack();
            test.assertTrue(ItemStack.matches(coinStack, EnthalpyItems.COPPER_COIN.toStack(3))
                            && press.getInventorySlots(null).get(1).isEmpty() && press.energy().getEnergy() == 2_400
                            && dynamo.energy().getEnergy() == 32_000 && dynamo.burnRemaining() == 49,
                    "One pressed ingot must yield four transported coins, exactly one paid before capacity stalls the burn");
            var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
            test.assertTrue(restored.burnRemaining() == 49
                            && ItemStack.matches(restored.getInventorySlots(null).getFirst().getStack(), EnthalpyItems.COPPER_COIN.toStack(3)),
                    "The region must restore both unburnt coins and the already-consumed coin's burn");
            var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, restored);
            test.runAfterDelay(345, () -> {
                test.assertTrue(cube.getEnergyContainer().getEnergy() == initialEnergy + 8_000
                                && restored.burnRemaining() == 0 && restored.getInventorySlots(null).getFirst().isEmpty(),
                        "Four copper coins must contribute exactly 8000 J to the wire");
                test.assertTrue(pressInput.insertItem(0, new ItemStack(Items.GOLD_INGOT), false).isEmpty(),
                        "The same press and mint die must accept gold for the next batch");
                test.runAfterDelay(355, () -> {
                    test.assertTrue(cube.getEnergyContainer().getEnergy() == initialEnergy + 8_000 + 19_200
                                    && press.energy().getEnergy() == 0 && press.getInventorySlots(null).get(1).isEmpty()
                                    && ItemStack.matches(press.getInventorySlots(null).get(3).getStack(), die)
                                    && restored.getInventorySlots(null).getFirst().isEmpty() && restored.burnRemaining() == 0,
                            "Four gold coins must contribute exactly 19200 J, using the same reusable die and actual metal");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 185)
    public static void pressingFactoryKeepsWholeCoinBatchesAndOneActiveRecipe(GameTestHelper test) {
        test.setBlock(MACHINE, SolidProcessorBlocks.Variant.BASIC_PRESSING.block());
        SolidProcessorTile press = test.getBlockEntity(MACHINE);
        var slots = press.getInventorySlots(null);
        slots.getFirst().setStack(new ItemStack(Items.COPPER_INGOT));
        slots.get(1).setStack(EnthalpyItems.COPPER_COIN.toStack(62));
        slots.get(3).setStack(EnthalpyItems.COIN_DIE.toStack());
        slots.get(4).setStack(new ItemStack(Items.COPPER_INGOT));
        slots.get(6).setStack(new ItemStack(Items.GOLD_INGOT));
        press.energy().setEnergy(5_600);
        test.runAfterDelay(10, () -> {
            test.assertTrue(press.progressTicks(0) == 0 && press.progressTicks(1) > 0 && press.progressTicks(2) == 0,
                    "Copper must use the available column; gold waits until the active recipe has settled");
            test.runAfterDelay(100, () -> {
                test.assertTrue(slots.getFirst().getStack().is(Items.COPPER_INGOT) && slots.get(1).getCount() == 62
                                && ItemStack.matches(slots.get(5).getStack(), EnthalpyItems.COPPER_COIN.toStack(4))
                                && ItemStack.matches(slots.get(7).getStack(), EnthalpyItems.GOLD_COIN.toStack(4))
                                && press.energy().getEnergy() == 1_600,
                        "The obstructed column must spend nothing while the other two whole four-coin batches settle");
                slots.get(1).setStack(ItemStack.EMPTY);
                test.runAfterDelay(45, () -> {
                    test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(1).getStack(), EnthalpyItems.COPPER_COIN.toStack(4))
                                    && slots.get(3).getStack().is(EnthalpyItems.COIN_DIE.get()) && press.energy().getEnergy() == 0,
                            "Clearing the output must resume exactly one batch with the same shared die");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 395)
    public static void enchantmentFuelUsesRealLevelsAndNeverPaysForACurse(GameTestHelper test) {
        var dynamo = placeDynamo(test, CombustionDynamoBlocks.Variant.ENCHANTED);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var curseOnly = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantmentHelper.updateEnchantments(curseOnly, value -> value.set(enchantments.getOrThrow(Enchantments.VANISHING_CURSE), 1));
        var mixed = curseOnly.copy();
        EnchantmentHelper.updateEnchantments(mixed, value -> {
            value.set(enchantments.getOrThrow(Enchantments.EFFICIENCY), 3);
            value.set(enchantments.getOrThrow(Enchantments.UNBREAKING), 2);
        });
        var aboveCaps = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantmentHelper.updateEnchantments(aboveCaps, value -> value.set(enchantments.getOrThrow(Enchantments.MENDING), 200));
        var recipe = (DynamoFuelRecipe) level.getRecipeManager().byKey(id("disenchantment_dynamo_fuel/enchanted_book")).orElseThrow().value();
        test.assertTrue(recipe.burnTicksFor(aboveCaps) == 60 && recipe.burnTicksFor(mixed) == 140,
                "Declared enchantment caps and the total of usable levels must control burn time");
        EnchantmentHelper.updateEnchantments(aboveCaps, value -> {
            value.set(enchantments.getOrThrow(Enchantments.EFFICIENCY), 5);
            value.set(enchantments.getOrThrow(Enchantments.SHARPNESS), 5);
        });
        test.assertTrue(recipe.burnTicksFor(aboveCaps) == 200 && input != null
                        && input.insertItem(0, new ItemStack(Items.BOOK), false).is(Items.BOOK)
                        && input.insertItem(0, new ItemStack(Items.ENCHANTED_BOOK), false).is(Items.ENCHANTED_BOOK)
                        && input.insertItem(0, curseOnly, false).is(Items.ENCHANTED_BOOK)
                        && input.insertItem(0, mixed, false).isEmpty(),
                "Empty books and curse-only books must be rejected; the total cap is eight usable levels");
        dynamo.energy().setEnergy(31_921);
        test.runAfterDelay(10, () -> {
            test.assertTrue(dynamo.burnRemaining() == 0 && ItemStack.matches(input.getStackInSlot(0), mixed)
                            && dynamo.energy().getEnergy() == 31_921,
                    "A one-tick shortfall must preserve the whole book and its enchantments");
            dynamo.energy().setEnergy(31_920);
            test.runAfterDelay(10, () -> {
                test.assertTrue(input.getStackInSlot(0).isEmpty() && dynamo.burnRemaining() == 139 && dynamo.energy().getEnergy() == 32_000,
                        "Ignition must consume exactly one book, spend one tick and retain 139 owed ticks");
                var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
                test.assertTrue(restored.getInventorySlots(null).getFirst().isEmpty() && restored.burnRemaining() == 139,
                        "Reload must keep the credited duration without returning the consumed book");
                var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, restored);
                test.runAfterDelay(355, () -> {
                    test.assertTrue(cube.getEnergyContainer().getEnergy() == 43_120 && restored.energy().getEnergy() == 0
                                    && restored.getInventorySlots(null).getFirst().isEmpty() && restored.burnRemaining() == 0,
                            "The native cable must receive exactly 11200 J beyond the original buffer");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2")
    public static void creativeTabAndRecipeBookExposeAllGeneratorBranches(GameTestHelper test) {
        var level = test.getLevel();
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(id("main"));
        test.assertTrue(tab != null, "MKE must register its own creative tab");
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), false, level.registryAccess()));
        for (var variant : CombustionDynamoBlocks.Variant.values()) {
            test.assertTrue(tab.getDisplayItems().stream().anyMatch(stack -> stack.is(variant.block().asItem())),
                    "The creative tab must contain " + variant);
        }
        test.assertTrue(tab.getDisplayItems().stream().anyMatch(stack -> stack.is(EnthalpyItems.COPPER_COIN.get()))
                        && tab.getDisplayItems().stream().anyMatch(stack -> stack.is(EnthalpyItems.GOLD_COIN.get())),
                "Both minted coins must appear in the creative tab");
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            var inventory = player.getInventory();
            var tablet = MekanismItems.ENERGY_TABLET.asStack();
            inventory.setItem(0, tablet);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, inventory, tablet);
            test.assertTrue(player.getRecipeBook().contains(id("combustion_dynamo")), "Receiving the tablet must unlock the base dynamo");
            var base = new ItemStack(CombustionDynamoBlocks.Variant.SOLID.block());
            inventory.setItem(1, base);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, inventory, base);
            for (String name : List.of("lava_dynamo", "liquid_fuel_dynamo", "food_dynamo", "gem_dynamo", "coin_dynamo", "disenchantment_dynamo")) {
                test.assertTrue(player.getRecipeBook().contains(id(name)), "Receiving the base dynamo must unlock " + name);
            }
            var plate = EnthalpyItems.IRON_PLATE.toStack();
            inventory.setItem(2, plate);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, inventory, plate);
            test.assertTrue(player.getRecipeBook().contains(id("coin_die")), "Receiving an iron plate must unlock the coin die");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static CombustionDynamoTile placeDynamo(GameTestHelper test, CombustionDynamoBlocks.Variant variant) {
        test.setBlock(MACHINE, variant.block());
        return test.getBlockEntity(MACHINE);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", path);
    }
}
