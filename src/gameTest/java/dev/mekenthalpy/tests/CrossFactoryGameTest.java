package dev.mekenthalpy.tests;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.MekEnergyBudget;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import java.util.UUID;
import mekanism.api.chemical.infuse.InfusionStack;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismInfuseTypes;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.factory.TileEntityMetallurgicInfuserFactory;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.common.util.FakePlayerFactory;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CrossFactoryGameTest {
    @GameTest(template = "empty", timeoutTicks = 280)
    public static void nativeSmeltingFactoryInheritsBothPartsAndPaidWorkThroughEveryTier(GameTestHelper test) {
        checkNativeFactory(test, ThermalEndpoints.ENERGIZED_SMELTER, FactoryType.SMELTING, Items.RAW_IRON, Items.IRON_INGOT, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 280)
    public static void nativeCrushingFactoryInheritsBothPartsAndPaidWorkThroughEveryTier(GameTestHelper test) {
        checkNativeFactory(test, ThermalEndpoints.CRUSHER, FactoryType.CRUSHING, Items.COBBLESTONE, Items.GRAVEL, 1);
    }

    @GameTest(template = "empty", timeoutTicks = 280)
    public static void nativeSawingFactoryKeepsBothOutputsAndThermalPartsThroughEveryTier(GameTestHelper test) {
        checkNativeFactory(test, ThermalEndpoints.PRECISION_SAWMILL, FactoryType.SAWING, Items.OAK_LOG, Items.OAK_PLANKS, 6);
    }

    @GameTest(template = "empty", timeoutTicks = 280)
    public static void nativeInfusingFactoryKeepsThermalPartsAndSharedInfusion(GameTestHelper test) {
        checkNativeFactory(test, new ResourceLocation("mekanism", "metallurgic_infuser"), FactoryType.INFUSING,
                CrossSmelterGameTest.part(new ResourceLocation("mekanism", "enriched_iron")).getItem(),
                CrossSmelterGameTest.part(new ResourceLocation("mekanism", "dust_steel")).getItem(), 1);
    }

    private static void checkNativeFactory(GameTestHelper test, ResourceLocation base, FactoryType type, Item input, Item output, int count) {
        checkNativeFactory(test, base, type, input, output, count, false);
    }

    @GameTest(template = "empty", timeoutTicks = 280)
    public static void fullAugmentRowSurvivesAllInstallersAndNineRealLines(GameTestHelper test) {
        checkNativeFactory(test, ThermalEndpoints.ENERGIZED_SMELTER, FactoryType.SMELTING, Items.RAW_IRON, Items.IRON_INGOT, 1, true);
    }

    private static void checkNativeFactory(GameTestHelper test, ResourceLocation base, FactoryType type, Item input, Item output, int count,
                                           boolean advancedParts) {
        var machine = (TileEntityProgressMachine<?>) CrossSmelterGameTest.place(test, new BlockPos(0, 1, 0), base);
        var parts = MachineParts.get(machine);
        var component = advancedParts ? MekThermalPart.ANTIMATTER : MekThermalPart.HARDENED;
        test.assertTrue(parts.install(0, component.stack()) && parts.install(component.tier(), MekThermalPart.STORAGE_COIL.stack()),
                "Install the component and coil");
        if (advancedParts) {
            for (int slot = 1; slot <= 4; slot++) {
                test.assertTrue(parts.install(slot, MekThermalPart.EFFICIENCY.stack()), "Efficiency in slot " + slot);
            }
        }
        var snapshot = parts.serializeNBT();
        boolean sawing = type == FactoryType.SAWING;
        boolean infusing = type == FactoryType.INFUSING;
        if (machine instanceof TileEntityMetallurgicInfuser infuser) {
            infuser.infusionTank.setStack(new InfusionStack(MekanismInfuseTypes.CARBON.get(), 90));
        }
        var sawdust = sawing ? CrossSmelterGameTest.part(ResourceLocation.tryParse("mekanism:sawdust")) : ItemStack.EMPTY;
        if (sawing) {
            var outputs = machine.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
            outputs.get(0).setStack(new ItemStack(output, 2));
            outputs.get(1).setStack(sawdust.copy());
        }
        var energy = CrossSmelterGameTest.mekEnergy(machine);
        var before = energy.getBaseMaxEnergy().multiply(3);
        var rate = energy.getEnergyPerTick().copy();
        energy.setEnergy(before);
        machine.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(input));
        int duration = machine.getTicksRequired();
        test.runAfterDelay(11, () -> {
            var level = test.getLevel();
            var pos = machine.getBlockPos();
            var stored = energy.getEnergy().copy();
            int paid = MekEnergyBudget.available(before.subtract(stored), rate);
            test.assertTrue(paid > 0 && paid < duration, "The conversion must start from partway-paid work");
            var owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "mke-tier-test"));
            owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
            var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER.get(), MekanismItems.ADVANCED_TIER_INSTALLER.get(),
                    MekanismItems.ELITE_TIER_INSTALLER.get(), MekanismItems.ULTIMATE_TIER_INSTALLER.get());
            var tiers = new FactoryTier[]{FactoryTier.BASIC, FactoryTier.ADVANCED, FactoryTier.ELITE, FactoryTier.ULTIMATE};
            try {
                for (int i = 0; i < tiers.length; i++) {
                    var installer = installers.get(i);
                    owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(installer));
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
                    test.assertTrue(installer.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction()
                                    && level.getBlockState(pos).is(MekanismBlocks.getFactory(tiers[i], type).getBlock()),
                            "The original Mekanism tier installer must convert to " + tiers[i]);
                    var factory = (TileEntityFactory<?>) level.getBlockEntity(pos);
                    assertParts(test, factory, tiers[i].name(), snapshot, rate, advancedParts);
                    if (sawing) assertSawingCarry(test, factory, output, sawdust);
                    if (infusing) assertInfusion(test, factory);
                    var migratedInput = factory.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance)
                            .findFirst().orElseThrow().getStack();
                    test.assertTrue(factory.getEnergyContainer().getEnergy().equals(stored) && factory.getProgress(0) == paid
                                    && migratedInput.is(input), "Tier " + tiers[i] + " must keep the first line, paid work and all excess energy"
                                    + " (energy " + factory.getEnergyContainer().getEnergy() + "/" + stored + ", ticks " + factory.getProgress(0)
                                    + "/" + paid + ", input " + migratedInput + ")");
                    for (int line = 1; line < tiers[i].processes; line++) {
                        test.assertTrue(factory.getProgress(line) == 0, "Added lines must have no inherited work");
                    }
                }
            } finally {
                owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            var upgraded = (TileEntityFactory<?>) level.getBlockEntity(pos);
            var restored = (TileEntityFactory<?>) CrossSmelterGameTest.readRegion(test, upgraded);
            assertParts(test, restored, "region readback", snapshot, rate, advancedParts);
            if (sawing) assertSawingCarry(test, restored, output, sawdust);
            if (infusing) assertInfusion(test, restored);
            test.assertTrue(restored.getEnergyContainer().getEnergy().equals(stored) && restored.getProgress(0) == paid,
                    "The ultimate factory must reload the native energy and work together with the foreign parts");
            level.setBlockEntity(restored);
            var inputs = restored.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).toList();
            test.assertTrue(inputs.size() == 9, "The ultimate tier must expose nine native lines");
            for (int line = 1; line < inputs.size(); line++) {
                inputs.get(line).setStack(new ItemStack(input));
            }
            var budget = restored.getEnergyContainer().getEnergyPerTick().multiply(9L * restored.getTicksRequired() - paid);
            test.assertTrue(!budget.greaterThan(restored.getEnergyContainer().getMaxEnergy()), "The installed parts must fit the full factory budget");
            restored.getEnergyContainer().setEnergy(budget);
            test.runAfterDelay(restored.getTicksRequired() + 7, () -> {
                var outputs = restored.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
                int outputsPerLine = sawing ? 2 : 1;
                test.assertTrue(outputs.size() == 9 * outputsPerLine
                                && inputs.stream().allMatch(slot -> slot.isEmpty()) && restored.getEnergyContainer().getEnergy().isZero(),
                        "Nine lines must finish once and debit only their unpaid native work");
                if (infusing) {
                    test.assertTrue(((TileEntityMetallurgicInfuserFactory) restored).getInfusionTank().isEmpty(),
                            "Nine original batches must use exactly ninety units of native infusion");
                }
                for (int lane = 0; lane < 9; lane++) {
                    var main = outputs.get(lane * outputsPerLine).getStack();
                    test.assertTrue(main.is(output) && main.getCount() == count + (sawing && lane == 0 ? 2 : 0),
                            "Each native line must finish exactly one primary batch");
                    if (sawing) {
                        var extra = outputs.get(lane * outputsPerLine + 1).getStack();
                        int carried = lane == 0 ? 1 : 0;
                        test.assertTrue((extra.isEmpty() || extra.is(sawdust.getItem())) && extra.getCount() >= carried && extra.getCount() <= carried + 1,
                                "Mekanism sawdust must occupy its own output and preserve the carried stack");
                    }
                }
                System.out.println("MKE_PHASE7_FACTORY paid_ticks=" + paid + " remaining_budget_j=" + budget + " main_created=" + (9 * count) + " machine=" + base);
                test.succeed();
            });
        });
    }

    private static void assertInfusion(GameTestHelper test, TileEntityFactory<?> factory) {
        var stored = ((TileEntityMetallurgicInfuserFactory) factory).getInfusionTank().getStack();
        test.assertTrue(stored.getType() == MekanismInfuseTypes.CARBON.get() && stored.getAmount() == 90,
                "The factory must keep the original shared infusion type and amount during upgrades");
    }

    private static void assertSawingCarry(GameTestHelper test, TileEntityFactory<?> factory, Item output, ItemStack sawdust) {
        var slots = factory.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
        test.assertTrue(ItemStack.matches(slots.get(0).getStack(), new ItemStack(output, 2))
                        && ItemStack.matches(slots.get(1).getStack(), sawdust),
                "The first MEK sawing line must retain both items separately at " + factory.getBlockState());
    }

    private static void assertParts(GameTestHelper test, TileEntityFactory<?> factory, String stage, net.minecraft.nbt.CompoundTag snapshot,
                                    mekanism.api.math.FloatingLong rate, boolean advancedParts) {
        var parts = MachineParts.get(factory);
        test.assertTrue(parts != null && parts.storageMultiplier() == (advancedParts ? 51 : 12)
                        && parts.serializeNBT().equals(snapshot) && factory.getEnergyContainer().getEnergyPerTick().equals(rate),
                "All installed parts and the energy rate must carry over at " + stage + " in " + factory.getBlockState()
                        + ": " + (parts == null ? "no attachment" : parts.serializeNBT() + " x" + parts.storageMultiplier()));
    }
}
