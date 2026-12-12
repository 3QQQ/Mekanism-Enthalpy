package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekBinParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.registries.MekanismGases;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityBin;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekComponentHostGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final List<String> TIERS = List.of("basic", "advanced", "elite", "ultimate");

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void mekGeneratorsUseThermalPartsAndKeepNativePower(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekanismgenerators")) {
            test.succeed();
            return;
        }
        for (String name : List.of("heat_generator", "bio_generator", "gas_burning_generator", "solar_generator",
                "advanced_solar_generator", "wind_generator")) {
            var tile = (TileEntityMekanism) place(test, "mekanismgenerators", name);
            var energy = tile.getEnergyContainers(null).get(0);
            var base = energy.getMaxEnergy().copy();
            var parts = install(test, tile, true);
            test.assertTrue(energy.getMaxEnergy().equals(base.multiply(12)), "Expanded generator buffer: " + name);
            energy.setEnergy(base.multiply(3));
            test.assertTrue(parts.remove(1).isEmpty(), "Wait for stored generator power to fit when removing the coil");
            var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
            test.getLevel().setBlockEntity(restored);
            var restoredEnergy = restored.getEnergyContainers(null).get(0);
            test.assertTrue(restoredEnergy.getEnergy().equals(base.multiply(3)) && restoredEnergy.getMaxEnergy().equals(base.multiply(12)),
                    "Generator power and both components survive a region read: " + name);
            restoredEnergy.extract(base.multiply(2), Action.EXECUTE, AutomationType.INTERNAL);
            test.assertTrue(!MachineParts.get(restored).remove(1).isEmpty() && restoredEnergy.getMaxEnergy().equals(base.multiply(2)),
                    "The original output container can discharge and then detach the coil: " + name);
        }
        System.out.println("MKE_FORGE_GENERATOR_PARTS_OK six official generator types");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void finiteMekStorageUsesItsOwnCapacity(GameTestHelper test) {
        for (String tier : TIERS) {
            var cube = (TileEntityEnergyCube) place(test, "mekanism", tier + "_energy_cube");
            var energy = cube.getEnergyContainer();
            var baseEnergy = energy.getMaxEnergy().copy();
            install(test, cube, true);
            test.assertTrue(energy.getMaxEnergy().equals(baseEnergy.multiply(12)), "Energy cube expansion " + tier);

            var fluid = (TileEntityFluidTank) place(test, "mekanism", tier + "_fluid_tank");
            int fluidBase = fluid.fluidTank.getCapacity();
            var fluidParts = install(test, fluid, false);
            test.assertTrue(fluid.fluidTank.getCapacity() == fluidBase * 2, "Fluid tank expansion " + tier);
            fluid.fluidTank.insert(new FluidStack(Fluids.WATER, fluidBase + 1), Action.EXECUTE, AutomationType.EXTERNAL);
            test.assertTrue(fluid.fluidTank.getFluidAmount() == fluidBase + 1 && fluidParts.remove(0).isEmpty(), "Retain fluid above its native limit");

            var chemical = (TileEntityChemicalTank) place(test, "mekanism", tier + "_chemical_tank");
            var gas = chemical.getGasTank();
            long chemicalBase = gas.getCapacity();
            var chemicalParts = install(test, chemical, false);
            test.assertTrue(gas.getCapacity() == chemicalBase * 2
                            && chemical.getInfusionTank().getCapacity() == chemicalBase * 2
                            && chemical.getPigmentTank().getCapacity() == chemicalBase * 2
                            && chemical.getSlurryTank().getCapacity() == chemicalBase * 2,
                    "All four chemical types expand on the same tank " + tier);
            gas.setStack(MekanismGases.HYDROGEN.getStack(chemicalBase + 1));
            test.assertTrue(gas.getStored() == chemicalBase + 1 && chemicalParts.remove(0).isEmpty(), "Retain gas above its native limit");

            var bin = (TileEntityBin) place(test, "mekanism", tier + "_bin");
            var slot = bin.getBinSlot();
            int baseCount = slot.getLimit(new ItemStack(Items.STONE));
            var binParts = install(test, bin, false);
            test.assertTrue(slot.getLimit(new ItemStack(Items.STONE)) == baseCount * 2, "Bin expansion " + tier);
            slot.insertItem(new ItemStack(Items.STONE, baseCount + 1), Action.EXECUTE, AutomationType.MANUAL);
            test.assertTrue(slot.getCount() == baseCount + 1 && binParts.remove(0).isEmpty(), "Retain bin stock above its native limit");
        }
        for (String name : List.of("creative_energy_cube", "creative_fluid_tank", "creative_chemical_tank", "creative_bin",
                "electrolytic_separator", "rotary_condensentrator")) {
            test.assertTrue(MachineParts.get(place(test, "mekanism", name)) == null, "Unrelated or unbounded device: " + name);
        }
        System.out.println("MKE_FORGE_STORAGE_PARTS_OK four tiers each of energy cubes, fluid tanks, chemical tanks and bins");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void storagePartsFollowTierInstallersAndDrops(GameTestHelper test) {
        var cube = (TileEntityEnergyCube) place(test, "mekanism", "basic_energy_cube");
        var player = RedstoneFactoryGameTest.nearby(test);
        var base = cube.getEnergyContainer().getMaxEnergy().copy();
        install(test, cube, true);
        var payload = base.multiply(7);
        cube.getEnergyContainer().setEnergy(payload);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(player, cube.getBlockPos()).consumesAction(), "Install the native advanced tier");
        var upgraded = (TileEntityEnergyCube) test.getLevel().getBlockEntity(cube.getBlockPos());
        test.assertTrue(MachineParts.get(upgraded).hasParts() && upgraded.getEnergyContainer().getEnergy().equals(payload),
                "The native installer carries the expanded storage and both components");
        var held = carryAndReplace(test, upgraded);
        test.assertTrue(((TileEntityEnergyCube) held).getEnergyContainer().getEnergy().equals(payload), "Retain carried energy");

        var fluid = (TileEntityFluidTank) place(test, "mekanism", "basic_fluid_tank");
        int amount = fluid.fluidTank.getCapacity() + 10;
        install(test, fluid, false);
        fluid.fluidTank.setStackUnchecked(new FluidStack(Fluids.WATER, amount));
        test.assertTrue(fluid.fluidTank.getFluidAmount() == amount, "Seed the high-capacity fluid snapshot");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(player, fluid.getBlockPos()).consumesAction(), "Install the native advanced fluid tank tier");
        var upgradedFluid = (TileEntityFluidTank) test.getLevel().getBlockEntity(fluid.getBlockPos());
        test.assertTrue(MachineParts.get(upgradedFluid).hasParts() && upgradedFluid.fluidTank.getFluidAmount() == amount,
                "Fluid tier upgrade must keep " + amount + " of water and its component, got " + upgradedFluid.fluidTank.getFluidAmount());
        var placedFluid = (TileEntityFluidTank) carryAndReplace(test, upgradedFluid);
        test.assertTrue(placedFluid.fluidTank.getFluidAmount() == amount, "Retain carried fluid");

        var bin = (TileEntityBin) place(test, "mekanism", "basic_bin");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT));
        var click = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, bin.getBlockPos(),
                new BlockHitResult(Vec3.atCenterOf(bin.getBlockPos()), Direction.UP, bin.getBlockPos(), false));
        MekBinParts.interact(click);
        test.assertTrue(click.isCanceled() && player.getMainHandItem().isEmpty() && MachineParts.get(bin).hasParts(), "Install in the bin at its side");
        var remove = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, bin.getBlockPos(),
                new BlockHitResult(Vec3.atCenterOf(bin.getBlockPos()), Direction.UP, bin.getBlockPos(), false));
        MekBinParts.interact(remove);
        test.assertTrue(remove.isCanceled() && MekThermalPart.forStack(player.getMainHandItem()) == MekThermalPart.HARDENED && !MachineParts.get(bin).hasParts(),
                "Take the same component out of the bin on the side");
        System.out.println("MKE_FORGE_STORAGE_CARRY_OK native installers, legitimate block placement and bin side interaction");
        test.succeed();
    }

    private static BlockEntity carryAndReplace(GameTestHelper test, TileEntityMekanism tile) {
        var world = test.getLevel();
        var pos = tile.getBlockPos();
        var player = RedstoneFactoryGameTest.nearby(test);
        var drop = Block.getDrops(tile.getBlockState(), world, pos, tile, player, new ItemStack(Items.DIAMOND_PICKAXE)).stream()
                .filter(item -> item.is(tile.getBlockState().getBlock().asItem())).findFirst().orElseThrow();
        test.assertTrue(BlockItem.getBlockEntityData(drop) != null, "The dropped device carries its component data");
        world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var context = new DirectionalPlaceContext(world, pos, Direction.UP, drop, Direction.UP);
        test.assertTrue(((BlockItem) drop.getItem()).place(context).consumesAction(), "Native placement carries the components back");
        var placed = world.getBlockEntity(pos);
        test.assertTrue(MachineParts.get(placed) != null && MachineParts.get(placed).hasParts(), "Both block and carried component data are restored");
        return placed;
    }

    static MachineParts install(GameTestHelper test, BlockEntity tile, boolean coil) {
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT)),
                "Install the actual Thermal component on " + tile.getBlockState());
        boolean installed = parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL));
        test.assertTrue(installed == coil && parts.supports(MekThermalPart.STORAGE_COIL) == coil, "Only suitable native containers have the electricity coil slot");
        return parts;
    }

    private static net.minecraft.world.InteractionResult useInstaller(net.minecraft.world.entity.player.Player player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        return player.getMainHandItem().getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static BlockEntity place(GameTestHelper test, String namespace, String id) {
        return CrossSmelterGameTest.place(test, POS, ResourceLocation.fromNamespaceAndPath(namespace, id));
    }

}

