package dev.mekenthalpy.tests;

import dev.mekenthalpy.integration.mekanism.RecoverySawingCache;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.recipe.ReclaimingSawingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.recipes.cache.CachedRecipe.OperationTracker.RecipeError;
import mekanism.api.recipes.inputs.InputHelper;
import mekanism.api.recipes.outputs.OutputHelper;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntitySawingFactory;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class SawingRecoveryIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final ResourceLocation RECIPE = ResourceLocation.fromNamespaceAndPath("mekenthalpy", "reclaiming_sawing/bamboo_mosaic");

    @GameTest(template = "phase2", timeoutTicks = 465)
    public static void precisionSawmillRecoversOffcutsAndKeepsNativeRecipes(GameTestHelper test) {
        var tile = placeSawmill(test);
        var recipe = recipe(test);
        test.assertTrue(recipe.getSecondaryChance() == 0.25 && recipe.test(new ItemStack(Items.BAMBOO_MOSAIC))
                        && test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", "sawdust_recovery_augment")).isPresent(),
                "The tagged recovery recipe and craftable augment must load with a native 25% base chance");
        installRecovery(test, tile);
        var slots = tile.getInventorySlots(null);
        var energy = tile.getEnergyContainer();
        int ticks = tile.getTicksRequired();
        long budget = ticks * energy.getEnergyPerTick();

        slots.get(0).setStack(new ItemStack(Items.BAMBOO_MOSAIC));
        slots.get(2).setStack(MekanismItems.SAWDUST.asStack(64));
        energy.setEnergy(budget);
        test.assertTrue(energy.getEnergy() == budget, "The test must fund exactly one batch");
        test.runAfterDelay(10, () -> {
            test.assertTrue(energy.getEnergy() == budget && tile.getSavedOperatingTicks(0) == 0
                            && slots.get(0).getStack().is(Items.BAMBOO_MOSAIC) && slots.get(1).isEmpty(),
                    "Native secondary-slot backpressure must prevent work and payment");
            slots.get(2).setStack(ItemStack.EMPTY);
            test.runAfterDelay(ticks + 7, () -> {
                assertRecoveredBatch(test, tile, 0);
                test.assertTrue(energy.getEnergy() == 0, "The marked recipe must pay exactly one native budget");

                slots.get(1).setStack(ItemStack.EMPTY);
                slots.get(2).setStack(ItemStack.EMPTY);
                slots.get(0).setStack(new ItemStack(Items.BAMBOO_BLOCK));
                energy.setEnergy(budget);
                test.runAfterDelay(ticks + 7, () -> {
                    test.assertTrue(slots.get(0).isEmpty() && ItemStack.matches(slots.get(1).getStack(), new ItemStack(Items.BAMBOO, 9))
                                    && slots.get(2).isEmpty() && energy.getEnergy() == 0,
                            "The same equipped machine must leave the unmarked native bamboo recipe intact");
                    var removed = MachineUpgrades.removeAugment(tile, 0);
                    test.assertTrue(ItemStack.matches(removed, new ItemStack(EnthalpyItems.SAWDUST_RECOVERY_AUGMENT.get()))
                                    && MachineUpgrades.removeAugment(tile, 0).isEmpty() && !MachineUpgrades.stats(tile).sawdustRecovery(),
                            "Removal must return one item and end guaranteed recovery");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 280)
    public static void nativeTierInstallersCarryRecoveryAndAllNineLinesProcess(GameTestHelper test) {
        var source = placeSawmill(test);
        installRecovery(test, source);
        source.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.BAMBOO_MOSAIC));
        var sourceEnergy = source.getEnergyContainer();
        long rate = sourceEnergy.getEnergyPerTick();
        long budget = source.getTicksRequired() * rate;
        sourceEnergy.setEnergy(budget);

        test.runAfterDelay(14, () -> {
            var owner = test.makeMockServerPlayerInLevel();
            NetworkRegistry.configureMockConnection(owner.connection.getConnection());
            var pos = source.getBlockPos();
            owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
            TileEntitySawingFactory ultimate;
            int paid = source.getSavedOperatingTicks(0);
            long remaining = sourceEnergy.getEnergy();
            try {
                test.assertTrue(paid > 0 && paid < source.getTicksRequired() && remaining == budget - rate * paid,
                        "The source sawing batch must have paid only part of its native cost");
                var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER.asStack(), MekanismItems.ADVANCED_TIER_INSTALLER.asStack(),
                        MekanismItems.ELITE_TIER_INSTALLER.asStack(), MekanismItems.ULTIMATE_TIER_INSTALLER.asStack());
                var tiers = List.of(FactoryTier.BASIC, FactoryTier.ADVANCED, FactoryTier.ELITE, FactoryTier.ULTIMATE);
                for (int i = 0; i < tiers.size(); i++) {
                    var installer = installers.get(i);
                    owner.setItemInHand(InteractionHand.MAIN_HAND, installer);
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                    test.assertTrue(installer.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction()
                                    && test.getLevel().getBlockState(pos).is(MekanismBlocks.getFactory(tiers.get(i), FactoryType.SAWING).get()),
                            "Each native installer must lead to the corresponding sawing factory");
                    var current = (TileEntitySawingFactory) test.getLevel().getBlockEntity(pos);
                    test.assertTrue(current.getSavedOperatingTicks(0) == paid && current.getEnergyContainer().getEnergy() == remaining
                                    && current.getInventorySlots(null).getFirst().getStack().is(Items.BAMBOO_MOSAIC)
                                    && MachineUpgrades.stats(current).sawdustRecovery(),
                            "Every tier must keep the installed recovery, stored power, input and paid ticks");
                }
                ultimate = (TileEntitySawingFactory) test.getLevel().getBlockEntity(pos);
            } finally {
                test.getLevel().getServer().getPlayerList().remove(owner);
            }

            for (int i = 1; i < 9; i++) {
                ultimate.getInventorySlots(null).get(3 * i).setStack(new ItemStack(Items.BAMBOO_MOSAIC));
            }
            int ticks = ultimate.getTicksRequired();
            long nineBatches = (9L * ticks - paid) * ultimate.getEnergyContainer().getEnergyPerTick();
            ultimate.getEnergyContainer().setEnergy(nineBatches);
            test.assertTrue(ultimate.getEnergyContainer().getEnergy() == nineBatches, "The factory must hold the exact remaining budget");
            test.runAfterDelay(ticks + 8, () -> {
                for (int i = 0; i < 9; i++) {
                    assertRecoveredBatch(test, ultimate, i);
                }
                test.assertTrue(ultimate.getEnergyContainer().getEnergy() == 0,
                        "Nine sawing lines must only deduct the unpaid portions of their batches");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 40)
    public static void multipleSameTickCutsInsertOnlyOneSecondaryPerOperation(GameTestHelper test) {
        var tile = placeSawmill(test);
        installRecovery(test, tile);
        var slots = tile.getInventorySlots(null);
        slots.get(0).setStack(new ItemStack(Items.BAMBOO_MOSAIC, 3));
        slots.get(2).setStack(MekanismItems.SAWDUST.asStack(4));

        var cache = new RecoverySawingCache(tile, recipe(test), () -> true,
                InputHelper.getInputHandler(slots.get(0), RecipeError.NOT_ENOUGH_INPUT),
                OutputHelper.getOutputHandler(slots.get(1), RecipeError.NOT_ENOUGH_OUTPUT_SPACE,
                        slots.get(2), TileEntityPrecisionSawmill.NOT_ENOUGH_SPACE_SECONDARY_OUTPUT_ERROR));
        cache.setBaselineMaxOperations(() -> 3).setRequiredTicks(() -> 1).process();

        test.assertTrue(slots.get(0).isEmpty() && ItemStack.matches(slots.get(1).getStack(), new ItemStack(Items.BAMBOO_SLAB, 3))
                        && ItemStack.matches(slots.get(2).getStack(), MekanismItems.SAWDUST.asStack(7)),
                "Three native operations must consume three input blocks and emit exactly three outputs of each kind");
        test.succeed();
    }

    private static TileEntityPrecisionSawmill placeSawmill(GameTestHelper test) {
        test.setBlock(MACHINE, MekanismBlocks.PRECISION_SAWMILL.get());
        return test.getBlockEntity(MACHINE);
    }

    private static ReclaimingSawingRecipe recipe(GameTestHelper test) {
        return (ReclaimingSawingRecipe) test.getLevel().getRecipeManager().byKey(RECIPE).orElseThrow().value();
    }

    private static void installRecovery(GameTestHelper test, TileEntityMekanism tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, new ItemStack(EnthalpyItems.SAWDUST_RECOVERY_AUGMENT.get())) == InstallResult.INSTALLED
                        && MachineUpgrades.stats(tile).sawdustRecovery(),
                "The native sawing machine must accept and enable sawdust recovery");
    }

    private static void assertRecoveredBatch(GameTestHelper test, TileEntityMekanism tile, int line) {
        var slots = tile.getInventorySlots(null);
        int base = line * 3;
        test.assertTrue(slots.get(base).isEmpty() && ItemStack.matches(slots.get(base + 1).getStack(), new ItemStack(Items.BAMBOO_SLAB))
                        && ItemStack.matches(slots.get(base + 2).getStack(), MekanismItems.SAWDUST.asStack()),
                "Each finished sawing line must emit one slab and exactly one sawdust");
    }
}
