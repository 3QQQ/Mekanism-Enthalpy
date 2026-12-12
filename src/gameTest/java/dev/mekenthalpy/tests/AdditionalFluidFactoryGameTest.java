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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdditionalFluidFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 175)
    public static void bottlingUsesNativeContainersAndCarriesPaidWorkThroughAllTiers(GameTestHelper test) {
        var fluid = new FluidStack(Fluids.WATER, 1500);
        var bucketPlan = RedstoneFactoryThermal.find(Variant.BASIC_BOTTLING, List.of(new ItemStack(Items.BUCKET)),
                ItemStack.EMPTY, fluid, null);
        test.assertTrue(bucketPlan != null && bucketPlan.requiredFluid().getAmount() == 1000
                && bucketPlan.products().get(0).stack().is(Items.WATER_BUCKET), "Keep Thermal's generated bucket recipe");
        var original = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.BOTTLER);
        original.getTank(0).setFluidStack(fluid);
        original.getSlot(0).setItemStack(new ItemStack(Items.COBBLESTONE));
        original.getSlot(1).setItemStack(new ItemStack(Items.MOSSY_COBBLESTONE, 2));
        original.getEnergyStorage().setEnergyStored(2000);
        speed(original);

        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = original.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= 2000) return;
            converted[0] = true;
            var factory = upgrade(test, Variant.ULTIMATE_BOTTLING);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.assertTrue(restored.paid(0) == 2000 - remaining && restored.energy() == remaining
                            && restored.fluidStorage().contents().get(0).capacity() == 72_000,
                    "Carry the paid item-and-liquid batch and scale the tank by nine");
            assertFluid(test, restored, fluid);
            test.getLevel().setBlockEntity(restored);
            test.succeedWhen(() -> {
                var output = inventory(restored).getStackInSlot(restored.variant().outputStart(0));
                test.assertTrue(output.is(Items.MOSSY_COBBLESTONE) && output.getCount() == 3
                                && inventory(restored).getStackInSlot(0).isEmpty() && restored.energy() == 0,
                        "Complete one native 2000 FE recipe using only the unpaid FE");
                assertFluid(test, restored, new FluidStack(Fluids.WATER, 1000));
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1150)
    public static void crystallizingUsesBothNativeInputSlotsAndReservesWaterForBlockedLane(GameTestHelper test) {
        var variant = Variant.ULTIMATE_CRYSTALLIZING;
        var factory = convert(test, ThermalEndpoints.CRYSTALLIZER, variant);
        var sample = new ItemStack(Items.AMETHYST_SHARD);
        var water = new FluidStack(Fluids.WATER, 2000);
        var plan = RedstoneFactoryThermal.find(variant, List.of(ItemStack.EMPTY, sample), ItemStack.EMPTY, water, null);
        test.assertTrue(plan != null && plan.inputCounts().equals(List.of(0, 1)) && plan.requiredFluid().getAmount() == 2000,
                "Thermal must bind a one-item recipe to either of the two native feed slots");
        var input = factory.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        test.assertTrue(input.fill(new FluidStack(Fluids.WATER, 18_000), FluidAction.EXECUTE) == 18_000
                        && input.drain(2000, FluidAction.SIMULATE).isEmpty()
                        && !factory.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).isPresent(),
                "Inputs may supply the common tank without exposing an outlet");
        var items = inventory(factory);
        for (int lane = 0; lane < variant.lines(); lane++) {
            items.setStackInSlot((lane % 2 == 0 ? variant.lines() : 0) + lane, sample.copy());
        }
        items.setStackInSlot(variant.outputStart(0), new ItemStack(Items.STONE));
        charge(factory, plan.energy() * variant.lines());
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(factory.energy() == plan.energy() && factory.paid(0) == 0,
                        "Only the eight unblocked lanes can spend a budget"))
                .thenExecute(() -> {
                    assertFluid(test, factory, water);
                    for (int lane = 1; lane < variant.lines(); lane++) {
                        test.assertTrue(items.getStackInSlot(variant.outputStart(lane)).is(Items.AMETHYST_CLUSTER),
                                "Finish the native recipe from either item row");
                    }
                    items.setStackInSlot(variant.outputStart(0), ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> test.assertTrue(factory.energy() == 0 && input.getFluidInTank(0).isEmpty()
                                && items.getStackInSlot(variant.outputStart(0)).is(Items.AMETHYST_CLUSTER),
                        "Use the protected final 2000 mB once the item result can fit"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void meltingOwnsAFluidOutletWithoutAnItemOutputAndResumesAfterDraining(GameTestHelper test) {
        var variant = Variant.BASIC_MELTING;
        var factory = convert(test, ThermalEndpoints.CRUCIBLE, variant);
        var outlet = factory.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        test.assertTrue(outlet.getTanks() == 1 && outlet.getTankCapacity(0) == 24_000
                        && outlet.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.SIMULATE) == 0
                        && !factory.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).isPresent(),
                "Expose only the actual fluid output at the configured outlet");
        factory.receiveOriginalFluids(List.of(thermalFluid("ender", 23_900)));
        var items = inventory(factory);
        items.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL));
        charge(factory, 20_000);
        test.runAfterDelay(6, () -> {
            test.assertTrue(factory.paid(0) == 0 && factory.energy() == 20_000,
                    "A nearly full outlet prevents payment for the 250 mB recipe");
            test.assertTrue(outlet.drain(1000, FluidAction.EXECUTE).getAmount() == 1000, "Free fluid space through the real outlet");
            test.succeedWhen(() -> {
                test.assertTrue(factory.energy() == 0 && items.getStackInSlot(0).isEmpty(), "Settle once without an item result");
                assertFluid(test, factory, thermalFluid("ender", 23_150));
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 155)
    public static void centrifugingSettlesSolidOnlyWhileOtherProductsWaitForTheOutlet(GameTestHelper test) {
        var variant = Variant.BASIC_CENTRIFUGING;
        var factory = convert(test, ThermalEndpoints.CENTRIFUGE, variant);
        var honey = new FluidStack(ForgeRegistries.FLUIDS.getValue(new ResourceLocation("cofh_core", "honey")), 12_000);
        factory.receiveOriginalFluids(List.of(honey));
        var items = inventory(factory);
        items.setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE));
        items.setStackInSlot(1, new ItemStack(Items.ALLIUM));
        items.setStackInSlot(2, new ItemStack(Items.HONEYCOMB));
        charge(factory, 6000);
        test.runAfterDelay(55, () -> {
            test.assertTrue(factory.energy() == 4400 && items.getStackInSlot(variant.outputStart(1)).is(Items.MAGENTA_DYE)
                            && items.getStackInSlot(variant.outputStart(1)).getCount() == 3,
                    "A pure item recipe completes independently of the full fluid tank");
            assertFluid(test, factory, honey);
            var outlet = factory.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(IllegalStateException::new);
            test.assertTrue(outlet.drain(350, FluidAction.EXECUTE).getAmount() == 350, "Free precisely 250+100 mB");
            test.succeedWhen(() -> {
                test.assertTrue(factory.energy() == 0 && items.getStackInSlot(variant.outputStart(0)).is(Items.GLASS_BOTTLE)
                                && items.getStackInSlot(variant.outputStart(2)).isEmpty(),
                        "Process the mixed and fluid-only recipes with their native item outputs");
                assertFluid(test, factory, honey);
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void pyrolyzingRestoresItsStockRecipeAndFluidInventoryFromDisk(GameTestHelper test) {
        var variant = Variant.ADVANCED_PYROLYZING;
        var factory = convert(test, ThermalEndpoints.PYROLYZER, variant);
        var logs = new ItemStack(Items.OAK_LOG);
        var plan = RedstoneFactoryThermal.find(variant, logs, ItemStack.EMPTY);
        test.assertTrue(plan != null && plan.fluid().outputs().get(0).getAmount() == 125, "Use the native log recipe");
        factory.receiveOriginalFluids(List.of(thermalFluid("creosote", 1000)));
        inventory(factory).setStackInSlot(0, logs);
        charge(factory, plan.energy());
        test.runAfterDelay(7, () -> {
            int paid = factory.paid(0);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.assertTrue(paid > 0 && restored.paid(0) == paid && restored.energy() == plan.energy() - paid,
                    "Retain the locked solid and liquid result and previously paid FE");
            assertFluid(test, restored, thermalFluid("creosote", 1000));
            test.getLevel().setBlockEntity(restored);
            test.succeedWhen(() -> {
                test.assertTrue(restored.energy() == 0 && inventory(restored).getStackInSlot(variant.outputStart(0)).is(Items.CHARCOAL),
                        "Resume the paid sample of the native pyrolysis recipe");
                assertFluid(test, restored, thermalFluid("creosote", 1125));
            });
        });
    }

    private static RedstoneFactoryTile convert(GameTestHelper test, ResourceLocation source, Variant target) {
        CrossSmelterGameTest.place(test, FACTORY, source);
        var factory = upgrade(test, target);
        speed(factory);
        return factory;
    }

    private static RedstoneFactoryTile upgrade(GameTestHelper test, Variant target) {
        var owner = nearby(test);
        var pos = test.absolutePos(FACTORY);
        var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
        for (int step = 0; step <= target.tier().ordinal(); step++) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, installers.get(step).get().getDefaultInstance());
            test.assertTrue(useInstaller(owner, pos).consumesAction(), "Use the authentic Thermal-to-factory or tier installer");
        }
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        test.assertTrue(factory.variant() == target, "Use the requested factory family and tier");
        return factory;
    }

    private static void speed(net.minecraft.world.level.block.entity.BlockEntity tile) {
        MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
    }

    private static IItemHandlerModifiable inventory(RedstoneFactoryTile factory) {
        return (IItemHandlerModifiable) factory.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
    }

    private static void charge(RedstoneFactoryTile factory, int amount) {
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(amount, false);
    }

    private static FluidStack thermalFluid(String name, int amount) {
        return new FluidStack(ForgeRegistries.FLUIDS.getValue(new ResourceLocation("thermal", name)), amount);
    }

    private static void assertFluid(GameTestHelper test, RedstoneFactoryTile factory, FluidStack expected) {
        var actual = factory.fluidStorage().contents().get(0).fluid();
        test.assertTrue(actual.isFluidEqual(expected) && actual.getAmount() == expected.getAmount(),
                "Expected " + expected.getAmount() + " mB of " + expected.getFluid()
                        + ", recorded " + actual.getAmount() + " mB of " + actual.getFluid());
    }
}

