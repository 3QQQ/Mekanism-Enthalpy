package dev.mekenthalpy.tests;

import cofh.core.common.fluid.PotionFluid;
import cofh.thermal.core.util.managers.machine.InsolatorRecipeManager;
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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.BlockEntity;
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
public final class RemainingFluidFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 155)
    public static void chillingInheritsAReusableCastAndResumesWhenItIsReturned(GameTestHelper test) {
        var water = new FluidStack(Fluids.WATER, 500);
        var mold = thermalItem("chiller_ball_cast");
        var withCast = RedstoneFactoryThermal.find(Variant.BASIC_CHILLING, List.of(), mold, water, null);
        var withoutCast = RedstoneFactoryThermal.find(Variant.BASIC_CHILLING, List.of(), ItemStack.EMPTY, water, null);
        test.assertTrue(withCast != null && withCast.sharedIngredientCount() == 1 && withCast.energy() == 1000
                        && withCast.products().get(0).stack().is(Items.SNOWBALL)
                        && withoutCast != null && withoutCast.requiredFluid().getAmount() == 1000
                        && withoutCast.products().get(0).stack().is(Items.ICE),
                "The native chiller uses the cast for snowballs and water alone for ice");

        var original = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.CHILLER);
        original.getTank(0).setFluidStack(water.copy());
        original.getSlot(0).setItemStack(mold.copy());
        original.getSlot(1).setItemStack(new ItemStack(Items.SNOWBALL, 2));
        original.getEnergyStorage().setEnergyStored(1000);
        speed(original);
        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) return;
            int remaining = original.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= 1000) return;
            converted[0] = true;
            var factory = upgrade(test, Variant.ULTIMATE_CHILLING);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.getLevel().setBlockEntity(restored);
            int paid = 1000 - remaining;
            test.assertTrue(restored.paid(0) == paid && restored.energy() == remaining
                            && restored.fluidStorage().contents().get(0).capacity() == 72_000,
                    "Carry paid chilling and the tank through four tiers and a region read");
            var removed = restored.extractCatalyst(1, false);
            test.assertTrue(ItemStack.matches(removed, mold), "The exact stock cast can be removed");
            test.runAfterDelay(6, () -> {
                test.assertTrue(restored.paid(0) == paid && restored.energy() == remaining,
                        "Await the cast without rerolling or spending more energy");
                test.assertTrue(restored.insertCatalyst(removed, false).isEmpty(), "Return the cast to the shared slot");
                test.succeedWhen(() -> {
                    var output = inventory(restored).getStackInSlot(restored.variant().outputStart(0));
                    test.assertTrue(restored.energy() == 0 && output.is(Items.SNOWBALL) && output.getCount() == 6
                                    && restored.catalystCount() == 1,
                            "Finish once and retain the native reusable cast");
                    test.assertTrue(restored.fluidStorage().contents().get(0).fluid().isEmpty(), "Use 500 mB exactly");
                });
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void chillingReservesTheFullCountOfANativeDatapackIngredient(GameTestHelper test) {
        var variant = Variant.BASIC_CHILLING;
        var factory = convert(test, ThermalEndpoints.CHILLER, variant);
        var water = new FluidStack(Fluids.WATER, 1500);
        factory.receiveOriginalFluids(List.of(water));
        var itemPort = factory.getCapability(ForgeCapabilities.ITEM_HANDLER, factory.facing().getOpposite())
                .orElseThrow(IllegalStateException::new);
        test.assertTrue(itemPort.getSlots() == 1 && itemPort.insertItem(0, new ItemStack(Items.STICK, 5), false).isEmpty(),
                "The stock manager exposes the datapack item in the shared slot through the item inlet");
        charge(factory, 6000);
        test.runAfterDelay(8, () -> {
            test.assertTrue(factory.catalystCount() == 5 && factory.catalystAvailable() == 1,
                    "The first two lanes reserve two items each");
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.assertTrue(restored.catalystAvailable() == 1, "Keep multi-item reservations after disk readback");
            test.getLevel().setBlockEntity(restored);
            test.startSequence()
                    .thenWaitUntil(() -> test.assertTrue(restored.catalystCount() == 1 && restored.energy() == 2000
                                    && countResult(restored, Items.PACKED_ICE) == 2,
                            "Two paid lanes settle four items, and the third waits"))
                    .thenExecute(() -> test.assertTrue(restored.insertCatalyst(new ItemStack(Items.STICK), false).isEmpty(),
                            "Replenish the final difference"))
                    .thenWaitUntil(() -> test.assertTrue(restored.energy() == 0 && restored.catalystCount() == 0
                                    && countResult(restored, Items.PACKED_ICE) == 3,
                            "The last lane consumes exactly its two reserved items"))
                    .thenSucceed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void pressingUsesOneDieAcrossNineLanesAndCollectsNativeLatex(GameTestHelper test) {
        var variant = Variant.ULTIMATE_PRESSING;
        var factory = convert(test, ThermalEndpoints.PRESS, variant);
        var die = thermalItem("press_packing_3x3_die");
        test.assertTrue(factory.insertCatalyst(die.copy(), false).isEmpty(), "Install the native packing die");
        for (int lane = 0; lane < variant.lines(); lane++) {
            inventory(factory).setStackInSlot(lane, new ItemStack(Items.GOLD_INGOT, 9));
        }
        charge(factory, 3600);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(factory.energy() == 0 && countResult(factory, Items.GOLD_BLOCK) == 9,
                        "Nine independent lanes share the single native 3x3 die"))
                .thenExecute(() -> {
                    test.assertTrue(ItemStack.matches(factory.extractCatalyst(1, false), die), "The stock die stays intact");
                    inventory(factory).setStackInSlot(0, new ItemStack(Items.DANDELION));
                    charge(factory, 400);
                })
                .thenWaitUntil(() -> {
                    var tank = factory.fluidStorage().contents().get(0);
                    test.assertTrue(factory.energy() == 0 && inventory(factory).getStackInSlot(0).isEmpty()
                                    && tank.capacity() == 36_000 && tank.fluid().isFluidEqual(thermalFluid("latex", 50))
                                    && tank.fluid().getAmount() == 50,
                            "The native dandelion recipe collects 50 mB latex through the single shared outlet");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 410)
    public static void insolatingLocksWaterFertilizerAndSeedReturnForThePaidBatch(GameTestHelper test) {
        var variant = Variant.BASIC_INSOLATING;
        var seeds = new ItemStack(Items.WHEAT_SEEDS);
        var boneMeal = new ItemStack(Items.BONE_MEAL, 64);
        var water = new FluidStack(Fluids.WATER, 2000);
        var original = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.INSOLATOR);
        original.getSlot(0).setItemStack(seeds.copy());
        original.getTank(0).setFluidStack(water.copy());
        var nativeRecipe = InsolatorRecipeManager.instance().getRecipe(original);
        int ordinaryEnergy = nativeRecipe.getEnergy(original);
        int waterPerBatch = nativeRecipe.getInputFluidCounts(original).get(0);
        original.getSlot(1).setItemStack(boneMeal.copyWithCount(1));
        int fertilizedEnergy = InsolatorRecipeManager.instance().getRecipe(original).getEnergy(original);
        original.getSlot(1).setItemStack(ItemStack.EMPTY);

        var factory = upgrade(test, variant);
        speed(factory);
        var regular = RedstoneFactoryThermal.find(variant, List.of(seeds), ItemStack.EMPTY, water, null);
        var fertilized = RedstoneFactoryThermal.find(variant, List.of(seeds), boneMeal, water, null);
        test.assertTrue(regular != null && fertilized != null
                        && regular.energy() == ordinaryEnergy && fertilized.energy() == fertilizedEnergy
                        && fertilizedEnergy < ordinaryEnergy
                        && regular.requiredFluid().getAmount() == waterPerBatch && fertilized.requiredFluid().getAmount() == waterPerBatch,
                "Match the loaded Thermal original's crop and catalyst rules; base="
                        + describe(regular) + " fertilized=" + describe(fertilized));
        var cycle = thermalItem("machine_cycle_augment");
        test.assertTrue(factory.canModifyAugment(0, cycle), "Accept the original cyclic processing augment");
        factory.loadStockAugments(List.of(cycle));
        test.assertTrue(factory.insertCatalyst(boneMeal.copy(), false).isEmpty()
                        && factory.insertCatalyst(boneMeal.copy(), false).isEmpty() && factory.catalystCount() == 128,
                "The shared nutrient slot retains the three-line stack limit");
        test.assertTrue(factory.fluidStorage().contents().get(0).fluid().getAmount() == water.getAmount()
                        && inventory(factory).getStackInSlot(0).is(Items.WHEAT_SEEDS),
                "Convert the original seed and its full water supply");
        charge(factory, fertilized.energy());
        test.runAfterDelay(7, () -> {
            int paid = factory.paid(0);
            var sample = PulverizingFactoryGameTest.work(factory, 0);
            test.assertTrue(paid > 0 && sample.getBoolean("cycle_input"), "Capture the cyclic seed return when starting a batch");
            int catalystDebit = sample.getBoolean("consume_catalyst") ? 1 : 0;
            factory.stockAugments().setItem(0, ItemStack.EMPTY);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.assertTrue(paid == restored.paid(0) && restored.energy() == fertilized.energy() - paid
                            && sample.equals(PulverizingFactoryGameTest.work(restored, 0)),
                    "Removing the augment and reading the region must preserve the paid crop and fertilizer choice");
            test.getLevel().setBlockEntity(restored);
            test.succeedWhen(() -> {
                test.assertTrue(restored.energy() == 0 && countResult(restored, Items.WHEAT) >= 2
                                && inventory(restored).getStackInSlot(0).is(Items.WHEAT_SEEDS)
                                && restored.catalystCount() == 128 - catalystDebit,
                        "Settle one paid harvest and return one seed using the sampled catalyst debit");
                var tank = restored.fluidStorage().contents().get(0);
                test.assertTrue(tank.capacity() == 12_000 && tank.fluid().getAmount() == water.getAmount() - waterPerBatch,
                        "Pay the same measured water as the original recipe");
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void brewingUsesNativePotionTagsAndBothBottleSlots(GameTestHelper test) {
        var variant = Variant.ELITE_BREWING;
        var factory = convert(test, ThermalEndpoints.BREWER, variant);
        var water = new FluidStack(Fluids.WATER, 1000);
        var reagent = new ItemStack(Items.NETHER_WART);
        var plan = RedstoneFactoryThermal.find(variant, List.of(reagent), ItemStack.EMPTY, water, null);
        test.assertTrue(plan != null && plan.requiredFluid().getAmount() == 1000, "Look up the native awkward potion recipe");
        var inlet = factory.getCapability(ForgeCapabilities.FLUID_HANDLER, factory.facing().getOpposite())
                .orElseThrow(IllegalStateException::new);
        test.assertTrue(inlet.fill(new FluidStack(Fluids.WATER, 750), FluidAction.EXECUTE) == 750, "Supply three quarters of the input");
        var containers = factory.fluidStorage().containers();
        containers.setStackInSlot(0, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER));
        containers.setStackInSlot(1, new ItemStack(Items.GLASS_BOTTLE));
        inventory(factory).setStackInSlot(0, reagent);
        charge(factory, plan.energy());
        test.succeedWhen(() -> {
            var output = factory.fluidStorage().contents().get(1);
            var bottle = containers.getStackInSlot(1);
            test.assertTrue(factory.energy() == 0 && containers.getStackInSlot(0).is(Items.GLASS_BOTTLE)
                            && bottle.is(Items.POTION) && PotionUtils.getPotion(bottle) == Potions.AWKWARD
                            && output.fluid().isFluidEqual(PotionFluid.getPotionAsFluid(750, Potions.AWKWARD))
                            && output.fluid().getAmount() == 750
                            && inlet.getFluidInTank(0).isEmpty() && output.capacity() == 56_000,
                    "One bottle supplies 250 mB and the outgoing bottle takes 250 mB with the stock potion tag");
        });
    }

    private static RedstoneFactoryTile convert(GameTestHelper test, ResourceLocation source, Variant variant) {
        CrossSmelterGameTest.place(test, FACTORY, source);
        var factory = upgrade(test, variant);
        speed(factory);
        return factory;
    }

    private static RedstoneFactoryTile upgrade(GameTestHelper test, Variant variant) {
        var owner = nearby(test);
        var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
        for (int tier = 0; tier <= variant.tier().ordinal(); tier++) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, installers.get(tier).get().getDefaultInstance());
            test.assertTrue(useInstaller(owner, test.absolutePos(FACTORY)).consumesAction(), "Use the stock installer");
        }
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        test.assertTrue(factory.variant() == variant, "Upgrade the exact stock machine and tier");
        return factory;
    }

    private static String describe(dev.mekenthalpy.factory.ThermalFactoryPlan plan) {
        return plan == null ? "no recipe" : plan.energy() + " FE / " + plan.requiredFluid().getAmount() + " mB";
    }

    private static int countResult(RedstoneFactoryTile factory, net.minecraft.world.item.Item result) {
        var items = inventory(factory);
        var variant = factory.variant();
        int count = 0;
        for (int lane = 0; lane < variant.lines(); lane++) {
            for (int index = 0; index < variant.outputsPerLine(); index++) {
                var stack = items.getStackInSlot(variant.outputStart(lane) + index);
                if (stack.is(result)) {
                    count += stack.getCount();
                }
            }
        }
        return count;
    }

    private static void speed(BlockEntity tile) {
        MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
    }

    private static IItemHandlerModifiable inventory(RedstoneFactoryTile factory) {
        return (IItemHandlerModifiable) factory.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
    }

    private static void charge(RedstoneFactoryTile factory, int amount) {
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(amount, false);
    }

    private static ItemStack thermalItem(String id) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("thermal", id)));
    }

    private static FluidStack thermalFluid(String name, int amount) {
        return new FluidStack(ForgeRegistries.FLUIDS.getValue(new ResourceLocation("thermal", name)), amount);
    }
}

