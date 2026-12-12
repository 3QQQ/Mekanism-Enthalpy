package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.HashMap;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.registries.MekanismInfuseTypes;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekAddonBufferGameTest {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void evolvedAlloyerProcessesWithExpandedNativeTanks(GameTestHelper test) {
        String mod = "evolvedmekanism";
        if (!ModList.get().isLoaded(mod)) {
            test.succeed();
            return;
        }
        var tile = place(test, mod, "fluid_alloyer");
        var tanks = tile.getFluidTanks(null);
        test.assertTrue(tanks.size() == 4, "The Forge alloyer has three fluid inputs and one output");
        var base = tanks.stream().map(IExtendedFluidTank::getCapacity).toList();
        installParts(test, tile);
        test.assertTrue(tanks.stream().map(IExtendedFluidTank::getCapacity).toList().equals(base.stream().map(size -> size * 2).toList()),
                "The component expands all four native tanks and the coil leaves that capacity intact");

        int copper = base.get(0) + 1;
        int silver = base.get(1) + 1;
        int signalum = base.get(3) + 1;
        var source = test.getLevel().getRecipeManager().byKey(id(mod, "fluid_alloying/signalum")).orElseThrow();
        net.minecraft.world.level.material.Fluid metal;
        try {
            // Evolved selects the resulting fluid from forge:molten_signalum. Tinkers can supply that tag too.
            var products = (List<?>) source.getClass().getMethod("getOutputDefinition").invoke(source);
            var actual = (FluidStack) products.get(0);
            test.assertTrue(actual.getAmount() == 360 && actual.getFluid().is(net.minecraft.tags.TagKey.create(
                    net.minecraft.core.registries.Registries.FLUID, id("forge", "molten_signalum"))), "Validate the selected signalum fluid and amount");
            metal = actual.getFluid();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Evolved alloyer output is unavailable", failure);
        }
        fill(test, tanks.get(0), ForgeRegistries.FLUIDS.getValue(id(mod, "molten_copper")), copper);
        fill(test, tanks.get(1), ForgeRegistries.FLUIDS.getValue(id(mod, "molten_silver")), silver);
        fill(test, tanks.get(2), ForgeRegistries.FLUIDS.getValue(id(mod, "molten_redstone")), 360);
        fill(test, tanks.get(3), metal, signalum);
        var energy = tile.getEnergyContainers(null).get(0);
        energy.setEnergy(energy.getMaxEnergy());
        test.startSequence().thenWaitUntil(() -> test.assertTrue(tanks.get(3).getFluidAmount() == signalum + 360,
                "The original signalum recipe must complete above the original output capacity"))
                .thenExecute(() -> {
                    test.assertTrue(tanks.get(0).getFluidAmount() == copper - 270 && tanks.get(1).getFluidAmount() == silver - 90
                                    && tanks.get(2).isEmpty() && tanks.get(3).getFluid().getFluid() == metal,
                            "Run the original three-fluid recipe with its original ingredients and quantities");
                    var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
                    var output = restored.getFluidTanks(null).get(3);
                    test.assertTrue(output.getFluid().getFluid() == metal && output.getFluidAmount() == signalum + 360
                                    && output.getCapacity() == base.get(3) * 2,
                            "Read the enlarged original output tank from the region");
                    System.out.println("MKE_FORGE_ALLOYER_BUFFER_OK all four tanks and native signalum recipe");
                }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void moreMachineReplicatorsAndHeatGeneratorKeepExpandedStock(GameTestHelper test) throws ReflectiveOperationException {
        String mod = "mekmm";
        if (ModList.get().isLoaded(mod)) {
            var matter = MekanismAPI.gasRegistry().getValue(id(mod, "uu_matter"));
            test.assertTrue(matter != null && !matter.isEmptyType(), "Use the registered UU matter gas");
            verifyReplicator(test, place(test, mod, "replicator"), matter);
            var fluidReplicator = place(test, mod, "fluid_replicator");
            // The optional add-on's Forge defaults leave the native fluid recipe list empty.
            var recipes = fluidReplicator.getClass().getField("customRecipeMap");
            var originalRecipes = recipes.get(null);
            try {
                var waterRecipe = new HashMap<String, Integer>();
                waterRecipe.put("minecraft:water", 10);
                recipes.set(null, waterRecipe);
                verifyReplicator(test, fluidReplicator, matter);
            } finally {
                recipes.set(null, originalRecipes);
            }

            var generator = place(test, mod, "large_heat_generator");
            var lava = generator.getFluidTanks(null).get(0);
            int base = lava.getCapacity();
            var parts = installParts(test, generator);
            test.assertTrue(lava.getCapacity() == Math.min(Integer.MAX_VALUE, base * 2L)
                            && lava.insert(new FluidStack(Fluids.WATER, 1), Action.EXECUTE, AutomationType.INTERNAL).getAmount() == 1,
                    "Expand the original lava tank and retain its fluid validation");
            int aboveOriginal = base < lava.getCapacity() ? base + 1 : base;
            fill(test, lava, Fluids.LAVA, aboveOriginal);
            if (aboveOriginal > base) {
                test.assertTrue(!parts.remove(1).isEmpty() && parts.remove(0).isEmpty(), "Protect lava over the original fuel capacity");
                lava.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
                test.assertTrue(!parts.remove(0).isEmpty() && lava.getFluidAmount() == base, "Remove the component without losing fuel");
            }
            System.out.println("MKE_FORGE_MORE_MACHINE_BUFFERS_OK both replicators and large heat generator");
        }
        test.succeed();
    }

    private static void verifyReplicator(GameTestHelper test, TileEntityMekanism tile, Gas matter) {
        var gas = tile.getGasTanks(null).get(0);
        long gasBase = gas.getCapacity();
        var tanks = tile.getFluidTanks(null);
        var fluidBase = tanks.stream().map(IExtendedFluidTank::getCapacity).toList();
        installParts(test, tile);
        test.assertTrue(gas.getCapacity() == gasBase * 2 && tanks.stream().map(IExtendedFluidTank::getCapacity).toList()
                .equals(fluidBase.stream().map(size -> size * 2).toList()), "Expand the actual replicator's original buffers");
        test.assertTrue(gas.insert(new GasStack(matter, gasBase + 1), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                "Insert UU matter above the original capacity");
        for (int index = 0; index < tanks.size(); index++) {
            fill(test, tanks.get(index), Fluids.WATER, fluidBase.get(index) + 1);
        }
        var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
        var restoredGas = restored.getGasTanks(null).get(0);
        var parts = MachineParts.get(restored);
        test.assertTrue(restoredGas.getType() == matter && restoredGas.getStored() == gasBase + 1
                        && restoredGas.getCapacity() == gasBase * 2, "Read the original gas type and stock");
        test.assertTrue(!parts.remove(1).isEmpty() && parts.remove(0).isEmpty(), "Only removing the component requires drain");
        restoredGas.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
        var restoredTanks = restored.getFluidTanks(null);
        for (int index = 0; index < restoredTanks.size(); index++) {
            var tank = restoredTanks.get(index);
            test.assertTrue(tank.getFluid().getFluid() == Fluids.WATER && tank.getFluidAmount() == fluidBase.get(index) + 1
                            && parts.remove(0).isEmpty(), "Read the stored water and protect that tank on removal");
            tank.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
        }
        test.assertTrue(!parts.remove(0).isEmpty() && restoredGas.getStored() == gasBase, "Allow removal with the remaining stock intact");
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void extrasChemicalFactoriesExpandAndKeepSharedStockOnUpgrade(GameTestHelper test) {
        String mod = "mekanism_extras";
        if (ModList.get().isLoaded(mod)) {
            for (String tier : List.of("absolute", "supreme", "cosmic", "infinite")) {
                for (String process : List.of("compressing", "infusing", "injecting", "purifying")) {
                    String name = tier + "_" + process + "_factory";
                    var tile = place(test, mod, name);
                    var tanks = process.equals("infusing") ? tile.getInfusionTanks(null) : tile.getGasTanks(null);
                    test.assertTrue(tanks.size() == 1, "The original factory uses one shared chemical tank: " + name);
                    long base = tanks.get(0).getCapacity();
                    installParts(test, tile);
                    test.assertTrue(tanks.get(0).getCapacity() == base * 2, "Expand the shared chemical buffer on " + name);
                }
            }
            var tile = place(test, mod, "absolute_infusing_factory");
            var infusion = tile.getInfusionTanks(null).get(0);
            long stock = infusion.getCapacity() * 2 - 1;
            var saved = installParts(test, tile).serializeNBT();
            test.assertTrue(infusion.insert(MekanismInfuseTypes.CARBON.getStack(stock), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                    "Seed carbon into the expanded shared infusion buffer");
            var upgraded = MekAddonComponentHostGameTest.upgrade(test, tile, mod, "supreme_tier_installer", "supreme_infusing_factory");
            var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, upgraded);
            var shared = restored.getInfusionTanks(null).get(0);
            test.assertTrue(shared.getType() == MekanismInfuseTypes.CARBON.getChemical() && shared.getStored() == stock
                            && MachineParts.get(restored).serializeNBT().equals(saved),
                    "Keep the actual upgraded factory's parts and exact entire chemical stock on disk");
            System.out.println("MKE_FORGE_EXTRAS_CHEMICAL_BUFFERS_OK sixteen factories and native tier transfer");
        }
        test.succeed();
    }

    private static MachineParts installParts(GameTestHelper test, TileEntityMekanism tile) {
        var energy = tile.getEnergyContainers(null).get(0);
        var base = energy.getMaxEnergy().copy();
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                        && parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL))
                        && energy.getMaxEnergy().equals(base.multiply(12)),
                "Install the original Thermal parts and expand energy on " + tile.getBlockState());
        return parts;
    }

    private static void fill(GameTestHelper test, IExtendedFluidTank tank, Fluid fluid, int amount) {
        test.assertTrue(fluid != null && tank.insert(new FluidStack(fluid, amount), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                "Insert " + amount + " mB through the original tank");
    }

    private static TileEntityMekanism place(GameTestHelper test, String mod, String name) {
        return (TileEntityMekanism) CrossSmelterGameTest.place(test, new BlockPos(0, 1, 0), id(mod, name));
    }

    private static ResourceLocation id(String mod, String name) {
        return ResourceLocation.fromNamespaceAndPath(mod, name);
    }
}
