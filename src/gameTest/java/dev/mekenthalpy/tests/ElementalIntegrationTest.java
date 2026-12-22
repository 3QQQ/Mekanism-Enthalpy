package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.ThermalMediatorBlock;
import dev.mekenthalpy.machine.ThermalMediatorTile;
import dev.mekenthalpy.recipe.ElementalRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyelementsqa")
@PrefixGameTestTemplate(false)
public final class ElementalIntegrationTest {
    private static final BlockPos P = new BlockPos(2, 2, 2);

    private static void fit(GameTestHelper t, TileEntityMekanism tile, ItemStack part) {
        t.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                == MachineUpgrades.InstallResult.INSTALLED, "No component on " + tile.getBlockState());
        var result = MachineUpgrades.installAugment(tile, 0, part);
        t.assertTrue(result == MachineUpgrades.InstallResult.INSTALLED && part.isEmpty(), "No specialization: " + result);
    }

    private static void tick(GameTestHelper t, TileEntityMekanism tile) {
        TileEntityMekanism.tickServer(t.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }

    private static BlockEntity restore(GameTestHelper t, TileEntityMekanism be) {
        var level = t.getLevel();
        var saved = be.saveWithFullMetadata(level.registryAccess());
        var result = BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), saved, level.registryAccess());
        t.assertTrue(result != null, "Missing block entity");
        result.setLevel(level);
        level.setBlockEntity(result);
        return result;
    }

    private static long burn(GameTestHelper t, CombustionDynamoTile tile) {
        long total = 0;
        for (int i = 0; i < 2000; i++) {
            tick(t, tile);
            total += tile.energy().getEnergy();
            tile.energy().setEnergy(0);
            if (tile.burnRemaining() == 0) return total;
        }
        throw new AssertionError("Burn never finished");
    }

    @GameTest(template = "phase2", batch = "enthalpyPairs")
    public static void allFourElementPairsAndPhaseChanges(GameTestHelper t) {
        var level = t.getLevel();
        var names = List.of("pyrotheum", "cryotheum", "aerotheum", "petrotheum");
        var rules = level.getRecipeManager().getAllRecipesFor(ElementalRecipe.TYPE.get());
        t.assertTrue(rules.size() == 17, "Missing elemental recipes: " + rules.size());
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            var id = ResourceLocation.parse("mekenthalpy:" + name);
            var dust = BuiltInRegistries.ITEM.getOptional(id.withSuffix("_dust")).orElseThrow();
            var fluid = BuiltInRegistries.FLUID.getOptional(id).orElseThrow();
            var partner = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekenthalpy:" + names.get(i ^ 1) + "_dust")).orElseThrow();
            t.assertTrue(level.getRecipeManager().byKey(id.withSuffix("_dust")).isPresent() && fluid.getBucket() != Items.AIR, "Dust and bucket " + id);
            t.setBlock(P, RockMelterBlocks.BLOCK.get());
            RockMelterTile melter = t.getBlockEntity(P);
            melter.getInventorySlots(null).get(1).setStack(new ItemStack(dust));
            melter.energy().setEnergy(10_000);
            for (int step = 0; step < 100; step++) tick(t, melter);
            var melt = melter.outputTank(0).getFluid().copy();
            t.assertTrue(melt.getFluid() == fluid && melt.getAmount() == 250 && melter.energy().getEnergy() == 0, "Melting " + id);
            t.setBlock(P, ColdFormerBlocks.Variant.MACHINE.block());
            ColdFormerTile chiller = t.getBlockEntity(P);
            chiller.getFluidTanks(null).getFirst().setStack(melt.copy());
            chiller.energy().setEnergy(18_000);
            for (int step = 0; step < 145; step++) tick(t, chiller);
            t.assertTrue(chiller.getFluidTanks(null).getFirst().isEmpty() && chiller.getInventorySlots(null).stream()
                    .anyMatch(slot -> slot.getStack().is(dust) && slot.getCount() == 1), "Recover one dust " + id);
            t.setBlock(P, Variant.REACTANT.block());
            CombustionDynamoTile reactor = t.getBlockEntity(P);
            var rule = rules.stream().map(h -> h.value()).filter(v -> v.kind() == ElementalRecipe.Kind.REACTION && v.fluid().test(melt))
                    .findFirst().orElseThrow();
            reactor.getInventorySlots(null).getFirst().setStack(new ItemStack(partner));
            reactor.fuelTank().setStack(melt);
            long output = burn(t, reactor);
            t.assertTrue(reactor.fuelTank().getFluidAmount() == 250 - rule.fluid().amount()
                    && reactor.getInventorySlots(null).getFirst().isEmpty() && output == (long) rule.ticks() * rule.rate(),
                    "Paired conversion " + name + " gave " + output);
        }
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "enthalpyPairSave")
    public static void pairedIgnitionIsAtomicAndTheTailSurvivesRemoval(GameTestHelper t) {
        t.setBlock(P, Variant.REACTANT.block());
        CombustionDynamoTile tile = t.getBlockEntity(P);
        var level = t.getLevel();
        var pos = tile.getBlockPos();
        var side = RelativeSide.LEFT.getDirection(tile.getDirection());
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        var pump = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        var ice = EnthalpyItems.CRYOTHEUM_DUST.toStack();
        t.assertTrue(input != null && pump != null && input.insertItem(0, ice, false).isEmpty(), "Shared input face");
        t.assertTrue(pump.fill(EnthalpyFluids.PYROTHEUM.asStack(124), FluidAction.EXECUTE) == 124, "Wrong liquid");
        tick(t, tile);
        t.assertTrue(tile.energy().getEnergy() == 0 && !tile.getInventorySlots(null).getFirst().isEmpty(), "Short by one mB");
        pump.fill(EnthalpyFluids.PYROTHEUM.asStack(1), FluidAction.EXECUTE);
        var reject = EnthalpyItems.ISENTROPIC_RESERVOIR_AUGMENT.toStack();
        t.assertTrue(MachineUpgrades.installAugment(tile, 0, reject) == MachineUpgrades.InstallResult.WRONG_MACHINE
                && !reject.isEmpty(), "Wrong specialization");
        fit(t, tile, EnthalpyItems.ELEMENTAL_CATALYZER_AUGMENT.toStack());
        tile.energy().setEnergy(tile.energy().getMaxEnergy() - 191);
        tick(t, tile);
        t.assertTrue(tile.fuelTank().getFluidAmount() == 125 && !tile.getInventorySlots(null).getFirst().isEmpty(), "No room for a whole ignition");
        tile.energy().setEnergy(0);
        tick(t, tile);
        t.assertTrue(tile.energy().getEnergy() == 192 && tile.fuelTank().isEmpty() && tile.getInventorySlots(null).getFirst().isEmpty(), "Specialized first tick");
        tile.energy().setEnergy(tile.energy().getMaxEnergy());
        int debt = tile.burnRemaining();
        tick(t, tile);
        t.assertTrue(debt == tile.burnRemaining(), "Full buffer cannot spend the rest of a burn");
        tile.energy().setEnergy(0);
        var restored = (CombustionDynamoTile) restore(t, tile);
        MachineUpgrades.removeAugment(restored, 0);
        long sum = 192 + burn(t, restored);
        t.assertTrue(sum == 88_320, "One 800 x 96 J burn at 115%, got " + sum);
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "enthalpyCooling")
    public static void coolingAndClosedLoopHaveDifferentCosts(GameTestHelper t) {
        t.setBlock(P, Variant.LAVA.block());
        CombustionDynamoTile lava = t.getBlockEntity(P);
        fit(t, lava, EnthalpyItems.ISENTROPIC_RESERVOIR_AUGMENT.toStack());
        lava.fuelTank().setStack(new FluidStack(Fluids.LAVA, 125));
        lava.coolant().setStack(EnthalpyFluids.CRYOTHEUM.asStack(7));
        tick(t, lava);
        t.assertTrue(lava.burnRemaining() == 0 && lava.fuelTank().getFluidAmount() == 125, "Missing cold reserve");
        lava.coolant().setStack(EnthalpyFluids.CRYOTHEUM.asStack(8));
        long energy = burn(t, lava);
        t.assertTrue(lava.coolant().isEmpty() && lava.fuelTank().isEmpty() && energy == 10_560, "Open cooling " + energy);
        t.setBlock(P, Variant.LIQUID.block());
        CombustionDynamoTile liquid = t.getBlockEntity(P);
        fit(t, liquid, EnthalpyItems.CLOSED_LOOP_COOLING_AUGMENT.toStack());
        liquid.fuelTank().setStack(EnthalpyFluids.BIOMASS_OIL.asStack(250));
        liquid.coolant().setStack(EnthalpyFluids.CRYOTHEUM.asStack(500));
        var result = burn(t, liquid);
        t.assertTrue(result == 9_280 && liquid.coolant().getFluidAmount() == 500 && liquid.fuelTank().isEmpty(), "Closed cooling " + result);
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "enthalpyMineral")
    public static void oneBlockedLaneNeitherConsumesNorRerollsOtherLanes(GameTestHelper t) {
        for (boolean mill : List.of(true, false)) {
            var basic = mill ? InductionReclaimerBlocks.Variant.BASIC_PULVERIZING : InductionReclaimerBlocks.Variant.BASIC;
            var advanced = mill ? InductionReclaimerBlocks.Variant.ADVANCED_PULVERIZING : InductionReclaimerBlocks.Variant.ADVANCED;
            t.setBlock(P, basic.block());
            InductionReclaimerTile machine = t.getBlockEntity(P);
            fit(t, machine, mill ? EnthalpyItems.TECTONIC_INITIATOR_AUGMENT.toStack() : EnthalpyItems.PYRO_CONCENTRATOR_AUGMENT.toStack());
            int dose = mill ? 25 : 50;
            var fluid = mill ? EnthalpyFluids.PETROTHEUM : EnthalpyFluids.PYROTHEUM;
            var slots = machine.getInventorySlots(null);
            for (int i : new int[]{0, 5, 9}) slots.get(i).setStack(new ItemStack(Items.IRON_ORE));
            slots.get(2).setStack(new ItemStack(Items.STONE, 64));
            machine.energy().setEnergy(60_000);
            tick(t, machine);
            t.assertTrue(machine.energyUsed() == 0, "Eligible recipes must wait for their process fluid");
            t.assertTrue(machine.elementalTank().insert(fluid.asStack(3 * dose), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "Element inlet");
            tick(t, machine);
            int fee = mill ? 192 : 200; // Hardened component halves duration at double power.
            t.assertTrue(machine.progressTicks(0) == 0 && machine.progressTicks(1) == 1 && machine.progressTicks(2) == 1
                    && machine.byproductChance(1) == (mill ? 1450 : 3100)
                    && machine.elementalTank().getFluidAmount() == dose && machine.energyUsed() == 2L * fee,
                    "Blocked lane or charge " + mill + " " + machine.energyUsed() + " " + machine.byproductChance(1)
                            + " " + machine.elementalTank().getFluidAmount());
            var reg = t.getLevel().registryAccess();
            var tag = machine.saveWithoutMetadata(reg).getList("mekenthalpy_metal_reclaiming_lines", 10);
            var roll = tag.getCompound(1).getCompound("mineral");
            t.assertTrue(roll.getInt("element_primary") == (mill ? 12500 : 13000), "No paid sample");
            var old = machine.getUpgradeData(reg);
            t.setBlock(P, advanced.block());
            InductionReclaimerTile factory = t.getBlockEntity(P);
            factory.parseUpgradeData(reg, old);
            t.assertTrue(factory.elementalTank().getFluidAmount() == dose && factory.progressTicks(1) == 1
                    && factory.saveWithoutMetadata(reg).getList("mekenthalpy_metal_reclaiming_lines", 10)
                    .getCompound(1).getCompound("mineral").equals(roll), "Factory migration changed paid work");
            MachineUpgrades.removeAugment(factory, 0);
            tick(t, factory);
            t.assertTrue(factory.energyUsed() == 2L * fee, "Removing augment discounted a paid batch");
            for (int i = 0; i < 100 && factory.progressTicks(1) > 0; i++) tick(t, factory);
            t.assertTrue(factory.getInventorySlots(null).get(7).getCount() == roll.getInt("primary")
                    && factory.elementalTank().getFluidAmount() == dose && factory.getInventorySlots(null).get(0).getCount() == 1,
                    "Paid result changed, was charged twice or blocked input was spent");
        }
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "enthalpyCoolingLoad", timeoutTicks = 160)
    public static void loadBasedCoolingRespectsIdleAndCannotStack(GameTestHelper t) {
        t.setBlock(P, InductionReclaimerBlocks.Variant.BASIC_PULVERIZING.block());
        InductionReclaimerTile machine = t.getBlockEntity(P);
        t.setBlock(P.east(), ThermalMediatorBlock.BLOCK.get());
        t.setBlock(P.west(), ThermalMediatorBlock.BLOCK.get());
        ThermalMediatorTile a = t.getBlockEntity(P.east()), b = t.getBlockEntity(P.west());
        a.coolant().setStack(new FluidStack(Fluids.WATER, 1000));
        b.coolant().setStack(new FluidStack(Fluids.WATER, 1000));
        for (int index : new int[]{0, 5, 9}) machine.getInventorySlots(null).get(index).setStack(new ItemStack(Items.IRON_ORE, 2));
        t.runAfterDelay(8, () -> {
            t.assertTrue(a.coolant().getFluidAmount() + b.coolant().getFluidAmount() == 2000, "Idle cooling consumed water");
            machine.energy().setEnergy(90_000);
            t.runAfterDelay(45, () -> {
                int used = 2000 - a.coolant().getFluidAmount() - b.coolant().getFluidAmount();
                int progress = machine.progressTicks(0);
                t.assertTrue(used > 0 && used % 4 == 0 && used <= 36 && Math.abs(progress - 45 - used / 4) <= 1
                        && machine.energy().getEnergy() == 90_000L - 240L * progress,
                        "Mediators stacked or duplicated work: " + used + " mB, " + progress + " ticks, " + machine.energy().getEnergy() + " J");
                machine.energy().setEnergy(0);
                t.runAfterDelay(12, () -> {
                    t.assertTrue(2000 - a.coolant().getFluidAmount() - b.coolant().getFluidAmount() == used, "Idle target kept paying");
                    t.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "enthalpyHeat", timeoutTicks = 240)
    public static void cogenerationSuppliesAnActualConductorAndMediator(GameTestHelper t) {
        var level = t.getLevel();
        var at = t.absolutePos(P.above(8));
        level.setBlockAndUpdate(at, Variant.REACTANT.block().defaultBlockState());
        level.setBlockAndUpdate(at.east(2), ThermalMediatorBlock.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(at.east(), MekanismBlocks.BASIC_THERMODYNAMIC_CONDUCTOR.get().defaultBlockState());
        level.setBlockAndUpdate(at.east(3), Variant.SOLID.block().defaultBlockState());
        var source = (CombustionDynamoTile) level.getBlockEntity(at);
        var mediator = (ThermalMediatorTile) level.getBlockEntity(at.east(2));
        var target = (CombustionDynamoTile) level.getBlockEntity(at.east(3));
        fit(t, source, EnthalpyItems.COGENERATION_AUGMENT.toStack());
        source.getInventorySlots(null).getFirst().setStack(EnthalpyItems.CRYOTHEUM_DUST.toStack());
        source.fuelTank().setStack(EnthalpyFluids.PYROTHEUM.asStack(125));
        mediator.coolant().setStack(EnthalpyFluids.AEROTHEUM.asStack(1000));
        target.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL, 4));
        double initial = mediator.temperature();
        tick(t, source);
        t.assertTrue(source.energy().getEnergy() == 60 && source.generatedLastTick() == 60 && source.heatShare() == 3750 && source.temperature() > 0,
                "A 96 J reaction must split into 60 electric and 36 thermal");
        t.runAfterDelay(120, () -> {
            int used = 1000 - mediator.coolant().getFluidAmount();
            t.assertTrue(mediator.temperature() > initial && used > 134 && used <= 200
                    && Math.abs(target.energy().getEnergy() - (120L + used / 2) * 40) <= 40 && source.energy().getEnergy() % 60 == 0,
                    "Heat transfer, assisted work or actual burn accounting failed: " + initial + " -> " + mediator.temperature()
                    + " K, " + used + " mB, " + target.energy().getEnergy() + " J");
            t.succeed();
        });
    }
    @GameTest(template = "phase2", batch = "elementPipe", timeoutTicks = 320)
    public static void pipeFeedsOnePaidReactionWithoutBurningAtCapacity(GameTestHelper t) {
        t.setBlock(P, Variant.REACTANT.block());
        CombustionDynamoTile reactor = t.getBlockEntity(P);
        var level = t.getLevel();
        var side = RelativeSide.LEFT.getDirection(reactor.getDirection());
        var pos = reactor.getBlockPos();
        var feed = pos.relative(side, 2);
        level.setBlockAndUpdate(feed, RockMelterBlocks.BLOCK.get().defaultBlockState());
        var melter = (RockMelterTile) level.getBlockEntity(feed);
        melter.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        level.setBlockAndUpdate(pos.relative(side), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        long capacity = reactor.energy().getMaxEnergy();
        reactor.energy().setEnergy(capacity);
        reactor.getInventorySlots(null).getFirst().setStack(EnthalpyItems.CRYOTHEUM_DUST.toStack(2));
        melter.getInventorySlots(null).get(1).setStack(EnthalpyItems.PYROTHEUM_DUST.toStack());
        melter.energy().setEnergy(10_000);
        t.runAfterDelay(220, () -> {
            t.assertTrue(melter.outputTank(0).isEmpty() && reactor.fuelTank().getFluidAmount() == 250
                    && reactor.burnRemaining() == 0 && reactor.getInventorySlots(null).getFirst().getCount() == 2,
                    "Pipe lost fluid or full reactor consumed a pair");
            reactor.energy().setEnergy(capacity - 96);
            t.runAfterDelay(20, () -> {
                t.assertTrue(reactor.burnRemaining() == 799 && reactor.fuelTank().getFluidAmount() == 125
                        && reactor.getInventorySlots(null).getFirst().getCount() == 1 && reactor.energy().getEnergy() == capacity,
                        "One free tick must start exactly one reaction");
                t.succeed();
            });
        });
    }
}
