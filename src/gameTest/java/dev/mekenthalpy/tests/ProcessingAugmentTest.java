package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks.Variant;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.machine.WetSieveBlocks;
import dev.mekenthalpy.machine.WetSieveTile;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ProcessingAugmentTest {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final String SOLID_WORK = "mekenthalpy_solid_processing_work";

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 95)
    public static void factoryCyclesThroughRealPressRecipesAndFallsBackToTheOutlet(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.BASIC_PRESSING.block());
        SolidProcessorTile factory = test.getBlockEntity(MACHINE);
        equip(test, factory, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
        var slots = factory.getInventorySlots(null);
        slots.get(0).setStack(new ItemStack(Items.BLUE_ICE));
        slots.get(4).setStack(new ItemStack(Items.BLUE_ICE));
        slots.get(3).setStack(EnthalpyItems.UNPACKING_DIE.toStack());
        factory.energy().setEnergy(800);

        var fallbackPos = MACHINE.east(2);
        test.setBlock(fallbackPos, Variant.PRESS.block());
        SolidProcessorTile fallback = test.getBlockEntity(fallbackPos);
        equip(test, fallback, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
        var fallbackSlots = fallback.getInventorySlots(null);
        fallbackSlots.getFirst().setStack(new ItemStack(Items.BLUE_ICE, 2));
        fallbackSlots.get(3).setStack(EnthalpyItems.UNPACKING_DIE.toStack());
        fallback.energy().setEnergy(400);

        test.runAfterDelay(25, () -> {
            test.assertTrue(ItemStack.matches(slots.getFirst().getStack(), new ItemStack(Items.PACKED_ICE, 9))
                            && ItemStack.matches(slots.get(4).getStack(), new ItemStack(Items.PACKED_ICE, 9))
                            && slots.get(1).isEmpty() && slots.get(5).isEmpty() && factory.energy().getEnergy() == 0
                            && fallbackSlots.getFirst().getStack().getCount() == 1
                            && ItemStack.matches(fallbackSlots.get(1).getStack(), new ItemStack(Items.PACKED_ICE, 9)),
                    "Each completed batch must stage its own intermediate, or output it if the remaining input is incompatible");
            var restored = restore(test, factory, SolidProcessorTile.class);
            var current = restored.getInventorySlots(null);
            current.get(5).setStack(new ItemStack(Items.STONE, 64));
            restored.energy().setEnergy(400);
            test.runAfterDelay(26, () -> {
                test.assertTrue(MachineUpgrades.stats(restored).cyclicalProcessing() && current.get(0).getStack().getCount() == 8
                                && ItemStack.matches(current.get(1).getStack(), new ItemStack(Items.ICE, 9))
                                && current.get(4).getStack().getCount() == 9
                                && ItemStack.matches(current.get(5).getStack(), new ItemStack(Items.STONE, 64))
                                && restored.energy().getEnergy() == 0 && current.get(3).getStack().is(EnthalpyItems.UNPACKING_DIE.get()),
                        "The terminal product must charge a new batch, keep the die, and wait if only its own outlet is full");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 160)
    public static void transposerCyclesFourMudWithTheMeteredMinimumAndPaysBothStages(GameTestHelper test) {
        test.setBlock(MACHINE, FluidTransposerBlocks.Variant.MACHINE.block());
        FluidTransposerTile tile = test.getBlockEntity(MACHINE);
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 1, EnthalpyItems.METERED_INFUSION_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The actual transposer must support both roles with an inherited component");
        var slots = tile.getInventorySlots(null);
        slots.getFirst().setStack(new ItemStack(Items.DIRT, 4));
        tile.inputTank().setStack(new FluidStack(Fluids.WATER, 800));
        tile.energy().setEnergy(2_400);
        test.runAfterDelay(67, () -> {
            test.assertTrue(ItemStack.matches(slots.getFirst().getStack(), new ItemStack(Items.MUD, 4))
                            && slots.get(1).isEmpty() && tile.inputTank().isEmpty()
                            && tile.outputTank().isEmpty() && tile.energy().getEnergy() == 0,
                    "Infusion must consume 800 mB and 2,400 J before placing the mud back");
            tile.energy().setEnergy(2_400);
            test.runAfterDelay(66, () -> {
                test.assertTrue(ItemStack.matches(slots.getFirst().getStack(), new ItemStack(Items.DIRT, 4))
                                && slots.get(1).isEmpty() && tile.inputTank().isEmpty() && tile.energy().getEnergy() == 0
                                && FluidStack.matches(tile.outputTank().getFluid(), new FluidStack(Fluids.WATER, 500)),
                        "Extraction must pay separately, return the original four dirt, and recover only 500 mB");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 168)
    public static void overflowKeepsThePaidCentrifugeSampleAndProtectsFluidAndPrimaryOutputs(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.CENTRIFUGE.block());
        SolidProcessorTile tile = test.getBlockEntity(MACHINE);
        equip(test, tile, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack());
        var crude = new FluidStack(EnthalpyFluids.CRUDE_OIL.get(), 8_000);
        var bitumen = stack("mekenthalpy:bitumen", 64);
        var tar = stack("mekenthalpy:tar", 64);
        var slots = tile.getInventorySlots(null);
        slots.getFirst().setStack(stack("mekenthalpy:oil_sand", 1));
        slots.get(2).setStack(tar.copy());
        slots.getLast().setStack(new ItemStack(Items.GRAVEL, 64));
        tile.liquid().setStack(crude);
        tile.energy().setEnergy(2_000);
        test.runAfterDelay(9, () -> {
            test.assertTrue(tile.progressTicks(0) == 0 && tile.energy().getEnergy() == 2_000,
                    "A genuinely full liquid outlet must still prevent any payment");
            tile.liquid().setStack(crude.copyWithAmount(7_900));
            slots.get(1).setStack(bitumen);
            test.runAfterDelay(9, () -> {
                test.assertTrue(tile.progressTicks(0) == 0 && tile.energy().getEnergy() == 2_000,
                        "A genuinely full primary outlet must still prevent any payment");
                slots.get(1).setEmpty();
            });
        });
        test.runAfterDelay(33, () -> {
            var level = test.getLevel();
            var before = tile.saveWithFullMetadata(level.registryAccess()).getCompound(SOLID_WORK);
            var sampled = before.getList("lines", Tag.TAG_COMPOUND).getCompound(0).getIntArray("item_sample");
            test.assertTrue(tile.progressTicks(0) == 10 && tile.energy().getEnergy() == 0 && sampled.length == 3,
                    "Paid centrifuge work must retain its actual independent outcome with both residue slots blocked");
            var restored = restore(test, tile, SolidProcessorTile.class);
            test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getCompound(SOLID_WORK).equals(before),
                    "The paid sample must be identical after loading");
            var part = MachineUpgrades.removeAugment(restored, 0);
            restored.energy().setEnergy(18_000);
            test.runAfterDelay(13, () -> {
                test.assertTrue(restored.progressTicks(0) == 10 && restored.energy().getEnergy() == 18_000
                                && restored.saveWithoutMetadata(level.registryAccess()).getCompound(SOLID_WORK).equals(before)
                                && MachineUpgrades.installAugment(restored, 0, part) == InstallResult.INSTALLED,
                        "Removing the augment must restore output backpressure and keep the paid sample");
                test.runAfterDelay(94, () -> {
                    var current = restored.getInventorySlots(null);
                    test.assertTrue(current.getFirst().isEmpty() && ItemStack.matches(current.get(1).getStack(), stack("mekenthalpy:bitumen", sampled[0]))
                                    && ItemStack.matches(current.get(2).getStack(), tar) && current.getLast().getStack().getCount() == 64
                                    && current.getLast().getStack().is(Items.GRAVEL) && restored.energy().getEnergy() == 0
                                    && FluidStack.matches(restored.liquid().getFluid(), crude),
                            "Only newly generated excess residue may be discarded, while paid primary and fluid output must settle exactly");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 125)
    public static void overflowWorksAcrossOtherHostsButOrganicSeedReturnStillBlocks(GameTestHelper test) {
        test.setBlock(MACHINE, OrganicInfuserBlocks.Variant.MACHINE.block());
        OrganicInfuserTile infuser = test.getBlockEntity(MACHINE);
        equip(test, infuser, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack());
        var infuserSlots = infuser.getInventorySlots(null);
        infuserSlots.getFirst().setStack(new ItemStack(Items.AZALEA));
        infuserSlots.get(1).setStack(new ItemStack(Items.BONE_MEAL));
        infuserSlots.get(4).setStack(new ItemStack(Items.STONE, 64));
        infuserSlots.get(5).setStack(new ItemStack(Items.HANGING_ROOTS, 64));
        infuser.liquid().setStack(new FluidStack(Fluids.WATER, 750));
        infuser.energy().setEnergy(6_320);

        var wetPos = MACHINE.east(2);
        test.setBlock(wetPos, WetSieveBlocks.Variant.MACHINE.block());
        WetSieveTile sieve = test.getBlockEntity(wetPos);
        equip(test, sieve, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack());
        var wetSlots = sieve.getInventorySlots(null);
        wetSlots.getFirst().setStack(new ItemStack(Items.GRAVEL, 2));
        wetSlots.get(2).setStack(new ItemStack(Items.FLINT, 64));
        sieve.liquid().setStack(new FluidStack(Fluids.WATER, 500));
        sieve.energy().setEnergy(2_400);

        var inductionPos = MACHINE.east(4);
        test.setBlock(inductionPos, InductionReclaimerBlocks.Variant.MACHINE.block());
        InductionReclaimerTile reclaimer = test.getBlockEntity(inductionPos);
        equip(test, reclaimer, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack());
        var inductionSlots = reclaimer.getInventorySlots(null);
        inductionSlots.getFirst().setStack(new ItemStack(Items.GRAVEL));
        inductionSlots.get(3).setStack(stack("mekenthalpy:slag", 64));
        reclaimer.energy().setEnergy(6_400);

        test.runAfterDelay(12, () -> {
            test.assertTrue(infuser.progressTicks() == 0 && infuser.energy().getEnergy() == 6_320,
                    "Cultivation must always wait for a blocked seed return");
            infuserSlots.get(4).setEmpty();
        });
        test.runAfterDelay(102, () -> {
            test.assertTrue(infuserSlots.getFirst().isEmpty() && ItemStack.matches(infuserSlots.get(2).getStack(), new ItemStack(Items.OAK_LOG, 9))
                            && infuserSlots.get(4).getStack().is(Items.AZALEA) && infuserSlots.get(5).getStack().getCount() == 64
                            && infuser.liquid().isEmpty() && infuser.energy().getEnergy() == 0,
                    "Cultivation must keep all protected outputs and preserve the earlier full residue slot");
            test.assertTrue(wetSlots.getFirst().isEmpty() && wetSlots.get(1).getStack().is(Items.SAND)
                            && wetSlots.get(2).getStack().getCount() == 64 && sieve.liquid().isEmpty() && sieve.energy().getEnergy() == 0,
                    "Wet sieving must pay for its normal main output while discarding only the blocked coarse residue");
            test.assertTrue(inductionSlots.getFirst().isEmpty() && inductionSlots.get(2).getStack().is(Items.FLINT)
                            && inductionSlots.get(3).getStack().getCount() == 64 && reclaimer.energy().getEnergy() == 0,
                    "The mineral recovery path must settle normal flint and keep the old slag intact");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 131)
    public static void enrichmentLocksTheExtraChanceAndCanCombineWithPartialOverflow(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(MACHINE, Variant.CENTRIFUGE.block());
        SolidProcessorTile centrifuge = test.getBlockEntity(MACHINE);
        var bonus = EnthalpyItems.BYPRODUCT_ENRICHMENT_AUGMENT;
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:byproduct_enrichment_augment")).isPresent()
                        && MachineUpgrades.installComponent(centrifuge, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(centrifuge, 0, bonus.toStack()) == InstallResult.COMPONENT_REQUIRED,
                "The enrichment recipe must exist, and the hardened tier must retain its original requirements");
        MachineUpgrades.removeComponent(centrifuge);
        test.assertTrue(MachineUpgrades.installComponent(centrifuge, EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(centrifuge, 0, bonus.toStack()) == InstallResult.INSTALLED,
                "A higher component must satisfy the strengthened requirement");
        centrifuge.getInventorySlots(null).getFirst().setStack(stack("mekenthalpy:oil_sand", 1));
        centrifuge.energy().setEnergy(2_500);
        var enrichment = MachineUpgrades.stats(centrifuge).enrichmentChance();
        test.assertTrue(enrichment.apply(7_500) == 8_625 && enrichment.apply(1_000) == 1_150
                        && enrichment.apply(0) == 0 && enrichment.apply(10_000) == 10_000,
                "The sieve scales existing chances without activating a disabled or multiplying a fixed output");

        var plantPos = MACHINE.east(2);
        test.setBlock(plantPos, OrganicInfuserBlocks.Variant.MACHINE.block());
        OrganicInfuserTile infuser = test.getBlockEntity(plantPos);
        test.assertTrue(MachineUpgrades.installComponent(infuser, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(infuser, 0, bonus.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(infuser, 1, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "Both distinct effects must fit the reinforced component together");
        var slots = infuser.getInventorySlots(null);
        slots.getFirst().setStack(new ItemStack(Items.AZALEA));
        slots.get(1).setStack(new ItemStack(Items.BONE_MEAL));
        slots.get(5).setStack(new ItemStack(Items.HANGING_ROOTS, 63));
        infuser.liquid().setStack(new FluidStack(Fluids.WATER, 750));
        infuser.energy().setEnergy(990);
        test.runAfterDelay(15, () -> {
            var work = centrifuge.saveWithoutMetadata(level.registryAccess()).getCompound(SOLID_WORK);
            var counts = work.getList("lines", Tag.TAG_COMPOUND).getCompound(0).getIntArray("item_sample");
            var plantWork = infuser.saveWithoutMetadata(level.registryAccess()).getCompound("mekenthalpy_organic_infusing_work");
            var culture = plantWork.getCompound("sample");
            test.assertTrue(centrifuge.progressTicks(0) == 10 && counts.length == 3 && counts[1] == 1 && counts[2] <= 1
                            && infuser.progressTicks() == 10 && culture.getInt("byproduct") >= 1 && culture.getInt("byproduct") <= 2
                            && culture.getInt("harvest") == 9 && plantWork.getInt("enrichment_energy") == 12_500,
                    "Save the sampled sand and roots and its power surcharge while keeping fixed tar and primary harvest intact");
            var restored = restore(test, centrifuge, SolidProcessorTile.class);
            test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getCompound(SOLID_WORK).equals(work),
                    "The first paid sample must load unchanged");
            MachineUpgrades.removeAugment(restored, 0);
            MachineUpgrades.removeAugment(infuser, 0);
            restored.energy().setEnergy(22_500);
            infuser.energy().setEnergy(6_930);
            test.runAfterDelay(96, () -> {
                var outputs = restored.getInventorySlots(null);
                test.assertTrue(ItemStack.matches(outputs.get(1).getStack(), stack("mekenthalpy:bitumen", counts[0]))
                                && ItemStack.matches(outputs.get(2).getStack(), stack("mekenthalpy:tar", 1))
                                && ItemStack.matches(outputs.getLast().getStack(), new ItemStack(Items.SAND, counts[2]))
                                && restored.energy().getEnergy() == 0,
                        "Removing the augment must not reroll or invalidate earned residues");
                test.assertTrue(slots.get(5).getStack().is(Items.HANGING_ROOTS) && slots.get(5).getStack().getCount() == 64
                                && slots.get(4).getStack().getCount() == culture.getInt("seed_return")
                                && ItemStack.matches(slots.get(2).getStack(), new ItemStack(Items.OAK_LOG, 9))
                                && infuser.energy().getEnergy() == 0 && infuser.liquid().isEmpty(),
                        "One paid root must fill the last available space, with any excess discarded");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments", timeoutTicks = 230)
    public static void growingSaltKeepsASeedAndExportsOnlyTheSurplus(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.BASIC_CRYSTALLIZING.block());
        SolidProcessorTile tile = test.getBlockEntity(MACHINE);
        tile.setSorting(false);
        equip(test, tile, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
        var slots = tile.getInventorySlots(null);
        for (int index : new int[]{0, 3, 5}) slots.get(index).setStack(MekanismItems.SALT.asStack());
        slots.get(1).setStack(MekanismItems.SALT.asStack(63));
        slots.get(4).setStack(MekanismItems.SALT.asStack(64));
        tile.liquid().setStack(EnthalpyFluids.CONCENTRATED_BRINE.asStack(1_500));
        tile.energy().setEnergy(10_800);
        int duration = MachineUpgrades.stats(tile).processingTicks(60);
        test.runAfterDelay(12, () -> {
            test.assertTrue(tile.progressTicks(0) > 0 && tile.progressTicks(1) == 0 && tile.progressTicks(2) > 0,
                    "A single free output fits the surplus, a full output must not pay");
            var saved = restore(test, tile, SolidProcessorTile.class);
            test.runAfterDelay(2 * duration, () -> {
                var current = saved.getInventorySlots(null);
                for (int index : new int[]{0, 3, 5}) {
                    test.assertTrue(ItemStack.matches(current.get(index).getStack(), MekanismItems.SALT.asStack()),
                            "One unchanged crystal seed per line after reload");
                }
                test.assertTrue(saved.energy().isEmpty() && saved.liquid().isEmpty()
                                && current.get(1).getCount() == 64 && current.get(4).getCount() == 64 && current.get(6).getCount() == 2,
                        "Three paid batches, three new salt in independent outputs");
                test.assertTrue(MachineUpgrades.removeAugment(saved, 0).is(EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.get()),
                        "Take back the cyclical part");
                current.get(4).setStack(ItemStack.EMPTY);
                current.get(6).setStack(MekanismItems.SALT.asStack(64));
                saved.liquid().setStack(EnthalpyFluids.CONCENTRATED_BRINE.asStack(500));
                saved.energy().setEnergy(3_600);
                test.runAfterDelay(duration + 4, () -> {
                    test.assertTrue(current.get(3).isEmpty() && current.get(4).getCount() == 2
                                    && saved.liquid().isEmpty() && saved.energy().isEmpty(),
                            "Without the augment the original recipe consumes the seed and delivers both items");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "processingAugments")
    public static void cycleSupportFollowsAvailableRecipes(GameTestHelper test) {
        for (var variant : java.util.List.of(Variant.CENTRIFUGE, Variant.BASIC_CENTRIFUGING, Variant.PYROLYZER,
                Variant.BASIC_PYROLYZING, Variant.CRYSTALLIZER, Variant.PRESS)) {
            test.setBlock(MACHINE, variant.block());
            SolidProcessorTile tile = test.getBlockEntity(MACHINE);
            equip(test, tile, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
            var preview = MachineAugmentPreview.capture(tile);
            test.assertTrue(preview.activeMask() == 1 && preview.standbyMask() == 0,
                    "Built-in routes must activate the cycle indicator on " + variant);
            test.assertTrue(MachineUpgrades.removeAugment(tile, 0).is(EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.get()),
                    "Return the active module once");
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "linkedProcessing", timeoutTicks = 220)
    public static void rootsCycleUsesSeparatePricesAndCanFinishOnePaidPairAfterRemoval(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.CENTRIFUGE.block());
        SolidProcessorTile tile = test.getBlockEntity(MACHINE);
        equip(test, tile, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
        var slots = tile.getInventorySlots(null);
        slots.getFirst().setStack(new ItemStack(Items.MUDDY_MANGROVE_ROOTS, 3));
        slots.get(2).setStack(new ItemStack(Items.MANGROVE_ROOTS, 64));
        tile.energy().setEnergy(4_000);
        test.runAfterDelay(5, () -> {
            test.assertTrue(tile.energy().getEnergy() == 4_000 && tile.progressTicks(0) == 0, "Do not start with a full root outlet");
            slots.get(2).setStack(ItemStack.EMPTY);
            test.runAfterDelay(46, () -> {
                var saved = restore(test, tile, SolidProcessorTile.class);
                var inv = saved.getInventorySlots(null);
                test.assertTrue(saved.energy().isEmpty() && saved.progressTicks(0) > 0 && inv.get(0).getCount() == 3
                                && inv.get(1).isEmpty() && inv.get(2).isEmpty() && saved.liquid().isEmpty(),
                        "The first 4,000 J cannot expose a half-finished order");
                MachineUpgrades.removeAugment(saved, 0);
                saved.energy().setEnergy(4_800);
                test.runAfterDelay(30, () -> {
                    test.assertTrue(saved.energy().getEnergy() == 4_000 && inv.get(0).getCount() == 2
                                    && ItemStack.matches(inv.get(1).getStack(), new ItemStack(Items.DIRT))
                                    && ItemStack.matches(inv.get(2).getStack(), new ItemStack(Items.MANGROVE_ROOTS))
                                    && FluidStack.matches(saved.liquid().getFluid(), new FluidStack(Fluids.WATER, 125)),
                            "After removal finish the paid 800 J step exactly once, then stop at the incompatible dirt output");
                    inv.get(1).setStack(ItemStack.EMPTY);
                    test.runAfterDelay(47, () -> {
                        test.assertTrue(saved.energy().isEmpty() && inv.get(0).getCount() == 1 && inv.get(1).getStack().is(Items.MUD)
                                        && inv.get(2).getCount() == 2 && saved.liquid().getFluidAmount() == 125,
                                "No second cycle without the augment");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "linkedProcessing", timeoutTicks = 165)
    public static void installingCyclesOnAStaggeredFactoryFinishesOnlyTheOldPaidLane(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.BASIC_CENTRIFUGING.block());
        SolidProcessorTile factory = test.getBlockEntity(MACHINE);
        factory.setSorting(false);
        test.assertTrue(MachineUpgrades.installComponent(factory, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                == InstallResult.INSTALLED, "Install the integral before the first order");
        var slots = factory.getInventorySlots(null);
        slots.get(0).setStack(new ItemStack(Items.MUDDY_MANGROVE_ROOTS, 2));
        factory.energy().setEnergy(500);
        test.runAfterDelay(8, () -> {
            test.assertTrue(factory.progressTicks(0) > 0 && factory.energy().isEmpty(), "The first lane should carry paid work");
            test.assertTrue(MachineUpgrades.installAugment(factory, 0, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack())
                    == InstallResult.INSTALLED, "Install the cycle mid-order");
            slots.get(4).setStack(new ItemStack(Items.MUDDY_MANGROVE_ROOTS, 2));
            factory.energy().setEnergy(3_500 + 4_800);
            test.runAfterDelay(5, () -> {
                test.assertTrue(factory.progressTicks(1) == 0, "A new lane must not prolong a retired single-stage plan");
                test.runAfterDelay(100, () -> {
                    test.assertTrue(factory.energy().isEmpty() && slots.get(0).getCount() == 1 && slots.get(4).getCount() == 1
                            && ItemStack.matches(slots.get(1).getStack(), new ItemStack(Items.MUD))
                            && ItemStack.matches(slots.get(5).getStack(), new ItemStack(Items.DIRT))
                            && slots.get(2).getCount() == 1 && slots.get(6).getCount() == 1
                            && FluidStack.matches(factory.liquid().getFluid(), new FluidStack(Fluids.WATER, 125)),
                            "Close the first single order once and deliver the next eligible pair from the other line");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "linkedProcessing", timeoutTicks = 275)
    @SuppressWarnings("removal")
    public static void pyrolysisLinksKeepSharedOilSpaceAndIndependentTarRollsAcrossTierChange(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.BASIC_PYROLYZING.block());
        SolidProcessorTile factory = test.getBlockEntity(MACHINE);
        equip(test, factory, EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.toStack());
        factory.setSorting(false);
        var slots = factory.getInventorySlots(null);
        for (int index : new int[]{0, 3, 5}) slots.get(index).setStack(stack("mekenthalpy:oil_red_sand", 2));
        slots.get(4).setStack(new ItemStack(Items.STONE, 64));
        factory.liquid().setStack(EnthalpyFluids.HEAVY_OIL.asStack(factory.liquid().getCapacity() - 74));
        factory.energy().setEnergy(12_000);
        test.runAfterDelay(7, () -> {
            test.assertTrue(factory.energy().getEnergy() == 12_000 && factory.progressTicks(0) == 0,
                    "A 74 mB gap cannot start either stage of a 75 mB job");
            factory.liquid().setStack(FluidStack.EMPTY);
            test.runAfterDelay(67, () -> {
                var reg = test.getLevel().registryAccess();
                var oldWork = factory.saveWithoutMetadata(reg).getCompound(SOLID_WORK).getList("lines", Tag.TAG_COMPOUND);
                int tar = 0;
                for (int i : new int[]{0, 2}) {
                    var state = oldWork.getCompound(i);
                    int[] draw = state.getIntArray("item_sample");
                    test.assertTrue(draw.length == 3 && state.getInt("progress") == state.getInt("second_start")
                                    && state.getInt("progress") > 0, "Each unblocked line reached its second stage");
                    tar += draw[2];
                }
                int expected = tar;
                test.assertTrue(factory.energy().isEmpty() && factory.liquid().isEmpty() && slots.get(1).isEmpty() && slots.get(6).isEmpty(),
                        "Neither the coke nor the heavy oil is committed early");
                var pos = factory.getBlockPos();
                var player = test.makeMockServerPlayerInLevel();
                NetworkRegistry.configureMockConnection(player.connection.getConnection());
                try {
                    player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
                    var installer = MekanismItems.ADVANCED_TIER_INSTALLER.asStack();
                    player.setItemInHand(InteractionHand.MAIN_HAND, installer);
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                    test.assertTrue(installer.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                                    && test.getLevel().getBlockState(pos).is(Variant.ADVANCED_PYROLYZING.block()), "Upgrade paid factory");
                } finally {
                    test.getLevel().getServer().getPlayerList().remove(player);
                }
                var advanced = restore(test, (SolidProcessorTile) test.getLevel().getBlockEntity(pos), SolidProcessorTile.class);
                var inv = advanced.getInventorySlots(null);
                test.assertTrue(advanced.progressTicks(1) == 0 && inv.get(3).getCount() == 2 && inv.get(4).getCount() == 64
                                && MachineUpgrades.augment(advanced, 0).is(EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.get()),
                        "Upgrade preserves module, remaining inputs and the blocked line");
                advanced.energy().setEnergy(8_000);
                test.runAfterDelay(47, () -> {
                    test.assertTrue(advanced.energy().isEmpty() && inv.get(0).getCount() == 1 && inv.get(5).getCount() == 1
                                    && inv.get(1).getStack().is(stack("mekenthalpy:coal_coke", 1).getItem()) && inv.get(6).getStack().is(stack("mekenthalpy:coal_coke", 1).getItem())
                                    && inv.get(1).getCount() == 1 && inv.get(6).getCount() == 1 && inv.getLast().getCount() == expected
                                    && (expected == 0 || inv.getLast().getStack().is(stack("mekenthalpy:tar", 1).getItem()))
                                    && FluidStack.matches(advanced.liquid().getFluid(), EnthalpyFluids.HEAVY_OIL.asStack(150)),
                            "Two charges, two coke and the exact two pre-upgrade tar samples");
                    test.succeed();
                });
            });
        });
    }

    private static void equip(GameTestHelper test, BlockEntity tile, ItemStack augment) {
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, augment) == InstallResult.INSTALLED,
                "Expected the data-driven augment to apply to this real machine");
    }

    private static <T extends BlockEntity> T restore(GameTestHelper test, T tile, Class<T> type) {
        var level = test.getLevel();
        var restored = BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        level.setBlockEntity(restored);
        return type.cast(restored);
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }
}
