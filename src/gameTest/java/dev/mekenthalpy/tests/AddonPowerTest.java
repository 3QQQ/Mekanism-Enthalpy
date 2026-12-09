package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.AugmentableEnergyBuffer;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeCubeEnergy;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.api.math.MathUtils;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.interfaces.ISideConfiguration;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class AddonPowerTest {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 5);
    private static final String GENERATORS = "mekanismgenerators";
    private static final List<String> GENERATOR_PATHS = List.of("heat_generator", "bio_generator", "gas_burning_generator",
            "solar_generator", "advanced_solar_generator", "wind_generator");

    @GameTest(template = "power", batch = "addonPower")
    public static void generatorStorageAndOutputObeyTheNativeFuelCycle(GameTestHelper test) {
        if (!ModList.get().isLoaded(GENERATORS)) {
            test.succeed();
            return;
        }
        for (String path : GENERATOR_PATHS) {
            var tile = place(test, SOURCE, GENERATORS + ":" + path);
            var energy = MekanismMachineSupport.energy(tile);
            var generator = (NativeGenerator) tile;
            long capacity = energy.getMaxEnergy();
            long output = generator.getMaxOutput();
            component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            augment(test, tile, 0, EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack());
            test.assertTrue(capacity > 0 && output > 0 && energy.getMaxEnergy() == capacity * 2 && generator.getMaxOutput() == output * 2,
                    path + " must apply both rules at the native buffer and emitter");
            test.assertTrue(energy.insert(23, Action.EXECUTE, AutomationType.EXTERNAL) == 23 && energy.isEmpty(),
                    "The generator buffer must preserve its output-only electrical port");
            test.assertTrue(MachineUpgrades.installAugment(tile, 1, EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.WRONG_MACHINE, "Fuel-duration rules require a supported burn cycle");
            var preview = MachineAugmentPreview.capture(tile);
            test.assertTrue(preview.mode() == MachineAugmentPreview.Mode.GENERATOR_OUTPUT && preview.capacity() == 2_000 && preview.export() == 2_000,
                    "Generator sockets must preview the installed storage and output multipliers");
        }

        var bio = place(test, SOURCE, GENERATORS + ":bio_generator");
        var energy = MekanismMachineSupport.energy(bio);
        long plainRate = ((NativeGenerator) bio).getMaxOutput();
        var fuel = bio.getFluidTanks(null).getFirst();
        var bioethanol = BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(GENERATORS + ":bioethanol")).orElseThrow();
        test.assertTrue(fuel.insert(new FluidStack(bioethanol, 5), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "The native tank must accept bioethanol");
        tick(test, bio);
        long perUnit = energy.getEnergy();
        test.assertTrue(perUnit > 0 && fuel.getFluidAmount() == 4, "The unmodified generator must burn exactly one mB");
        component(test, bio, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        augment(test, bio, 0, EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack());
        tick(test, bio);
        test.assertTrue(energy.getEnergy() == perUnit * 2 && fuel.getFluidAmount() == 3, "The output coil must preserve energy per mB");
        energy.setEnergy(energy.getMaxEnergy());
        tick(test, bio);
        test.assertTrue(energy.getEnergy() == energy.getMaxEnergy() && fuel.getFluidAmount() == 3, "Full storage must pause the native fuel debit");

        var restored = (TileEntityMekanism) BufferIntegrationTest.dismantleAndPlace(test, bio);
        energy = MekanismMachineSupport.energy(restored);
        test.assertTrue(energy.getEnergy() == energy.getMaxEnergy() && restored.getFluidTanks(null).getFirst().getFluidAmount() == 3
                        && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get()),
                "Placement must restore expanded energy, the actual fuel and both installed parts");
        var side = restored.getDirection();
        var sinkPos = restored.getBlockPos().relative(side);
        test.getLevel().setBlockAndUpdate(sinkPos, MekanismBlocks.ULTIMATE_ENERGY_CUBE.get().defaultBlockState());
        var receiver = (TileEntityMekanism) test.getLevel().getBlockEntity(sinkPos);
        inputOnly(receiver);
        long initial = energy.getEnergy();
        tick(test, restored);
        long delivered = MekanismMachineSupport.energy(receiver).getEnergy();
        test.assertTrue(delivered == plainRate * 2 && initial - energy.getEnergy() + perUnit == delivered
                        && restored.getFluidTanks(null).getFirst().getFluidAmount() == 2,
                "The native output face must charge the actual receiving cube and pay for the next fuel tick");
        MachineUpgrades.removeAugment(restored, 0);
        tick(test, restored);
        test.assertTrue(MekanismMachineSupport.energy(receiver).getEnergy() - delivered == plainRate,
                "Removing the coil must immediately restore the original cable-emission budget");
        LogUtils.getLogger().info("MKE_GENERATORS_OK hosts=6 bio_j_per_mb={} native_export={} augmented_export={} carried_capacity={}",
                perUnit, plainRate, delivered, energy.getMaxEnergy());
        test.succeed();
    }

    @GameTest(template = "power", batch = "renewableThrottle")
    public static void throttlingUsesRealSolarAndWindProduction(GameTestHelper test) {
        if (!ModList.get().isLoaded(GENERATORS)) {
            test.succeed();
            return;
        }
        test.setDayTime(6_000);
        for (String path : List.of("solar_generator", "advanced_solar_generator", "wind_generator")) {
            var tile = place(test, SOURCE, GENERATORS + ":" + path);
            component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            var energy = MekanismMachineSupport.energy(tile);
            var generator = (NativeGenerator.Renewable) tile;
            for (int i = 0; i < 40 && generator.mekenthalpy$lastProduction() == 0; i++) {
                tick(test, tile);
            }
            long potential = generator.mekenthalpy$lastProduction();
            test.assertTrue(potential > 1, "The fixture needs real daylight or wind for " + path + ", got " + potential);
            augment(test, tile, 0, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack());
            long capacity = energy.getMaxEnergy();
            long room = capacity / 4;
            long initial = capacity - room;
            energy.setEnergy(initial);
            tick(test, tile);
            long actual = generator.mekenthalpy$lastProduction();
            test.assertTrue(actual == Math.max(1L, (long) (potential * (room / (double) capacity))) && energy.getEnergy() - initial == actual,
                    "Throttle and the real buffer must agree on " + path + ": potential=" + potential + ", actual=" + actual);
            energy.setEnergy(capacity);
            tick(test, tile);
            test.assertTrue(generator.mekenthalpy$lastProduction() == 0 && energy.getEnergy() == capacity, "Full storage must credit zero generation");
            MachineUpgrades.removeAugment(tile, 0);
            energy.setEnergy(0);
            tick(test, tile);
            test.assertTrue(generator.mekenthalpy$lastProduction() == potential && energy.getEnergy() == potential,
                    "Removing the throttle must restore native generation for " + path);
            LogUtils.getLogger().info("MKE_RENEWABLE_OK {} native_j={} quarter_room_j={} full_j=0", path, potential, actual);
        }
        test.succeed();
    }

    @GameTest(template = "power", batch = "cubeCoils")
    public static void highTierCubesTransferTheConfiguredAmountOnTheirActualFaces(GameTestHelper test) {
        checkCubeOutput(test, "mekanism:ultimate_energy_cube");
        for (var family : CubeFamily.values()) {
            if (ModList.get().isLoaded(family.namespace)) {
                for (String tier : family.tiers) {
                    checkCubeOutput(test, family.id(tier, "_energy_cube"));
                }
            }
        }
        var creative = place(test, SOURCE, "mekanism:creative_energy_cube");
        test.assertFalse(MekanismMachineSupport.supports(creative), "Creative power must stay outside the finite storage rules");
        test.succeed();
    }

    private static void checkCubeOutput(GameTestHelper test, String id) {
        var source = place(test, SOURCE, id);
        var receiver = place(test, SOURCE.east(), id);
        inputOnly(receiver);
        var config = ((ISideConfiguration) source).getConfig().getConfig(TransmissionType.ENERGY);
        for (var side : RelativeSide.values()) {
            config.setDataType(side == RelativeSide.FRONT ? DataType.OUTPUT : DataType.NONE, side);
        }
        config.setEjecting(true);
        var energy = MekanismMachineSupport.energy(source);
        var target = MekanismMachineSupport.energy(receiver);
        test.assertTrue(energy instanceof NativeCubeEnergy && new ItemStack(source.getBlockState().getBlock()).is(Holding.CONTAINERS),
                "The actual storage buffer and enchantment tag must support " + id);
        long capacity = energy.getMaxEnergy();
        energy.setEnergy(capacity);
        long baseRate = energy.extract(Long.MAX_VALUE, Action.SIMULATE, AutomationType.INTERNAL);
        tick(test, source);
        test.assertTrue(baseRate > 0 && target.getEnergy() == baseRate && energy.getEnergy() == capacity - baseRate, "Native output mismatch for " + id);
        component(test, source, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        augment(test, source, 0, EnthalpyItems.STABILIZED_ENERGY_COIL_AUGMENT.toStack());
        long expanded = MathUtils.multiplyClamped(capacity, 9);
        test.assertTrue(energy.getMaxEnergy() == expanded && energy.extract(Long.MAX_VALUE, Action.SIMULATE, AutomationType.INTERNAL) == baseRate * 2,
                "Expanded capacity and battery transfer mismatch for " + id);
        energy.setEnergy(expanded);
        tick(test, source);
        test.assertTrue(target.getEnergy() == baseRate * 3 && energy.getEnergy() == expanded - baseRate * 2,
                "The actual ejection budget and received energy must match the coil on " + id);
        var preview = MachineAugmentPreview.capture(source);
        test.assertTrue(preview.mode() == MachineAugmentPreview.Mode.ENERGY_CUBE && preview.capacity() == 9_000 && preview.usage() == 2_000,
                "The cube's component window must report real capacity and transfer multipliers");
        MachineUpgrades.removeAugment(source, 0);
        long reserve = energy.getEnergy();
        test.assertTrue(energy.getMaxEnergy() < reserve && energy.getNeeded() == 0 && energy.insert(31, Action.EXECUTE, AutomationType.MANUAL) == 31
                        && energy.extract(19, Action.EXECUTE, AutomationType.MANUAL) == 19 && energy.getEnergy() == reserve - 19,
                "Discharging above the downgraded capacity must preserve the exact remainder");
        LogUtils.getLogger().info("MKE_CUBE_PORT_OK {} native_j={} expanded_j={} native_j_per_tick={} coil_j_per_tick={}",
                id, capacity, expanded, baseRate, baseRate * 2);
    }

    @GameTest(template = "power", batch = "cubeTiers")
    public static void installersAndWorkbenchCarryTheActualChargePartsAndHolding(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        try {
            for (var family : CubeFamily.values()) {
                if (ModList.get().isLoaded(family.namespace)) {
                    upgradeCubes(test, player, family, true);
                    upgradeCubes(test, player, family, false);
                }
            }
            test.succeed();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static void upgradeCubes(GameTestHelper test, ServerPlayer player, CubeFamily family, boolean installer) {
        var level = test.getLevel();
        var pos = test.absolutePos(SOURCE);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var holding = HoldingTest.enchantment(test);
        var initial = NativeStorageHoldingTest.anvil(test, player, holding, new ItemStack(MekanismBlocks.ULTIMATE_ENERGY_CUBE.get()));
        var operator = test.makeMockPlayer(GameType.SURVIVAL);
        // The networked GameTest player supplies the resolvable owner profile, but always reports creative mode.
        operator.setUUID(player.getUUID());
        test.assertFalse(operator.isCreative(), "Tier installers must be exercised by a survival player");
        var source = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, initial);
        component(test, source, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        augment(test, source, 0, EnthalpyItems.STABILIZED_ENERGY_COIL_AUGMENT.toStack());
        long charge = 2_300_000_123L;
        MekanismMachineSupport.energy(source).setEnergy(charge);
        for (String tier : family.tiers) {
            if (installer) {
                var tool = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(family.id(tier, "_tier_installer"))).orElseThrow().getDefaultInstance();
                source = (TileEntityMekanism) NativeStorageHoldingTest.upgrade(test, operator, pos, tool);
                test.assertTrue(operator.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "Survival upgrade to " + tier
                        + " must consume the held installer; hand=" + operator.getItemInHand(InteractionHand.MAIN_HAND) + ", block=" + source.getBlockState());
            } else {
                var carried = NativeStorageHoldingTest.dismantle(test, source);
                var recipe = (CraftingRecipe) level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(family.namespace, "energy_cube/" + tier))
                        .orElseThrow().value();
                var ingredients = new ArrayList<ItemStack>();
                for (var ingredient : recipe.getIngredients()) {
                    ingredients.add(ingredient.getItems()[0].copy());
                }
                ingredients.set(4, carried);
                var grid = CraftingInput.of(3, 3, ingredients);
                var next = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value().assemble(grid, level.registryAccess());
                test.assertTrue(!next.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, next) == 4
                                && StorageUtils.getEnergyContainer(next, 0).getEnergy() == charge, "The actual workbench output must carry Holding and charge");
                source = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, next);
            }
            var id = BuiltInRegistries.BLOCK.getKey(source.getBlockState().getBlock());
            var buffer = MekanismMachineSupport.energy(source);
            var saved = source.saveWithFullMetadata(level.registryAccess());
            source = (TileEntityMekanism) BlockEntity.loadStatic(pos, source.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(source);
            var restored = MekanismMachineSupport.energy(source);
            test.assertTrue(id.toString().equals(family.id(tier, "_energy_cube")) && buffer.getEnergy() == charge && restored.getEnergy() == charge
                            && restored.getMaxEnergy() == MathUtils.multiplyClamped(((AugmentableEnergyBuffer) restored).nativeCapacity(), 16)
                            && MachineUpgrades.component(source).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                            && MachineUpgrades.augment(source, 0).is(EnthalpyItems.STABILIZED_ENERGY_COIL_AUGMENT.get()),
                    "Tier handoff lost charge, parts or Holding on " + id + " charge=" + restored.getEnergy() + " capacity=" + restored.getMaxEnergy());
        }
        LogUtils.getLogger().info("MKE_CUBE_UPGRADE_OK {} path={} tiers={} joules={} holding=4", family.namespace, installer ? "installer" : "crafting", family.tiers.size(), charge);
    }

    static TileEntityMekanism place(GameTestHelper test, BlockPos relative, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        var level = test.getLevel();
        var pos = test.absolutePos(relative);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, Attribute.setFacing(block.defaultBlockState(), Direction.EAST));
        return (TileEntityMekanism) level.getBlockEntity(pos);
    }

    static void inputOnly(TileEntityMekanism receiver) {
        var config = ((ISideConfiguration) receiver).getConfig().getConfig(TransmissionType.ENERGY);
        for (var side : RelativeSide.values()) {
            config.setDataType(DataType.INPUT, side);
        }
        config.setEjecting(false);
    }

    static void component(GameTestHelper test, TileEntityMekanism host, ItemStack item) {
        test.assertTrue(MachineUpgrades.installComponent(host, item) == MachineUpgrades.InstallResult.INSTALLED, "Component must install on " + host.getBlockState());
    }

    static void augment(GameTestHelper test, TileEntityMekanism host, int slot, ItemStack item) {
        test.assertTrue(MachineUpgrades.installAugment(host, slot, item) == MachineUpgrades.InstallResult.INSTALLED, "Augment must install on " + host.getBlockState());
    }

    static void tick(GameTestHelper test, TileEntityMekanism tile) {
        TileEntityMekanism.tickServer(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }

    private enum CubeFamily {
        EXTRAS("mekanism_extras", List.of("absolute", "supreme", "cosmic", "infinite")),
        EVOLVED("evolvedmekanism", List.of("overclocked", "quantum", "dense", "multiversal"));

        private final String namespace;
        private final List<String> tiers;

        CubeFamily(String namespace, List<String> tiers) {
            this.namespace = namespace;
            this.tiers = tiers;
        }

        private String id(String tier, String suffix) {
            return namespace + ":" + tier + suffix;
        }
    }
}
