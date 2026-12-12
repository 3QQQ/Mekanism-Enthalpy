package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekEnergyBudget;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.api.math.FloatingLong;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekTieredPartsGameTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 1, 0);

    @GameTest(template = "empty")
    public static void allFiveComponentsRespectNativeCapacityAndUnlockedSockets(GameTestHelper test) {
        var tile = (TileEntityProgressMachine<?>) CrossSmelterGameTest.place(test, ORIGIN, ThermalEndpoints.ENERGIZED_SMELTER);
        var parts = MachineParts.get(tile);
        var energy = CrossSmelterGameTest.mekEnergy(tile);
        var base = energy.getMaxEnergy().copy();
        double[] capacity = {1, 2, 3, 4, 6, 8.5};
        for (var component : MekThermalPart.values()) {
            if (!component.isComponent()) {
                continue;
            }
            int tier = component.tier();
            var cursor = component.stack().copyWithCount(2);
            test.assertTrue(parts.install(0, cursor) && cursor.getCount() == 1 && parts.slots() == tier + 1
                            && energy.getMaxEnergy().equals(base.multiply(capacity[tier])),
                    "Capacity and sockets must match " + component);
            test.assertTrue(!parts.install(tier + 1, MekThermalPart.STORAGE_COIL.stack())
                            && parts.install(tier, MekThermalPart.TRANSFER_COIL.stack()) && parts.remove(0).isEmpty(),
                    "Only unlocked augments and no orphaned augments at " + tier);
            test.assertTrue(energy.getMaxEnergy().equals(base.multiply(capacity[tier] * 2)) && parts.transferMultiplier() == 6,
                    "A coil in the last unlocked socket must work");
            test.assertTrue(!parts.install(1, MekThermalPart.BALANCED_COIL.stack()), "Do not accept a second coil");
            energy.setEnergy(energy.getMaxEnergy());
            test.assertTrue(parts.remove(tier).isEmpty(), "Block removal with an overfull buffer");
            energy.setEnergy(FloatingLong.ZERO);
            test.assertTrue(!parts.remove(tier).isEmpty() && !parts.remove(0).isEmpty() && !parts.hasParts(), "Remove every part");
        }
        for (String name : List.of("atomic_integral_component", "antimatter_integral_component")) {
            var recipe = test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, name)).orElseThrow();
            test.assertTrue(recipe.getIngredients().stream().noneMatch(ingredient -> ingredient.getItems().length == 0),
                    "All late-tier recipe inputs are available: " + name);
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void lateCoilAndEfficiencySurviveRegionReadAndPayOnceWithNativeUpgrades(GameTestHelper test) {
        var tile = (TileEntityProgressMachine<?>) CrossSmelterGameTest.place(test, ORIGIN, ThermalEndpoints.ENERGIZED_SMELTER);
        var parts = MachineParts.get(tile);
        tile.getComponent().addUpgrades(Upgrade.ENERGY, 3);
        tile.getComponent().addUpgrades(Upgrade.SPEED, 2);
        var nativeCost = CrossSmelterGameTest.mekEnergy(tile).getEnergyPerTick().copy();
        test.assertTrue(parts.install(0, MekThermalPart.ANTIMATTER.stack()), "Install antimatter");
        for (int slot = 1; slot <= 4; slot++) {
            var augment = MekThermalPart.EFFICIENCY.stack();
            augment.getOrCreateTag().putFloat("MachineEnergy", 0);
            test.assertTrue(parts.install(slot, augment), "Install efficiency " + slot);
        }
        test.assertTrue(!parts.install(5, MekThermalPart.EFFICIENCY.stack()) && parts.install(5, MekThermalPart.BALANCED_COIL.stack()),
                "Cap efficiency at four and use a coil in slot five");
        var snapshot = parts.serializeNBT();
        parts.deserializeNBT(snapshot);
        test.assertTrue(parts.serializeNBT().equals(snapshot), "Repeated snapshot restore is idempotent");
        var restored = (TileEntityProgressMachine<?>) CrossSmelterGameTest.readRegion(test, tile);
        test.getLevel().setBlockEntity(restored);
        var saved = MachineParts.get(restored);
        var energy = CrossSmelterGameTest.mekEnergy(restored);
        test.assertTrue(saved.serializeNBT().equals(snapshot) && saved.storageMultiplier() == 34 && saved.transferMultiplier() == 4
                        && saved.copies().stream().filter(stack -> !stack.isEmpty()).count() == 6,
                "Persist all six items, custom tags and capacity across real chunk IO");
        var cost = nativeCost.multiply(6 * 0.6561);
        test.assertTrue(cost.equals(energy.getEnergyPerTick()), "Apply four real Thermal factors after MEK upgrades: "
                + nativeCost + " -> " + energy.getEnergyPerTick() + " expected " + cost);
        int duration = restored.getTicksRequired();
        var last = FloatingLong.create(0, (short) 1);
        test.assertTrue(MekEnergyBudget.available(cost.subtract(last), cost) == 0 && MekEnergyBudget.available(cost, cost) == 1
                        && MekEnergyBudget.available(cost.multiply(7), cost) == 7
                        && MekEnergyBudget.available(FloatingLong.MAX_VALUE, last) == Integer.MAX_VALUE,
                "Fractional budget edges including the unsigned limit");
        energy.setEnergy(cost.multiply(duration).subtract(last));
        restored.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(Items.RAW_IRON));
        test.runAfterDelay(duration + 5, () -> {
            var out = restored.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow();
            test.assertTrue(out.isEmpty() && energy.getEnergy().equals(cost.subtract(last)), "A shortage of 0.0001 J must pause the last tick");
            energy.setEnergy(energy.getEnergy().add(last));
        });
        test.runAfterDelay(duration + 10, () -> {
            var out = restored.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow();
            test.assertTrue(out.getStack().is(Items.IRON_INGOT) && out.getCount() == 1 && energy.getEnergy().isZero(),
                    "One operation must consume the discounted budget exactly. Output " + out.getStack()
                            + ", remaining " + energy.getEnergy() + ", original rate " + cost + ", live rate "
                            + energy.getEnergyPerTick() + ", duration " + duration + " -> " + restored.getTicksRequired());
            for (int slot = 1; slot <= 5; slot++) {
                test.assertTrue(!saved.remove(slot).isEmpty(), "Return slot " + slot);
            }
            test.assertTrue(!saved.remove(0).isEmpty() && energy.getEnergyPerTick().equals(nativeCost), "Restore native energy use");
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void energyCubeCoilsChangeRealInternalThroughputAndExcludeEfficiency(GameTestHelper test) {
        var cube = (TileEntityEnergyCube) CrossSmelterGameTest.place(test, ORIGIN,
                ResourceLocation.fromNamespaceAndPath("mekanism", "basic_energy_cube"));
        var parts = MachineParts.get(cube);
        var energy = cube.getEnergyContainer();
        var base = cube.getTier().getOutput();
        test.assertTrue(parts.install(0, MekThermalPart.RESONANT.stack()) && !parts.install(1, MekThermalPart.EFFICIENCY.stack()),
                "Cubes must reject processing efficiency");
        for (var coil : List.of(MekThermalPart.STORAGE_COIL, MekThermalPart.BALANCED_COIL, MekThermalPart.TRANSFER_COIL)) {
            test.assertTrue(parts.install(1, coil.stack()), "Install " + coil);
            energy.setEnergy(energy.getMaxEnergy());
            var amount = energy.extract(energy.getMaxEnergy(), Action.EXECUTE, AutomationType.INTERNAL);
            int multiplier = coil == MekThermalPart.STORAGE_COIL ? 2 : coil == MekThermalPart.BALANCED_COIL ? 4 : 6;
            test.assertTrue(amount.equals(base.multiply(multiplier)), "Actual cube rate " + coil + " got " + amount);
            energy.setEnergy(FloatingLong.ZERO);
            test.assertTrue(!parts.remove(1).isEmpty(), "Recover " + coil);
        }
        test.succeed();
    }
}
