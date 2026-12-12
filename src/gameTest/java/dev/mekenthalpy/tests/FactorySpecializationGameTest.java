package dev.mekenthalpy.tests;

import cofh.thermal.lib.util.recipes.ThermalRecipe;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactorySpecialization;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransfer;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static dev.mekenthalpy.tests.HoldingGameTest.item;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.*;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactorySpecializationGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    private static RedstoneFactoryTile place(GameTestHelper test, Variant variant) {
        test.setBlock(POS, variant.block());
        return (RedstoneFactoryTile) test.getBlockEntity(POS);
    }

    private static void install(GameTestHelper test, RedstoneFactoryTile tile, String id) {
        var augment = item(id);
        test.assertTrue(tile.canModifyAugment(0, augment), "CoFH panel should accept " + id);
        tile.stockAugments().setItem(0, augment);
        test.assertTrue(!tile.canModifyAugment(1, augment.copy()), "Only one copy of " + id);
    }

    private static void supply(GameTestHelper test, RedstoneFactoryTile tile, int fe) {
        test.assertTrue(tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new)
                .receiveEnergy(fe, false) == fe, "Supply " + fe + " FE");
    }

    private static void run(GameTestHelper test, RedstoneFactoryTile tile, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
        }
    }

    private static RedstoneFactoryTile reload(GameTestHelper test, RedstoneFactoryTile tile) {
        var result = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
        test.getLevel().setBlockEntity(result);
        return result;
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void heatIsLaneLocalExpiresAndRespectsLavaFloor(GameTestHelper test) {
        var tile = place(test, Variant.ULTIMATE_MELTING);
        install(test, tile, "mekenthalpy:heat_recovery_augment");
        var stone = new ItemStack(Items.STONE);
        var recipe = RedstoneFactoryThermal.find(tile.variant(), stone, ItemStack.EMPTY);
        int floor = (int) RedstoneFactoryThermal.minimumMeltingCost(stone, recipe);
        test.assertTrue(MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)), "Simulate at maximum speed");
        inventory(tile).setStackInSlot(0, stone.copy());
        supply(test, tile, 200_000);
        run(test, tile, 350);
        test.assertTrue(tile.energy() == 0 && inventory(tile).getStackInSlot(0).isEmpty(), "Cold batch at full cost");
        var resumed = reload(test, tile);
        inventory(resumed).setStackInSlot(0, stone.copy());
        inventory(resumed).setStackInSlot(1, stone.copy());
        supply(test, resumed, 350_000);
        run(test, resumed, 350);
        test.assertTrue(resumed.energy() == 0 && resumed.fluidStorage().contents().get(0).fluid().getAmount() == 3000,
                "Warm lane after reload costs 150,000 FE, next lane still costs 200,000 FE");
        test.assertTrue(MachineParts.get(resumed).install(1, new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), 8)), "Equip energy upgrades");
        inventory(resumed).setStackInSlot(0, stone.copy());
        supply(test, resumed, floor - 1);
        run(test, resumed, 350);
        test.assertTrue(resumed.paid(0) == floor - 1 && !inventory(resumed).getStackInSlot(0).isEmpty(), "One FE short stays unfinished");
        supply(test, resumed, 1);
        run(test, resumed, 1);
        test.assertTrue(resumed.fluidStorage().contents().get(0).fluid().getAmount() == 4000, "Guarded fourth batch");
        test.assertTrue(MachineParts.get(resumed).uninstallThermalUpgrade(1, true), "Remove the energy upgrades");
        test.runAfterDelay(102, () -> {
            inventory(resumed).setStackInSlot(0, stone.copy());
            supply(test, resumed, 150_000);
            run(test, resumed, 350);
            test.assertTrue(resumed.paid(0) == 150_000 && resumed.fluidStorage().contents().get(0).fluid().getAmount() == 4000,
                    "The same lane has cooled after 102 ticks and can no longer finish at the discounted cost");
            System.out.println("MKE_HEAT_OK cold=200000 warm=150000 floor=" + floor);
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void meteredMudAndBottleCostsAgreeWithJei(GameTestHelper test) {
        var tile = place(test, Variant.BASIC_BOTTLING);
        var water = new FluidStack(Fluids.WATER, 200);
        var dirt = new ItemStack(Items.DIRT);
        var player = nearby(test);
        var menu = (RedstoneFactoryMenu) tile.createMenu(1, player.getInventory(), player);
        player.getInventory().setItem(1, dirt.copy());
        var mud = (ThermalRecipe) test.getLevel().getRecipeManager().byKey(
                ResourceLocation.parse("thermal:machines/bottler/bottler_mud")).orElseThrow();
        var tank = tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        tank.fill(water.copy(), FluidAction.EXECUTE);
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, mud, true) == FactoryRecipeTransfer.Result.MISSING_FLUID,
                "A normal batch needs all 250 mB");
        install(test, tile, "mekenthalpy:metered_infusion_augment");
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, mud, true) == FactoryRecipeTransfer.Result.OK, "JEI permits 200 mB");
        var measured = RedstoneFactoryThermal.find(tile.variant(), List.of(dirt), ItemStack.EMPTY, water, null, true);
        var bottle = RedstoneFactoryThermal.find(tile.variant(), List.of(new ItemStack(Items.GLASS_BOTTLE)), ItemStack.EMPTY,
                new FluidStack(Fluids.WATER, 250), null, true);
        test.assertTrue(measured != null && measured.requiredFluid().getAmount() == 200 && bottle.requiredFluid().getAmount() == 250,
                "Do not discount recoverable water bottles");
        supply(test, tile, measured.energy());
        inventory(tile).setStackInSlot(0, dirt);
        run(test, tile, 1);
        var restored = reload(test, tile);
        run(test, restored, 300);
        test.assertTrue(restored.energy() == 0 && restored.fluidStorage().contents().get(0).fluid().isEmpty()
                && inventory(restored).getStackInSlot(restored.variant().outputStart(0)).is(Items.MUD), "Finish once on 200 mB");
        System.out.println("MKE_METERED_OK mud=200 bottle=250");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void slagSortingHonoursNativeLockedChances(GameTestHelper test) {
        var tile = place(test, Variant.BASIC_INDUCTION);
        install(test, tile, "mekenthalpy:slag_sorting_augment");
        test.assertTrue(!tile.canModifyAugment(1, item("mekenthalpy:heat_recovery_augment")), "Reject another machine's augment");
        var ore = List.of(new ItemStack(Items.IRON_ORE), ItemStack.EMPTY, ItemStack.EMPTY);
        var debris = List.of(new ItemStack(Items.ANCIENT_DEBRIS), ItemStack.EMPTY, ItemStack.EMPTY);
        var ordinary = RedstoneFactoryThermal.find(tile.variant(), ore, ItemStack.EMPTY);
        var sorted = RedstoneFactoryThermal.find(tile.variant(), ore, ItemStack.EMPTY, FluidStack.EMPTY, null, true);
        var locked = RedstoneFactoryThermal.find(tile.variant(), debris, ItemStack.EMPTY, FluidStack.EMPTY, null, true);
        test.assertTrue(ordinary.products().get(2).chance() == 0.2F && sorted.products().get(2).chance() == 0.45F
                        && sorted.products().get(1).chance() == 0.2F && locked.products().get(1).chance() == 0.2F,
                "Boost only the unlocked rich slag output, never other secondary products");
        System.out.println("MKE_SLAG_OK ordinary=0.2 sorted=0.45 locked=0.2");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void seedRecoveryRetainsOneAndStillChargesWater(GameTestHelper test) {
        var tile = place(test, Variant.BASIC_INSOLATING);
        install(test, tile, "mekenthalpy:seed_recovery_augment");
        var seeds = new ItemStack(Items.WHEAT_SEEDS);
        var water = new FluidStack(Fluids.WATER, 3000);
        var batch = RedstoneFactoryThermal.find(tile.variant(), List.of(seeds), ItemStack.EMPTY, water, null);
        int cost = batch.requiredFluid().getAmount();
        test.assertTrue(FactorySpecialization.recoverSeed(seeds) && !FactorySpecialization.recoverSeed(new ItemStack(Items.POTATO)),
                "Only approved seeds can be retained");
        tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new)
                .fill(new FluidStack(Fluids.WATER, cost), FluidAction.EXECUTE);
        supply(test, tile, batch.energy());
        inventory(tile).setStackInSlot(0, seeds.copy());
        run(test, tile, 1);
        tile.stockAugments().setItem(0, ItemStack.EMPTY);
        var restored = reload(test, tile);
        run(test, restored, 1 + batch.energy() / RedstoneFactoryThermal.basePower(restored.variant()));
        int output = restored.variant().outputStart(0);
        var slots = inventory(restored);
        test.assertTrue(ItemStack.matches(slots.getStackInSlot(0), seeds) && slots.getStackInSlot(output).is(Items.WHEAT)
                        && slots.getStackInSlot(output + 1).is(Items.WHEAT_SEEDS) && restored.energy() == 0
                        && restored.fluidStorage().contents().get(0).fluid().isEmpty(), "Retain one input, settle full costs and harvest. "
                        + slots.getStackInSlot(0) + " -> " + slots.getStackInSlot(output) + ", " + slots.getStackInSlot(output + 1)
                        + " paid=" + restored.paid(0) + "/" + batch.energy() + " FE left=" + restored.energy()
                        + " water=" + restored.fluidStorage().contents().get(0).fluid().getAmount());
        System.out.println("MKE_SEED_OK retained=1 water=" + cost + " energy=" + batch.energy());
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void auxiliaryCactusVoidsOnlyNewSecondaryOverflow(GameTestHelper test) {
        var tile = place(test, Variant.BASIC_PULVERIZING);
        var slots = inventory(tile);
        int out = tile.variant().outputStart(0);
        slots.setStackInSlot(out, new ItemStack(Items.CLAY_BALL, 63));
        for (int i = 1; i < tile.variant().outputsPerLine(); i++) {
            slots.setStackInSlot(out + i, new ItemStack(Items.STONE, 64));
        }
        var input = new ItemStack(Items.STRUCTURE_BLOCK);
        var plan = RedstoneFactoryThermal.find(tile.variant(), input, ItemStack.EMPTY);
        slots.setStackInSlot(0, input.copy());
        supply(test, tile, 2 * plan.energy());
        run(test, tile, 5);
        test.assertTrue(tile.energy() == 2 * plan.energy() && slots.getStackInSlot(0).getCount() == 1,
                "No voiding by default");
        slots.setStackInSlot(0, ItemStack.EMPTY);
        run(test, tile, 1);
        install(test, tile, "thermal:machine_null_augment");
        slots.setStackInSlot(0, input.copy());
        run(test, tile, 10);
        test.assertTrue(slots.getStackInSlot(0).isEmpty() && slots.getStackInSlot(out).getCount() == 64
                        && tile.energy() == plan.energy(), "Just the flint can be discarded");
        slots.setStackInSlot(0, input.copy());
        run(test, tile, 10);
        test.assertTrue(slots.getStackInSlot(0).getCount() == 1 && tile.energy() == plan.energy(), "Primary output always needs room");
        for (int i = 1; i < tile.variant().outputsPerLine(); i++) {
            test.assertTrue(ItemStack.matches(slots.getStackInSlot(out + i), new ItemStack(Items.STONE, 64)), "Preserve every existing stack");
        }
        System.out.println("MKE_CACTUS_OK voided=1 mainProtected=true");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void cycleChainsOnlyTheNewPrimaryThroughAnEmptyLane(GameTestHelper test) {
        var tile = place(test, Variant.BASIC_CENTRIFUGING);
        install(test, tile, "thermal:machine_cycle_augment");
        var slots = inventory(tile);
        int out = tile.variant().outputStart(0);
        var input = new ItemStack(Items.SMOOTH_RED_SANDSTONE_STAIRS);
        var next = new ItemStack(Items.CHISELED_RED_SANDSTONE);
        int first = RedstoneFactoryThermal.find(tile.variant(), input, ItemStack.EMPTY).energy();
        int second = RedstoneFactoryThermal.find(tile.variant(), next, ItemStack.EMPTY).energy();
        slots.setStackInSlot(out, next.copyWithCount(7));
        slots.setStackInSlot(0, input.copy());
        supply(test, tile, first);
        run(test, tile, 10);
        test.assertTrue(ItemStack.matches(slots.getStackInSlot(0), next) && slots.getStackInSlot(out).getCount() == 7,
                "Route exactly the new intermediate to the next valid operation");
        supply(test, tile, second);
        run(test, tile, 10);
        test.assertTrue(slots.getStackInSlot(0).isEmpty() && slots.getStackInSlot(out).getCount() == 7
                        && slots.getStackInSlot(out + 1).is(Items.RED_SAND) && tile.energy() == 0, "Finish and charge both batches");
        slots.setStackInSlot(0, input.copyWithCount(2));
        supply(test, tile, first);
        run(test, tile, 10);
        test.assertTrue(ItemStack.matches(slots.getStackInSlot(0), input) && slots.getStackInSlot(out).getCount() == 8,
                "Never overwrite a non-empty feed");
        System.out.println("MKE_CYCLE_OK stages=2 reserved=7");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void specializationsUseOnlyTheStockPanelAndSurviveEveryTier(GameTestHelper test) {
        var player = nearby(test);
        var equipment = player.getInventory();
        for (var base : List.of(Variant.BASIC_MELTING, Variant.BASIC_BOTTLING, Variant.BASIC_INDUCTION,
                Variant.BASIC_INSOLATING, Variant.BASIC_SIEVING)) {
            var tile = place(test, base);
            var menu = (RedstoneFactoryMenu) tile.createMenu(1, equipment, player);
            var source = menu.slots.stream().filter(slot -> slot.container == equipment && slot.getSlotIndex() == 9)
                    .findFirst().orElseThrow();
            ItemStack allowed = ItemStack.EMPTY;
            for (var effect : FactorySpecialization.values()) {
                var part = item("mekenthalpy:" + effect.itemName());
                test.assertTrue(menu.stockAugments().get(0).mayPlace(part) == effect.supports(base),
                        "Only accept the matching specialization for " + base);
                if (effect.supports(base)) {
                    allowed = part;
                }
            }
            test.assertTrue(!allowed.isEmpty(), "Registered part for " + base);
            source.set(allowed.copyWithCount(2));
            test.assertTrue(!menu.quickMoveStack(player, source.index).isEmpty() && source.getItem().getCount() == 1
                    && ItemStack.matches(menu.stockAugments().get(0).getItem(), allowed)
                    && menu.quickMoveStack(player, source.index).isEmpty() && source.getItem().getCount() == 1,
                    "Shift-click installs exactly one compatible augment on " + base);
            source.set(ItemStack.EMPTY);
            var tier = base;
            for (var installer : List.of(MekanismItems.ADVANCED_TIER_INSTALLER, MekanismItems.ELITE_TIER_INSTALLER,
                    MekanismItems.ULTIMATE_TIER_INSTALLER)) {
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(installer.get()));
                test.assertTrue(useInstaller(player, tile.getBlockPos()).consumesAction(), "Upgrade " + tier);
                tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
                tier = tier.next();
                test.assertTrue(tile.variant() == tier && ItemStack.matches(tile.stockAugments().getItem(0), allowed),
                        "Keep the original augmentation slot on " + tier);
            }
            var last = (RedstoneFactoryMenu) tile.createMenu(2, equipment, player);
            var returned = last.quickMoveStack(player, last.stockAugments().get(0).index);
            test.assertTrue(ItemStack.matches(returned, allowed) && tile.stockAugments().isEmpty()
                    && equipment.countItem(allowed.getItem()) == 1, "Recover one original item at the ultimate tier");
        }
        System.out.println("MKE_SPECIALIZATION_PANEL_OK parts=5 tiers=4");
        test.succeed();
    }
}
