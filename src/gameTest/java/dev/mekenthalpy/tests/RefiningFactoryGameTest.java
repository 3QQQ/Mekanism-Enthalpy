package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RefiningFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 190)
    public static void refiningFactoryCarriesNativeFluidAndPaidWorkThroughEveryTier(GameTestHelper test) {
        var original = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.REFINERY);
        var feed = fluid("crude_oil", 100);
        var recipe = RedstoneFactoryThermal.find(Variant.BASIC_REFINING, List.of(), ItemStack.EMPTY, feed, null);
        test.assertTrue(recipe != null && recipe.energy() == 6000 && recipe.fluid().input().getAmount() == 100,
                "Use the fixed Thermal refinery recipe and its measured fluid counts");
        assertFluid(test, recipe.fluid().outputs().get(0), "heavy_oil", 40);
        assertFluid(test, recipe.fluid().outputs().get(1), "light_oil", 60);
        original.getTank(0).setFluidStack(feed.copy());
        original.getTank(1).setFluidStack(fluid("heavy_oil", 20));
        original.getTank(2).setFluidStack(fluid("light_oil", 30));
        original.getEnergyStorage().setEnergyStored(recipe.energy());
        MachineParts.get(original).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var owner = nearby(test);
        var level = test.getLevel();
        var pos = original.getBlockPos();
        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = original.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= recipe.energy()) return;
            converted[0] = true;
            int paid = recipe.energy() - remaining;
            var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                    MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
            var tier = Variant.BASIC_REFINING;
            CompoundTag sample = null;
            for (var installer : installers) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
                test.assertTrue(useInstaller(owner, pos).consumesAction(), "Use an actual installer");
                var factory = (RedstoneFactoryTile) level.getBlockEntity(pos);
                test.assertTrue(factory.variant() == tier && factory.paid(0) == paid && factory.energy() == remaining,
                        "The exact previously paid energy follows the first line");
                var contents = factory.fluidStorage().contents();
                test.assertTrue(contents.get(0).capacity() == 4000 * tier.lines()
                                && contents.get(1).capacity() == 8000 * tier.lines(), "Use the actual tier for each shared capacity");
                assertFluid(test, contents.get(0).fluid(), "crude_oil", 100);
                assertFluid(test, contents.get(1).fluid(), "heavy_oil", 20);
                assertFluid(test, contents.get(2).fluid(), "light_oil", 30);
                if (sample == null) sample = PulverizingFactoryGameTest.work(factory, 0);
                test.assertTrue(sample.equals(PulverizingFactoryGameTest.work(factory, 0)), "Carry the paid fluid and item sample exactly");
                tier = tier.next();
            }
            var factory = (RedstoneFactoryTile) level.getBlockEntity(pos);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.assertTrue(PulverizingFactoryGameTest.work(restored, 0).equals(sample), "Restore the saved fluid and item sample");
            level.setBlockEntity(restored);
            var sampled = sample;
            test.runAfterDelay(90, () -> {
                test.assertTrue(restored.paid(0) == 0 && restored.energy() == 0, "Use only the remaining batch debit");
                test.assertTrue(restored.fluidStorage().contents().get(0).fluid().isEmpty(), "Consume the original 100 mB once");
                assertFluid(test, restored.fluidStorage().contents().get(1).fluid(), "heavy_oil", 60);
                assertFluid(test, restored.fluidStorage().contents().get(2).fluid(), "light_oil", 90);
                PulverizingFactoryGameTest.assertProducts(test, restored, 0, List.of(), sampled);
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void refiningWaitsForBothOutputsAndSettlesNineReservedBatches(GameTestHelper test) {
        var variant = Variant.ULTIMATE_REFINING;
        test.setBlock(FACTORY, variant.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        MachineParts.get(factory).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        var inlet = factory.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var outlet = factory.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        test.assertTrue(inlet.getTanks() == 1 && outlet.getTanks() == 2 && inlet.fill(fluid("crude_oil", 900), FluidAction.EXECUTE) == 900,
                "Separate one intake from two outflow tanks on the existing Thermal sides");
        test.assertTrue(inlet.drain(100, FluidAction.SIMULATE).isEmpty() && outlet.fill(fluid("crude_oil", 100), FluidAction.SIMULATE) == 0,
                "An output-only pipe cannot bypass the reserved input");
        int capacity = 8000 * variant.lines();
        factory.receiveOriginalFluids(List.of(fluid("crude_oil", 900), fluid("heavy_oil", capacity), fluid("light_oil", capacity)));
        int budget = variant.lines() * 6000;
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(budget, false);
        test.runAfterDelay(5, () -> {
            test.assertTrue(factory.energy() == budget, "Do not debit into blocked fluid tanks");
            for (int lane = 0; lane < variant.lines(); lane++) {
                test.assertTrue(!PulverizingFactoryGameTest.work(factory, lane).isEmpty(), "Each competing lane stores its own reservation");
            }
            test.assertTrue(outlet.drain(fluid("heavy_oil", 360), FluidAction.EXECUTE).getAmount() == 360, "Free only heavy oil space");
            test.runAfterDelay(5, () -> {
                test.assertTrue(factory.energy() == budget, "The second output still blocks every completion");
                test.assertTrue(outlet.drain(fluid("light_oil", 540), FluidAction.EXECUTE).getAmount() == 540, "Free enough of both products");
                test.runAfterDelay(85, () -> {
                    test.assertTrue(factory.energy() == 0 && inlet.getFluidInTank(0).isEmpty(), "Spend nine budgets and consume nine reserved inputs");
                    assertFluid(test, outlet.getFluidInTank(0), "heavy_oil", capacity);
                    assertFluid(test, outlet.getFluidInTank(1), "light_oil", capacity);
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty")
    public static void refiningContainerSlotsExchangeOnlyTheirOwnTank(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC_REFINING.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        factory.receiveOriginalFluids(List.of(FluidStack.EMPTY, fluid("heavy_oil", 1200), fluid("light_oil", 500)));
        var slots = factory.fluidStorage().containers();
        slots.setStackInSlot(0, CrossSmelterGameTest.part(new ResourceLocation("thermal", "crude_oil_bucket")));
        slots.setStackInSlot(1, new ItemStack(Items.BUCKET));
        slots.setStackInSlot(2, new ItemStack(Items.BUCKET));
        RedstoneFactoryTile.tick(test.getLevel(), factory.getBlockPos(), factory.getBlockState(), factory);
        test.assertTrue(slots.getStackInSlot(0).is(Items.BUCKET), "A filled bucket leaves an empty container at the inlet");
        assertFluid(test, FluidUtil.getFluidContained(slots.getStackInSlot(1)).orElseThrow(), "heavy_oil", 1000);
        test.assertTrue(slots.getStackInSlot(2).is(Items.BUCKET), "An underfilled second tank does not give a partial vanilla bucket");
        var contents = factory.fluidStorage().contents();
        assertFluid(test, contents.get(0).fluid(), "crude_oil", 1000);
        assertFluid(test, contents.get(1).fluid(), "heavy_oil", 200);
        assertFluid(test, contents.get(2).fluid(), "light_oil", 500);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        assertFluid(test, FluidUtil.getFluidContained(restored.fluidStorage().containers().getStackInSlot(1)).orElseThrow(),
                "heavy_oil", 1000);
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 145)
    public static void refiningKeepsMatchingOutputAndPushesPastARejectedProduct(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC_REFINING.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        MachineParts.get(factory).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        factory.receiveOriginalFluids(List.of(fluid("crude_oil", 100), FluidStack.EMPTY, fluid("heavy_oil", 1200)));
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(6000, false);
        test.runAfterDelay(85, () -> {
            var contents = factory.fluidStorage().contents();
            test.assertTrue(factory.energy() == 0, "Use one complete budget");
            assertFluid(test, contents.get(1).fluid(), "light_oil", 60);
            assertFluid(test, contents.get(2).fluid(), "heavy_oil", 1240);

            var facing = factory.facing();
            var neighbor = CrossSmelterGameTest.place(test, FACTORY.relative(facing), new ResourceLocation("mekanism", "basic_fluid_tank"));
            var receiver = neighbor.getCapability(ForgeCapabilities.FLUID_HANDLER, facing.getOpposite())
                    .orElseThrow(IllegalStateException::new);
            test.assertTrue(receiver.fill(fluid("heavy_oil", 1000), FluidAction.EXECUTE) == 1000, "Prime the actual Mekanism tank");
            factory.controls().setTransfer(2);
            test.runAfterDelay(45, () -> {
                var remaining = factory.fluidStorage().contents();
                assertFluid(test, remaining.get(1).fluid(), "light_oil", 60);
                test.assertTrue(remaining.get(2).fluid().isEmpty(), "Push the compatible second product");
                assertFluid(test, receiver.getFluidInTank(0), "heavy_oil", 2240);
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty")
    public static void stockRefiningRecipesIncludeFluidOnlyOutput(GameTestHelper test) {
        for (String name : List.of("crude_oil", "heavy_oil", "light_oil", "resin", "sap")) {
            int amount = name.equals("sap") ? 1000 : name.equals("resin") ? 200 : 100;
            var plan = RedstoneFactoryThermal.find(Variant.BASIC_REFINING, List.of(), ItemStack.EMPTY, fluid(name, amount), null);
            test.assertTrue(plan != null && plan.fluid().input().getAmount() == amount, "Use the native " + name + " recipe");
            if (name.equals("sap")) {
                test.assertTrue(plan.products().isEmpty() && plan.fluid().outputs().size() == 2,
                        "A fluid-only recipe must be accepted with both products");
                assertFluid(test, plan.fluid().outputs().get(0), "syrup", 250);
                test.assertTrue(plan.fluid().outputs().get(1).getAmount() == 750
                        && plan.fluid().outputs().get(1).getFluid() == net.minecraft.world.level.material.Fluids.WATER,
                        "Keep native water as the second output");
            }
        }
        test.succeed();
    }

    private static FluidStack fluid(String name, int amount) {
        return new FluidStack(ForgeRegistries.FLUIDS.getValue(new ResourceLocation("thermal", name)), amount);
    }

    private static void assertFluid(GameTestHelper test, FluidStack actual, String name, int amount) {
        test.assertTrue(actual.isFluidEqual(fluid(name, amount)) && actual.getAmount() == amount,
                "Expected " + amount + " mB of " + name + ", got " + actual);
    }
}
