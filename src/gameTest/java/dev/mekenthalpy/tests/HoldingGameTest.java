package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.HoldingSupport;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import java.util.List;
import java.util.Objects;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.registries.MekanismGases;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HoldingGameTest {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void cofhHoldingBooksWorkInSurvivalAndExpandEnergyAndGas(GameTestHelper test) {
        var tablet = new ItemStack(MekanismItems.ENERGY_TABLET.get());
        var base = StorageUtils.getEnergyContainer(tablet, 0).getMaxEnergy().copy();
        for (int level = 1; level <= 4; level++) {
            var output = enchant(test, tablet, level);
            var buffer = StorageUtils.getEnergyContainer(output, 0);
            test.assertTrue(buffer.getMaxEnergy().equals(base.multiply(1 + 0.5 * level)), "Energy tablet level " + level
                    + " native " + base + " actual " + buffer.getMaxEnergy());
        }
        for (String name : List.of("jetpack", "flamethrower", "scuba_tank")) {
            var original = item("mekanism:" + name);
            var gas = original.getCapability(Capabilities.GAS_HANDLER).orElseThrow(AssertionError::new);
            var expanded = enchant(test, original, 4).getCapability(Capabilities.GAS_HANDLER).orElseThrow(AssertionError::new);
            test.assertTrue(expanded.getTankCapacity(0) == gas.getTankCapacity(0) * 3,
                    "Real " + name + " fuel tank expands with Holding " + expanded.getTankCapacity(0) + " / " + gas.getTankCapacity(0));
        }
        test.assertTrue(HoldingSupport.scale(Long.MAX_VALUE - 5, 4) == Long.MAX_VALUE && HoldingSupport.scale(5, 1) == 7,
                "Large addon capacities saturate without losing low bits");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void holdingStacksWithThermalPartsAndSurvivesDropsAndCrafting(GameTestHelper test) {
        for (var type : List.of("energy_cube", "fluid_tank", "chemical_tank", "bin")) {
            var raw = item("mekanism:basic_" + type);
            var shell = enchant(test, raw, 4);
            var tile = place(test, shell);
            test.assertTrue(HoldingSupport.level(tile) == 4, "Place the enchanted " + type);
            var parts = MachineParts.get(tile);
            long nominal = capacity(tile, type) / 3;
            test.assertTrue(nominal > 0 && parts.install(0, MekThermalPart.HARDENED.stack()) && capacity(tile, type) == nominal * 6,
                    "Multiply Holding IV and hardened capacity " + type + ", observed " + capacity(tile, type));
            long stored = nominal * 3 + 1;
            fill(tile, type, stored);
            test.assertTrue(parts.remove(0).isEmpty(), "Do not allow an overfull " + type + " to lose its component");
            var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
            test.getLevel().setBlockEntity(restored);
            test.assertTrue(capacity(restored, type) == nominal * 6 && amount(restored, type) == stored, "Reload overfull " + type);
            var held = MekCarriedPartsGameTest.harvest(test, restored);
            test.assertTrue(HoldingSupport.level(held) == 4 && heldCapacity(held, type) == nominal * 6,
                    "Held capacity and enchantment of " + type + " expected " + nominal * 6 + " got " + heldCapacity(held, type));
            var upgraded = MekCarriedPartsGameTest.craftAndPlace(test, restored, held, "mekanism:" + type + "/advanced");
            test.assertTrue(HoldingSupport.level(upgraded) == 4 && amount(upgraded, type) == stored,
                    "Preserve content and enchantment through " + type + " crafting");
            test.assertTrue(!MachineParts.get(upgraded).remove(0).isEmpty() && amount(upgraded, type) == stored,
                    "The larger tier now fits without the component");
        }
        System.out.println("MKE_HOLDING_STORAGE_OK energy fluid chemical bin");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void holdingOnlyInstallerAndBareDropPreserveTheEnchant(GameTestHelper test) {
        var stack = enchant(test, item("mekanism:basic_energy_cube"), 3);
        var cube = place(test, stack);
        var energy = cube.getEnergyContainers(null).get(0);
        energy.setEnergy(energy.getMaxEnergy());
        var maximum = energy.getMaxEnergy().copy();
        var owner = RedstoneFactoryGameTest.nearby(test);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
        var pos = cube.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        test.assertTrue(owner.getMainHandItem().getItem().useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Use a real tier installer on a device with just Holding");
        var upgraded = (TileEntityMekanism) test.getLevel().getBlockEntity(pos);
        test.assertTrue(HoldingSupport.level(upgraded) == 3 && upgraded.getEnergyContainers(null).get(0).getEnergy().equals(maximum),
                "Tier installer keeps the full charge and level");
        var drop = net.minecraft.world.level.block.Block.getDrops(upgraded.getBlockState(), test.getLevel(), pos, upgraded, owner,
                new ItemStack(Items.DIAMOND_PICKAXE)).get(0);
        test.assertTrue(HoldingSupport.level(drop) == 3 && HoldingSupport.level(place(test, drop)) == 3, "Break and replace the enchanted cube");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void independentTankAndFactoryAugmentsProtectActualContents(GameTestHelper test) {
        for (String type : List.of("fluid_tank", "chemical_tank")) {
            var tile = place(test, enchant(test, item("mekanism:basic_" + type), 2));
            var parts = MachineParts.get(tile);
            boolean liquid = type.equals("fluid_tank");
            var correct = liquid ? MekThermalPart.FLUID_BUFFER : MekThermalPart.CHEMICAL_BUFFER;
            var wrong = liquid ? MekThermalPart.CHEMICAL_BUFFER : MekThermalPart.FLUID_BUFFER;
            long held = capacity(tile, type);
            test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && !parts.install(1, wrong.stack())
                            && parts.install(1, correct.stack()) && capacity(tile, type) == held * (liquid ? 8 : 3),
                    "Use only the matching capacity part on " + type + ", before " + held + " actual " + capacity(tile, type));
            fill(tile, type, held * 2 + 1);
            test.assertTrue(parts.remove(1).isEmpty(), "Cannot decrease storage below contents on " + type);
            var carried = MekCarriedPartsGameTest.harvest(test, tile);
            test.assertTrue(heldCapacity(carried, type) == capacity(tile, type), "Carried tank retains all three factors");
            var restored = place(test, carried);
            test.assertTrue(amount(restored, type) == held * 2 + 1 && MachineParts.get(restored).remove(1).isEmpty(),
                    "Retain elevated stock on re-placement");
            fill(restored, type, held * 2);
            test.assertTrue(!MachineParts.get(restored).remove(1).isEmpty() && capacity(restored, type) == held * 2,
                    "Removing at the exact component and enchantment limit must be possible");
        }
        var factory = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ResourceLocation.parse("mekanism:ultimate_infusing_factory"));
        var parts = MachineParts.get(factory);
        var infusion = factory.getInfusionTanks(null).get(0);
        var power = factory.getEnergyContainers(null).get(0);
        var energy = power.getMaxEnergy().copy();
        long normal = infusion.getCapacity();
        test.assertTrue(parts.install(0, MekThermalPart.HARDENED.stack()) && !parts.install(1, MekThermalPart.FACTORY_BUFFER.stack()),
                "Require a reinforced component or higher");
        parts.remove(0);
        test.assertTrue(parts.install(0, MekThermalPart.RESONANT.stack()) && parts.install(1, MekThermalPart.FACTORY_BUFFER.stack())
                        && parts.install(2, MekThermalPart.CHEMICAL_BUFFER.stack()) && parts.install(3, MekThermalPart.STORAGE_COIL.stack())
                        && power.getMaxEnergy().equals(energy.multiply(36)) && infusion.getCapacity() == normal * 6,
                "Factory energy and chemical storage stack independently");
        power.setEnergy(energy.multiply(25));
        infusion.setStack(mekanism.common.registries.MekanismInfuseTypes.REDSTONE.getStack(normal * 5));
        test.assertTrue(parts.remove(1).isEmpty() && parts.remove(2).isEmpty() && parts.remove(3).isEmpty(), "Guard both capacities");
        power.setEnergy(energy.multiply(24));
        test.assertTrue(!parts.remove(1).isEmpty() && power.getMaxEnergy().equals(energy.multiply(24)) && infusion.getStored() == normal * 5,
                "Energy can be reduced while the chemical tank is over its unmodified limit");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void grindstoneOnlyAllowsSafeCapacityChanges(GameTestHelper test) {
        var original = new ItemStack(MekanismItems.ENERGY_TABLET.get());
        var plain = StorageUtils.getEnergyContainer(original, 0).getMaxEnergy();
        var tablet = enchant(test, original, 4);
        var buffer = StorageUtils.getEnergyContainer(tablet, 0);
        buffer.setEnergy(plain.multiply(2));
        var menu = new net.minecraft.world.inventory.GrindstoneMenu(2, RedstoneFactoryGameTest.nearby(test).getInventory());
        menu.getSlot(0).set(tablet.copy());
        test.assertTrue(menu.getSlot(2).getItem().isEmpty(), "Overfull tablet must not lose its extra capacity");
        buffer.setEnergy(plain.copy());
        menu.getSlot(0).set(tablet.copy());
        var safe = menu.getSlot(2).getItem();
        test.assertTrue(!safe.isEmpty() && HoldingSupport.level(safe) == 0 && StorageUtils.getEnergyContainer(safe, 0).getEnergy().equals(plain),
                "Allow normal grinding at the exact native capacity with charge intact");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void everyRegisteredHoldingDeviceGainsARealCapacity(GameTestHelper test) {
        int devices = 0;
        for (var item : ForgeRegistries.ITEMS.getValues()) {
            var key = ForgeRegistries.ITEMS.getKey(item);
            if (!HoldingSupport.equipment(key)) {
                continue;
            }
            var original = new ItemStack(item);
            var charged = enchant(test, original, 2);
            int verified = 0;
            var raw = original.getCapability(Capabilities.STRICT_ENERGY).orElse(null);
            if (raw != null && raw.getEnergyContainerCount() > 0 && !raw.getMaxEnergy(0).isZero()) {
                var extended = charged.getCapability(Capabilities.STRICT_ENERGY).orElseThrow(AssertionError::new);
                test.assertTrue(extended.getMaxEnergy(0).equals(raw.getMaxEnergy(0).multiply(2)), "Energy capacity of " + key);
                verified++;
            }
            var gas = original.getCapability(Capabilities.GAS_HANDLER).orElse(null);
            if (gas != null && gas.getTanks() > 0 && gas.getTankCapacity(0) > 0) {
                var extended = charged.getCapability(Capabilities.GAS_HANDLER).orElseThrow(AssertionError::new);
                test.assertTrue(extended.getTankCapacity(0) == gas.getTankCapacity(0) * 2, "Fuel or gas capacity of " + key);
                verified++;
            }
            var fluid = original.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElse(null);
            if (fluid != null && fluid.getTanks() > 0 && fluid.getTankCapacity(0) > 0) {
                var extended = charged.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(AssertionError::new);
                test.assertTrue(extended.getTankCapacity(0) == fluid.getTankCapacity(0) * 2, "Fluid capacity of " + key);
                verified++;
            }
            test.assertTrue(verified > 0, "No actual capacity to increase on " + key);
            devices++;
        }
        test.assertTrue(devices >= 15, "Holding equipment coverage " + devices);
        System.out.println("MKE_HOLDING_EQUIPMENT_OK items=" + devices);
        test.succeed();
    }

    public static ItemStack enchant(GameTestHelper test, ItemStack input, int level) {
        var enchantment = Objects.requireNonNull(ForgeRegistries.ENCHANTMENTS.getValue(HoldingSupport.ID));
        var owner = RedstoneFactoryGameTest.nearby(test);
        owner.getAbilities().instabuild = false;
        var menu = new AnvilMenu(3, owner.getInventory());
        menu.getSlot(0).set(input.copy());
        menu.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, level)));
        menu.createResult();
        var result = menu.getSlot(2).getItem().copy();
        test.assertTrue(HoldingSupport.level(result) == level && menu.getCost() > 0 && menu.getCost() < 40,
                "Survival anvil must accept the CoFH Holding book on " + input + " (level " + level + ", result " + result + ")");
        return result;
    }

    static ItemStack item(String id) {
        return CrossSmelterGameTest.part(ResourceLocation.parse(id));
    }

    private static TileEntityMekanism place(GameTestHelper test, ItemStack stack) {
        var level = test.getLevel();
        var pos = test.absolutePos(POS);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var context = new DirectionalPlaceContext(level, pos, Direction.UP, stack, Direction.UP);
        test.assertTrue(((BlockItem) stack.getItem()).place(context).consumesAction(), "Place the enchanted storage");
        return (TileEntityMekanism) level.getBlockEntity(pos);
    }

    private static long capacity(TileEntityMekanism tile, String type) {
        return switch (type) {
            case "energy_cube" -> tile.getEnergyContainers(null).get(0).getMaxEnergy().longValue();
            case "fluid_tank" -> tile.getFluidTanks(null).get(0).getCapacity();
            case "chemical_tank" -> tile.getGasTanks(null).get(0).getCapacity();
            default -> tile.getInventorySlots(null).get(0).getLimit(ItemStack.EMPTY);
        };
    }

    private static long heldCapacity(ItemStack stack, String type) {
        return switch (type) {
            case "energy_cube" -> StorageUtils.getEnergyContainer(stack, 0).getMaxEnergy().longValue();
            case "fluid_tank" -> stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(AssertionError::new).getTankCapacity(0);
            case "chemical_tank" -> stack.getCapability(Capabilities.GAS_HANDLER).orElseThrow(AssertionError::new).getTankCapacity(0);
            default -> MekCarriedParts.binCapacity(stack);
        };
    }

    private static void fill(TileEntityMekanism tile, String type, long amount) {
        switch (type) {
            case "energy_cube" -> tile.getEnergyContainers(null).get(0).setEnergy(mekanism.api.math.FloatingLong.create(amount));
            case "fluid_tank" -> tile.getFluidTanks(null).get(0).setStack(new FluidStack(Fluids.WATER, (int) amount));
            case "chemical_tank" -> tile.getGasTanks(null).get(0).setStack(MekanismGases.HYDROGEN.getStack(amount));
            default -> tile.getInventorySlots(null).get(0).setStack(new ItemStack(Items.STONE, (int) amount));
        }
    }

    private static long amount(TileEntityMekanism tile, String type) {
        return switch (type) {
            case "energy_cube" -> tile.getEnergyContainers(null).get(0).getEnergy().longValue();
            case "fluid_tank" -> tile.getFluidTanks(null).get(0).getFluidAmount();
            case "chemical_tank" -> tile.getGasTanks(null).get(0).getStored();
            default -> tile.getInventorySlots(null).get(0).getCount();
        };
    }
}
