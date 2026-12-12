package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import java.util.List;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.math.FloatingLong;
import mekanism.common.registries.MekanismGases;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekGenerationGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty")
    public static void lateGeneratorAugmentsHaveUsableRecipesAndOnlyInstallOnTheRightMachines(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        for (String name : List.of("bulk_ejection", "generator_efficiency", "gas_burn_rate", "renewable_generation", "moonlight_generation")) {
            var id = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, name + "_augment");
            var recipe = test.getLevel().getRecipeManager().byKey(id).orElseThrow();
            test.assertTrue(recipe.getIngredients().stream().filter(ingredient -> !ingredient.isEmpty()).allMatch(ingredient -> ingredient.getItems().length > 0),
                    "Resolvable ingredient tags for " + id);
        }
        for (String name : List.of("bio_generator", "heat_generator", "gas_burning_generator", "solar_generator", "advanced_solar_generator", "wind_generator")) {
            var generator = place(test, POS, name);
            var parts = MachineParts.get(generator);
            boolean solar = name.contains("solar");
            boolean renewable = solar || name.startsWith("wind");
            test.assertTrue(parts.install(0, MekThermalPart.ANTIMATTER.stack()) && parts.install(1, MekThermalPart.EXPORT.stack())
                            && parts.generation().output() && !parts.install(2, MekThermalPart.EXPORT.stack())
                            && parts.supports(MekThermalPart.GAS_BURN) == name.startsWith("gas")
                            && parts.supports(MekThermalPart.FUEL_RECOVERY) == name.startsWith("bio")
                            && parts.supports(MekThermalPart.MOONLIGHT) == solar
                            && parts.supports(MekThermalPart.THROTTLE) == renewable
                            && parts.supports(MekThermalPart.RENEWABLE) == renewable
                            && parts.supports(MekThermalPart.GENERATION_EFFICIENCY) == (name.startsWith("gas") || name.startsWith("heat")),
                    "Show only implemented effects on " + name);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void etheneReceivesItsYieldBonusWhileHydrogenOnlyBurnsFaster(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var plain = place(test, POS, "gas_burning_generator");
        var boosted = place(test, POS.east(2), "gas_burning_generator");
        var parts = MachineParts.get(boosted);
        test.assertTrue(parts.install(0, MekThermalPart.REINFORCED.stack()) && parts.install(1, MekThermalPart.GENERATION_EFFICIENCY.stack()),
                "Install gas efficiency");
        var tank = plain.getGasTanks(null).get(0);
        var enhancedTank = boosted.getGasTanks(null).get(0);
        long fill = Math.max(2, tank.getCapacity() / 32);
        for (var gas : List.of(MekanismGases.HYDROGEN.get(), MekanismGases.ETHENE.get())) {
            for (var tile : List.of(plain, boosted)) {
                tile.getEnergyContainers(null).get(0).setEnergy(FloatingLong.ZERO);
                tile.getGasTanks(null).get(0).setStack(new GasStack(gas, fill));
                tick(tile);
            }
            var base = energy(plain);
            var observed = energy(boosted);
            var expected = gas == MekanismGases.ETHENE.get() ? base.multiply(1.25) : base;
            test.assertTrue(!base.isZero() && observed.equals(expected) && tank.getStored() == enhancedTank.getStored(),
                    "Fuel-specific yield " + gas + " base " + base + " expected " + expected + " got " + observed);
            System.out.println("MKE_GENERATOR_GAS gas=" + gas + " native_j=" + base + " actual_j=" + observed);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void hydrogenRateNeverIncreasesFuelValueAndPausesWhenFull(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var plain = place(test, POS, "gas_burning_generator");
        var boosted = place(test, POS.east(2), "gas_burning_generator");
        var parts = MachineParts.get(boosted);
        test.assertTrue(parts.install(0, MekThermalPart.REINFORCED.stack()) && parts.install(1, MekThermalPart.GENERATION_EFFICIENCY.stack())
                        && parts.install(2, MekThermalPart.GAS_BURN.stack()), "Install faster burn");
        var tank = plain.getGasTanks(null).get(0);
        var enhancedTank = boosted.getGasTanks(null).get(0);
        long fill = Math.max(2, tank.getCapacity() / 32);
        for (var tile : List.of(plain, boosted)) {
            tile.getEnergyContainers(null).get(0).setEnergy(FloatingLong.ZERO);
            tile.getGasTanks(null).get(0).setStack(new GasStack(MekanismGases.HYDROGEN.get(), fill));
            tick(tile);
        }
        test.assertTrue(energy(boosted).equals(energy(plain).multiply(2)) && fill - enhancedTank.getStored() == 2 * (fill - tank.getStored()),
                "Faster hydrogen burn uses exactly twice the gas and produces exactly twice the energy. Gas " + (fill - tank.getStored())
                        + " / " + (fill - enhancedTank.getStored()) + ", energy " + energy(plain) + " / " + energy(boosted));
        var buffer = boosted.getEnergyContainers(null).get(0);
        buffer.setEnergy(buffer.getMaxEnergy());
        long remaining = enhancedTank.getStored();
        tick(boosted);
        test.assertTrue(remaining == enhancedTank.getStored(), "Do not burn gas against a full buffer");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void biofuelNeedsRoomForTheWholeBoostedPayment(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var base = place(test, POS, "bio_generator");
        var tile = place(test, POS.east(2), "bio_generator");
        var parts = MachineParts.get(tile);
        test.assertTrue(parts.install(0, MekThermalPart.ANTIMATTER.stack()), "Install fifth tier");
        for (int slot = 1; slot <= 4; slot++) {
            test.assertTrue(parts.install(slot, MekThermalPart.FUEL_RECOVERY.stack()), "Four native fuel augments");
        }
        test.assertTrue(!parts.install(5, MekThermalPart.FUEL_RECOVERY.stack()), "Limit fuel recovery to four");
        var fuel = ForgeRegistries.FLUIDS.getValue(ResourceLocation.parse("mekanismgenerators:bioethanol"));
        for (var generator : List.of(base, tile)) {
            generator.getFluidTanks(null).get(0).setStack(new FluidStack(fuel, 20));
            tick(generator);
        }
        var tank = tile.getFluidTanks(null).get(0);
        test.assertTrue(!energy(base).isZero() && energy(tile).equals(energy(base).multiply(Math.pow(1.1, 4))) && tank.getFluidAmount() == 19,
                "One mB gives the compounded Thermal yield, native " + energy(base) + " got " + energy(tile));
        var buffer = tile.getEnergyContainers(null).get(0);
        buffer.setEnergy(buffer.getMaxEnergy().subtract(energy(base)));
        tick(tile);
        test.assertTrue(tank.getFluidAmount() == 19 && buffer.getNeeded().equals(energy(base)), "Insufficient space must not debit fuel");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void solarYieldThrottlingMoonlightAndSkyObstructionAreMeasured(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var testSky = POS.above(test.getLevel().getMaxBuildHeight() - test.absolutePos(POS).getY() - 10);
        test.assertTrue(test.getLevel().isEmptyBlock(test.absolutePos(testSky))
                        && test.getLevel().isEmptyBlock(test.absolutePos(testSky.east(2)))
                        && test.getLevel().isEmptyBlock(test.absolutePos(testSky.east(2).above())), "Use an empty sky fixture");
        var base = place(test, testSky, "solar_generator");
        var tile = place(test, testSky.east(2), "solar_generator");
        var parts = MachineParts.get(tile);
        test.assertTrue(parts.install(0, MekThermalPart.RESONANT.stack()) && parts.install(1, MekThermalPart.RENEWABLE.stack()), "Renewable boost");
        test.runAfterDelay(24, () -> checkSun(test, base, tile, parts));
    }

    private static void checkSun(GameTestHelper test, TileEntityMekanism base, TileEntityMekanism tile, MachineParts parts) {
        var level = test.getLevel();
        long oldTime = level.getDayTime();
        var buffer = tile.getEnergyContainers(null).get(0);
        try {
            level.setDayTime(6000);
            level.updateSkyBrightness();
            base.getEnergyContainers(null).get(0).setEnergy(FloatingLong.ZERO);
            buffer.setEnergy(FloatingLong.ZERO);
            test.assertTrue(!parts.remove(1).isEmpty(), "Measure this panel in the same biome and light");
            tick(tile);
            var normal = energy(tile).copy();
            buffer.setEnergy(FloatingLong.ZERO);
            test.assertTrue(parts.install(1, MekThermalPart.RENEWABLE.stack()), "Restore renewable boost");
            tick(tile);
            var daytime = energy(tile).copy();
            test.assertTrue(!normal.isZero() && daytime.equals(normal.multiply(1.25)),
                    "Daytime must follow native exposure, native " + normal + " upgraded " + daytime + " sky "
                            + level.canSeeSky(tile.getBlockPos()) + " shade " + level.getSkyDarken()
                            + " pos " + tile.getBlockPos() + " above " + level.canSeeSky(tile.getBlockPos().above())
                            + " light " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, tile.getBlockPos())
                            + " surface " + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                            tile.getBlockPos().getX(), tile.getBlockPos().getZ()));
            test.assertTrue(parts.install(2, MekThermalPart.THROTTLE.stack()), "Enable throttle");
            var middle = buffer.getMaxEnergy().divide(2);
            buffer.setEnergy(middle.copy());
            tick(tile);
            var throttled = energy(tile).subtract(middle);
            test.assertTrue(!throttled.isZero() && throttled.smallerThan(daytime), "Reduce actual production as the capacitor fills");
            test.assertTrue(!parts.remove(2).isEmpty() && parts.install(2, MekThermalPart.MOONLIGHT.stack()), "Switch to moonlight");
            level.setDayTime(18_000);
            level.updateSkyBrightness();
            buffer.setEnergy(FloatingLong.ZERO);
            tick(tile);
            var moon = energy(tile).copy();
            test.assertTrue(!moon.isZero() && moon.smallerThan(daytime), "Generate limited moonlight under the open night sky");
            level.setBlockAndUpdate(tile.getBlockPos().above(), Blocks.STONE.defaultBlockState());
            tick(tile);
            test.assertTrue(energy(tile).equals(moon), "An opaque cover must stop moonlight generation");
            System.out.println("MKE_GENERATOR_SOLAR day_j=" + daytime + " half_j=" + throttled + " moon_j=" + moon);
        } finally {
            level.setDayTime(oldTime);
            level.updateSkyBrightness();
            if (level.getBlockState(tile.getBlockPos().above()).is(Blocks.STONE)) {
                level.removeBlock(tile.getBlockPos().above(), false);
            }
            level.removeBlock(base.getBlockPos(), false);
            level.removeBlock(tile.getBlockPos(), false);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void heatConversionUsesOnlyReleasedHeatAndExportIsMeasuredByReceiver(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var generator = place(test, new BlockPos(1, 1, 1), "heat_generator");
        var parts = MachineParts.get(generator);
        test.assertTrue(parts.install(0, MekThermalPart.REINFORCED.stack()), "Heat generator component");
        var heater = generator.getHeatCapacitors(null).get(0);
        var store = generator.getEnergyContainers(null).get(0);
        double start = generator.getAmbientTemperature(net.minecraft.core.Direction.UP) + 300;
        heater.setHeat(heater.getHeatCapacity() * start);
        tick(generator);
        var normal = energy(generator).copy();
        test.assertTrue(parts.install(1, MekThermalPart.GENERATION_EFFICIENCY.stack()), "Install heat conversion");
        store.setEnergy(FloatingLong.ZERO);
        heater.setHeat(heater.getHeatCapacity() * start);
        tick(generator);
        var boosted = energy(generator).copy();
        test.assertTrue(!normal.isZero() && boosted.greaterThan(normal) && boosted.smallerOrEqual(FloatingLong.create(150)),
                "The boosted energy never exceeds the 150 J of heat released, " + normal + " -> " + boosted);
        var sink = (TileEntityMekanism) CrossSmelterGameTest.place(test, new BlockPos(1, 1, 1).relative(generator.getDirection()),
                ResourceLocation.fromNamespaceAndPath("mekanism", "ultimate_energy_cube"));
        store.setEnergy(store.getMaxEnergy());
        tick(generator);
        var nativeExport = energy(sink).copy();
        test.assertTrue(parts.install(2, MekThermalPart.EXPORT.stack()), "Install output");
        tick(generator);
        var enhancedExport = energy(sink).subtract(nativeExport);
        test.assertTrue(!nativeExport.isZero() && enhancedExport.equals(nativeExport.multiply(2)),
                "Real adjacent energy cube receives twice the native export. " + nativeExport + " / " + enhancedExport);
        System.out.println("MKE_GENERATOR_HEAT native_j=" + normal + " efficient_j=" + boosted + " export=" + enhancedExport);
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void windEnhancementMultipliesNativeGenerationAtTheSameHeight(GameTestHelper test) {
        if (!available(test)) {
            return;
        }
        var pos = POS.above(test.getLevel().getMaxBuildHeight() - test.absolutePos(POS).getY() - 20);
        var level = test.getLevel();
        test.assertTrue(level.isEmptyBlock(test.absolutePos(pos)), "Reserve an empty sky position");
        var tile = place(test, pos, "wind_generator");
        try {
            var buffer = tile.getEnergyContainers(null).get(0);
            for (int tick = 0; tick < 22; tick++) {
                tick(tile);
            }
            buffer.setEnergy(FloatingLong.ZERO);
            tick(tile);
            var nativeOutput = energy(tile).copy();
            var parts = MachineParts.get(tile);
            test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && parts.install(1, MekThermalPart.RENEWABLE.stack()),
                    "Install renewable wind generation");
            buffer.setEnergy(FloatingLong.ZERO);
            tick(tile);
            test.assertTrue(!nativeOutput.isZero() && energy(tile).equals(nativeOutput.multiply(1.25)),
                    "The enhancement acts after the stock wind checks. " + nativeOutput + " / " + energy(tile));
            System.out.println("MKE_GENERATOR_WIND native_j=" + nativeOutput + " boosted_j=" + energy(tile));
        } finally {
            level.removeBlock(tile.getBlockPos(), false);
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void forgeSolarPanelFamilyUsesRegisteredBlocksAndMeasuredPower(GameTestHelper test) {
        if (!ModList.get().isLoaded("solarpanels")) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        long time = level.getDayTime();
        var site = POS.above(level.getMaxBuildHeight() - test.absolutePos(POS).getY() - 30);
        var position = test.absolutePos(site);
        test.assertTrue(level.isEmptyBlock(position), "Use an empty sky fixture for MoreSolarPanels");
        try {
            level.setDayTime(6000);
            level.updateSkyBrightness();
            for (var tier : List.of("advanced", "hybrid", "light_absorbing", "photonic", "quantum", "singular", "spectral", "ultimate_hybrid")) {
                var key = ResourceLocation.fromNamespaceAndPath("solarpanels", tier + "_solar_panel");
                var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, site, key);
                var parts = MachineParts.get(tile);
                var buffer = tile.getEnergyContainers(null).get(0);
                var capacity = buffer.getMaxEnergy().copy();
                tick(tile);
                var normal = energy(tile).copy();
                test.assertTrue(parts != null && parts.install(0, MekThermalPart.ATOMIC.stack())
                                && parts.install(1, MekThermalPart.RENEWABLE.stack()) && parts.install(2, MekThermalPart.MOONLIGHT.stack())
                                && parts.install(3, MekThermalPart.EXPORT.stack()) && parts.install(4, MekThermalPart.STORAGE_COIL.stack())
                                && buffer.getMaxEnergy().equals(capacity.multiply(36)), "Expand and specialize " + key);
                buffer.setEnergy(FloatingLong.ZERO);
                tick(tile);
                test.assertTrue(!normal.isZero() && normal.multiply(1.25).equals(energy(tile)), "Actual solar boost on " + key + " " + normal + " / " + energy(tile));
                level.setDayTime(18000);
                level.updateSkyBrightness();
                buffer.setEnergy(FloatingLong.ZERO);
                tick(tile);
                test.assertTrue(!energy(tile).isZero(), "Real moonlight production on " + key);
                level.setDayTime(6000);
                level.updateSkyBrightness();
            }
            System.out.println("MKE_FORGE_SOLAR_ADDON_OK registered=8 daylight=1.25 moonlight=8");
        } finally {
            level.setDayTime(time);
            level.updateSkyBrightness();
            level.removeBlock(position, false);
        }
        test.succeed();
    }

    private static boolean available(GameTestHelper test) {
        if (ModList.get().isLoaded("mekanismgenerators")) {
            return true;
        }
        test.succeed();
        return false;
    }

    private static TileEntityMekanism place(GameTestHelper test, BlockPos pos, String name) {
        return (TileEntityMekanism) CrossSmelterGameTest.place(test, pos, ResourceLocation.fromNamespaceAndPath("mekanismgenerators", name));
    }

    private static FloatingLong energy(TileEntityMekanism tile) {
        return tile.getEnergyContainers(null).get(0).getEnergy();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void tick(TileEntityMekanism tile) {
        var level = tile.getLevel();
        BlockEntityTicker ticker = tile.getBlockState().getTicker(level, tile.getType());
        ticker.tick(level, tile.getBlockPos(), tile.getBlockState(), tile);
    }
}
