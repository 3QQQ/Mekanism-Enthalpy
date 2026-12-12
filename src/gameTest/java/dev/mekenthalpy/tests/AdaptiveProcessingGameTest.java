package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import cofh.thermal.lib.util.recipes.ThermalRecipe;
import com.google.gson.JsonParser;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransfer;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.integration.thermal.adaptive.ProcessingReload;
import dev.mekenthalpy.integration.thermal.adaptive.ProcessingRules;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.*;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdaptiveProcessingGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void countedCrushingUsesTheSameNativeRecipeInBothMachines(GameTestHelper test) {
        var recipe = (ThermalRecipe) test.getLevel().getRecipeManager()
                .byKey(ResourceLocation.parse("mekenthalpy:adaptive/mekanism_crushing/minecraft/structure_void")).orElseThrow();
        var reserved = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, new ItemStack(Items.BARRIER), ItemStack.EMPTY);
        test.assertTrue(reserved != null && reserved.products().get(0).stack().is(Items.AMETHYST_SHARD) && reserved.energy() == 750,
                "Respect the specialized Thermal recipe even when a shared MEK tag also covers this input");
        var source = new ItemStack(Items.STRUCTURE_VOID, 2);
        var mapped = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, source, ItemStack.EMPTY);
        test.assertTrue(mapped != null && mapped.inputCounts().equals(List.of(2)) && mapped.products().get(0).stack().getCount() == 3
                        && mapped.products().get(0).stack().is(Items.CLAY_BALL) && mapped.energy() == 1280,
                "Retain source quantity and all products. Got " + mapped);
        var nativeMachine = (MachineBlockEntity) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.PULVERIZER);
        var original = nativeMachine.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(AssertionError::new);
        test.assertTrue(original.insertItem(0, source.copy(), false).isEmpty(), "The stock Thermal machine accepts this derived input");
        nativeMachine.getEnergyStorage().setEnergyStored(mapped.energy());
        test.setBlock(POS.east(2), Variant.BASIC_PULVERIZING.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(POS.east(2));
        var player = nearby(test);
        var menu = (RedstoneFactoryMenu) factory.createMenu(7, player.getInventory(), player);
        player.getInventory().setItem(2, source.copyWithCount(1));
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, recipe, true) == FactoryRecipeTransfer.Result.MISSING_ITEMS,
                "JEI must reject a one-item transfer for a two-item MEK input");
        player.getInventory().setItem(2, source.copy());
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, recipe, true) == FactoryRecipeTransfer.Result.OK, "JEI preview uses both inputs");
        inventory(factory).setStackInSlot(0, source.copy());
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new).receiveEnergy(mapped.energy(), false);
        test.runAfterDelay(105, () -> {
            var result = inventory(factory).getStackInSlot(factory.variant().outputStart(0));
            int output = 0;
            for (int index = 1; index < original.getSlots(); index++) {
                var slot = original.getStackInSlot(index);
                if (slot.is(Items.CLAY_BALL)) {
                    output += slot.getCount();
                }
            }
            test.assertTrue(output == 3 && result.is(Items.CLAY_BALL) && result.getCount() == 3 && nativeMachine.getEnergyStorage().getEnergyStored() == 0
                            && factory.energy() == 0 && inventory(factory).getStackInSlot(0).isEmpty() && original.getStackInSlot(0).isEmpty(),
                    "Both machines must use two inputs and exactly 1,280 FE to produce three clay balls");
            System.out.println("MKE_ADAPTIVE_CRUSH_OK amount=2 output=3 cost_fe=1280 native=true factory=true");
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void onlyRoundTripPressingRecipesUseReusableDies(GameTestHelper test) {
        for (boolean nine : List.of(false, true)) {
            var small = new ItemStack(nine ? Items.DEAD_BUBBLE_CORAL_FAN : Items.DEAD_TUBE_CORAL_FAN, nine ? 9 : 4);
            var large = new ItemStack(nine ? Items.DEAD_BUBBLE_CORAL_BLOCK : Items.DEAD_TUBE_CORAL_BLOCK);
            var die = HoldingGameTest.item(nine ? "thermal:press_packing_3x3_die" : "thermal:press_packing_2x2_die");
            var pack = RedstoneFactoryThermal.find(Variant.BASIC_PRESSING, small, die);
            var unpack = RedstoneFactoryThermal.find(Variant.BASIC_PRESSING, large, HoldingGameTest.item("thermal:press_unpacking_die"));
            test.assertTrue(pack != null && unpack != null && pack.inputCounts().get(0) == small.getCount()
                            && pack.energy() == 160 && ItemStack.matches(pack.products().get(0).stack(), large)
                            && ItemStack.matches(unpack.products().get(0).stack(), small), "Exact reversible press shape " + small);
        }
        test.assertTrue(RedstoneFactoryThermal.find(Variant.BASIC_PRESSING, new ItemStack(Items.DEAD_FIRE_CORAL_FAN, 4),
                        HoldingGameTest.item("thermal:press_packing_2x2_die")) == null, "Reject a lossy four-to-three round trip");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void metalInferenceNeedsTheSameDustAndIngotTag(GameTestHelper test) {
        var ingot = new ItemStack(Items.DEAD_BUBBLE_CORAL);
        var direct = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, ingot, ItemStack.EMPTY);
        var raw = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, new ItemStack(Items.DEAD_FIRE_CORAL), ItemStack.EMPTY);
        var ore = RedstoneFactoryThermal.find(Variant.BASIC_PULVERIZING, new ItemStack(Items.DEAD_HORN_CORAL), ItemStack.EMPTY);
        test.assertTrue(direct != null && direct.energy() == 640 && direct.products().get(0).stack().is(Items.DEAD_TUBE_CORAL)
                        && raw != null && raw.products().size() == 2 && raw.products().get(1).chance() == 0.25F
                        && ore != null && ore.products().get(0).stack().getCount() == 2 && ore.products().get(1).chance() == 0.20F,
                "Metal milling outputs " + direct + " / " + raw + " / " + ore);
        var smelt = RedstoneFactoryThermal.find(Variant.BASIC_INDUCTION,
                List.of(new ItemStack(Items.DEAD_TUBE_CORAL), ItemStack.EMPTY, ItemStack.EMPTY), ItemStack.EMPTY);
        test.assertTrue(smelt != null && smelt.energy() == 1920 && smelt.xp() == 0.25F && ItemStack.matches(smelt.products().get(0).stack(), ingot),
                "Preserve the original blast output and experience " + smelt);
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void tinkersIronReturnsTheOriginalIngotVolumeWithoutConsumingItsCast(GameTestHelper test) {
        if (!ModList.get().isLoaded("tconstruct")) {
            test.succeed();
            return;
        }
        var iron = ForgeRegistries.FLUIDS.getValue(ResourceLocation.parse("tconstruct:molten_iron"));
        var melt = RedstoneFactoryThermal.find(Variant.BASIC_MELTING, new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY);
        test.assertTrue(melt != null && melt.fluid() != null && melt.fluid().outputs().get(0).getFluid() == iron
                        && melt.fluid().outputs().get(0).getAmount() == 90, "Read the installed Tinkers iron melt " + melt);
        var mold = HoldingGameTest.item("thermal:chiller_ingot_cast");
        var cast = RedstoneFactoryThermal.find(Variant.BASIC_CHILLING, List.of(), mold, new FluidStack(iron, 90), null);
        test.assertTrue(cast != null && cast.requiredFluid().getAmount() == 90 && cast.products().get(0).stack().is(Items.IRON_INGOT),
                "Recast iron using the Thermal ingot mold " + cast + " mB=" + (cast == null ? 0 : cast.requiredFluid().getAmount()));
        test.setBlock(POS, Variant.BASIC_MELTING.block());
        var heater = (RedstoneFactoryTile) test.getBlockEntity(POS);
        inventory(heater).setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        heater.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new).receiveEnergy(melt.energy(), false);
        for (int tick = 0; tick < 500 && heater.energy() > 0; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), heater.getBlockPos(), heater.getBlockState(), heater);
        }
        var molten = heater.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new)
                .drain(1000, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        test.assertTrue(molten.getFluid() == iron && molten.getAmount() == 90 && heater.energy() == 0
                        && inventory(heater).getStackInSlot(0).isEmpty(), "Debit exactly one ingot and its melting cost");
        test.setBlock(POS.east(2), Variant.BASIC_CHILLING.block());
        var chiller = (RedstoneFactoryTile) test.getBlockEntity(POS.east(2));
        var inlet = chiller.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        test.assertTrue(chiller.insertCatalyst(mold.copy(), false).isEmpty()
                        && inlet.fill(molten, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 90,
                "Use the actual molten product and a reusable Thermal mold");
        chiller.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new).receiveEnergy(cast.energy(), false);
        for (int tick = 0; tick < 500 && chiller.energy() > 0; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), chiller.getBlockPos(), chiller.getBlockState(), chiller);
        }
        test.assertTrue(chiller.energy() == 0 && inlet.getFluidInTank(0).isEmpty() && chiller.catalystCount() == 1
                        && ItemStack.matches(inventory(chiller).getStackInSlot(chiller.variant().outputStart(0)), new ItemStack(Items.IRON_INGOT)),
                "Charge exactly once and return the original ingot without consuming its cast");
        System.out.println("MKE_TINKERS_IRON_OK fluid=90 melt_fe=" + melt.energy() + " cast_fe=" + cast.energy());
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void logSawingRollsAndRecoversSawdustPerOperation(GameTestHelper test) {
        var recipe = ProcessingReload.generated().stream()
                .filter(dev.mekenthalpy.integration.thermal.adaptive.AdaptiveSawingRecipe.class::isInstance)
                .map(dev.mekenthalpy.integration.thermal.adaptive.AdaptiveSawingRecipe.class::cast).findFirst().orElseThrow();
        var log = recipe.getInput().getRepresentations().get(0);
        var output = recipe.getMainOutputDefinition().get(0);
        var roll = recipe.getOutput(log);
        int amount = 0;
        for (int attempt = 0; attempt < 512; attempt++) {
            int count = roll.nextSecondaryOutput().getCount();
            test.assertTrue(count == 1 || count == 2, "A cut gives one sawdust with one possible bonus");
            amount += count;
        }
        test.assertTrue(amount > 512 && amount < 1024 && recipe.getSecondaryChance() == 0.25 && roll.getMaxSecondaryOutput().getCount() == 2,
                "Both possible roll results occurred");
        var tile = (mekanism.common.tile.base.TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.PRECISION_SAWMILL);
        var parts = dev.mekenthalpy.integration.thermal.MachineParts.get(tile);
        tile.getComponent().addUpgrades(mekanism.api.Upgrade.ENERGY, 8);
        tile.getComponent().addUpgrades(mekanism.api.Upgrade.SPEED, 8);
        var recovery = dev.mekenthalpy.integration.thermal.MekThermalPart.SAWDUST;
        test.assertTrue(parts.install(0, dev.mekenthalpy.integration.thermal.MekThermalPart.ANTIMATTER.stack())
                        && parts.install(5, recovery.stack()) && !parts.install(1, recovery.stack()), "Allow a single sawdust recovery augment");
        for (int index = 1; index <= 4; index++) {
            test.assertTrue(parts.install(index, dev.mekenthalpy.integration.thermal.MekThermalPart.SPEED.stack()), "Install speed " + index);
        }
        var energy = CrossSmelterGameTest.mekEnergy(tile);
        var cost = energy.getEnergyPerTick().copy();
        var input = tile.getInventorySlots(null).stream().filter(mekanism.common.inventory.slot.InputInventorySlot.class::isInstance)
                .findFirst().orElseThrow();
        var outputs = tile.getInventorySlots(null).stream().filter(mekanism.common.inventory.slot.OutputInventorySlot.class::isInstance).toList();
        int batches = Math.min(6, output.getMaxStackSize() / output.getCount());
        input.setStack(log.copyWithCount(batches));
        energy.setEnergy(cost.multiply(batches));
        test.runAfterDelay(8, () -> {
            test.assertTrue(input.isEmpty() && energy.getEnergy().isZero() && outputs.get(0).getStack().is(output.getItem())
                            && outputs.get(0).getCount() == batches * output.getCount() && outputs.get(1).getCount() == batches * 2,
                    "Exactly one recovery per paid operation, input " + input.getCount() + " products " + outputs.get(0).getStack()
                            + " / " + outputs.get(1).getStack() + " remaining " + energy.getEnergy());
            System.out.println("MKE_SAWDUST_RECOVERY_OK batches=" + batches + " boards=" + outputs.get(0).getCount() + " dust=" + outputs.get(1).getCount());
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void packLimitsAndDisabledRulesHaveExplicitBounds(GameTestHelper test) {
        var sample = ProcessingRules.parse(JsonParser.parseString(
                "{\"max_operations_per_tick\":7,\"excluded_sources\":[\"example\"],\"rules\":{\"metal_blasting\":{\"enabled\":false}}}").getAsJsonObject());
        test.assertTrue(!sample.active("metal_blasting") && sample.maxOperations() == 7 && !sample.allows(ResourceLocation.parse("example:test")),
                "Scope custom rules by source and machine");
        for (String invalid : List.of("{\"max_recipes\":-1}", "{\"max_operations_per_tick\":0}", "{\"rules\":{\"unknown\":{}}}")) {
            try {
                ProcessingRules.parse(JsonParser.parseString(invalid).getAsJsonObject());
            } catch (RuntimeException expected) {
                continue;
            }
            test.fail("Malformed limits or unknown rule accepted");
        }
        var generated = ProcessingReload.generated();
        test.assertTrue(!generated.isEmpty() && generated.size() == generated.stream().map(recipe -> recipe.getId()).distinct().count(),
                "Unique generated recipe IDs");
        test.succeed();
    }
}
