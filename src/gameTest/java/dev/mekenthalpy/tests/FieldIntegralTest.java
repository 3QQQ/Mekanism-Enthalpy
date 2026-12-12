package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.FieldEquipmentItem;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.innovation.PotionEquipmentItem;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import java.util.List;
import mekanism.api.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FieldIntegralTest {
    private static final BlockPos BENCH = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", batch = "fieldIntegralTiers")
    public static void allSevenFieldToolsAcceptTheFiveProfilesAndReturnTheirPreviousParts(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        try {
            var cases = List.of(new Tool(InnovationItems.DRILL.toStack(), 50_000, 2_000),
                    new Tool(InnovationItems.SAW.toStack(), 50_000, 2_000),
                    new Tool(InnovationItems.CAPACITOR.toStack(), 500_000, 2_000),
                    new Tool(InnovationItems.MAGNET.toStack(), 50_000, 2_000),
                    new Tool(InnovationItems.RESERVOIR.toStack(), 32_000, 0),
                    new Tool(InnovationItems.INFUSER.toStack(), 50_000, 2_000),
                    new Tool(InnovationItems.QUIVER.toStack(), 50_000, 2_000));
            var tiers = List.of(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack(), EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack(),
                    EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack(), EnthalpyItems.ATOMIC_INTEGRAL_COMPONENT.toStack(),
                    EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack());
            for (int i = 0; i < tiers.size(); i++) {
                tiers.get(i).set(DataComponents.CUSTOM_NAME, Component.literal("Field integral " + (i + 1)));
            }

            for (var tool : cases) {
                var equipment = tool.stack();
                var item = (FieldEquipmentItem) equipment.getItem();
                if (tool.baseRate() == 0) {
                    test.assertTrue(equipment.getCapability(Capabilities.FluidHandler.ITEM)
                                    .fill(new FluidStack(Fluids.WATER, 10_000), FluidAction.EXECUTE) == 10_000,
                            "Seed the actual reservoir with stored fluid");
                } else {
                    InnovationEquipmentTest.fill(equipment, 1_000);
                }
                for (int i = 0; i < tiers.size(); i++) {
                    var part = tiers.get(i);
                    fitInHands(test, player, equipment, part);
                    test.assertTrue(ItemStack.matches(item.integralPart(equipment), part)
                                    && (i == 0 || player.getInventory().contains(tiers.get(i - 1))),
                            "Each upgrade must retain the exact name and identity and return the previous component");
                    int capacity = tool.baseCapacity() * (i + 2);
                    if (tool.baseRate() == 0) {
                        var tank = equipment.getCapability(Capabilities.FluidHandler.ITEM);
                        test.assertTrue(tank.getTankCapacity(0) == capacity && FluidStack.matches(tank.getFluidInTank(0), new FluidStack(Fluids.WATER, 10_000)),
                                "The selected profile must expand the held reservoir and retain the full contents");
                    } else {
                        var energy = equipment.getCapability(Capabilities.EnergyStorage.ITEM);
                        int limit = tool.baseRate() * (i + 2) / 2;
                        test.assertTrue(energy.getMaxEnergyStored() == capacity && energy.getEnergyStored() == 1_000
                                        && energy.receiveEnergy(20_000, true) == limit && energy.getEnergyStored() == 1_000,
                                "A held tool must apply the configured capacity and rate without writing on a probe");
                    }
                }
                var reloaded = InnovationEquipmentTest.reload(test, equipment);
                test.assertTrue(ItemStack.matches(equipment, reloaded), "The whole stack with the named profile must round trip");
                player.setItemInHand(InteractionHand.MAIN_HAND, reloaded);
                player.setItemInHand(InteractionHand.OFF_HAND, tiers.getFirst().copy());
                player.setShiftKeyDown(true);
                test.assertTrue(!item.use(test.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                                && ItemStack.matches(reloaded, equipment) && ItemStack.matches(player.getOffhandItem(), tiers.getFirst()),
                        "A lower tier must not consume the proposed part or mutate another setting on the tool");
            }
            LogUtils.getLogger().info("MKE_FIELD_INTEGRAL_QA: all 35 tier installations preserved inventory and original parts");
            test.succeed();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "fieldIntegralTiers")
    public static void theWorkbenchMigratesLegacyEnergyAndRefusesLossWhenDetachingBothParts(GameTestHelper test) {
        test.setBlock(BENCH, WorkbenchBlocks.Variant.TINKER.block());
        WorkbenchTile bench = test.getBlockEntity(BENCH);
        var player = InnovationEquipmentTest.player(test);
        var menu = new WorkbenchMenu(1, player.getInventory(), bench);
        player.setPos(Vec3.atBottomCenterOf(bench.getBlockPos().south()));
        player.containerMenu = menu;
        try {
            test.assertTrue(menu.clickMenuButton(player, WorkbenchMenu.MODE), "Use the normal workbench assembly mode");
            var working = bench.getInventorySlots(null).getFirst();
            var staging = bench.getInventorySlots(null).getLast();
            var legacy = InnovationItems.CAPACITOR.toStack();
            InnovationItems.CAPACITOR.get().setHardened(legacy, true);
            InnovationEquipmentTest.fill(legacy, 900_000);
            working.setStack(InnovationEquipmentTest.reload(test, legacy));
            var named = EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack();
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Original antimatter"));
            staging.setStack(named.copy());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT);
            test.assertTrue(staging.isEmpty() && ItemStack.matches(bench.installedPart(-1), named)
                            && player.getInventory().contains(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()),
                    "Exchange the saved legacy hardening for the real named component");

            staging.setStack(EnthalpyItems.HIGH_FLUX_ENERGY_COIL_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            var upgraded = working.getStack();
            var energy = upgraded.getCapability(Capabilities.EnergyStorage.ITEM);
            test.assertTrue(energy.getEnergyStored() == 900_000 && energy.getMaxEnergyStored() == 6_000_000
                            && energy.receiveEnergy(50_000, true) == 36_000 && energy.extractEnergy(50_000, true) == 36_000,
                    "The high flux coil stacks with the new integral's energy capacity and transfer speed");
            var enchanted = upgraded.copy();
            enchanted.enchant(HoldingTest.enchantment(test), 4);
            test.assertTrue(enchanted.getCapability(Capabilities.EnergyStorage.ITEM).getMaxEnergyStored() == 18_000_000,
                    "Holding must triple the energy capacity already supplied by the integral and coil");
            InnovationEquipmentTest.fill(enchanted, 9_000_000);
            test.assertTrue(InnovationEquipmentTest.energy(InnovationEquipmentTest.reload(test, enchanted)) == 9_900_000,
                    "Energy above the former eight-million storage limit must survive item serialization");
            InnovationEquipmentTest.fill(upgraded, 2_300_000);
            working.setStack(InnovationEquipmentTest.reload(test, upgraded));
            upgraded = working.getStack();
            energy = upgraded.getCapability(Capabilities.EnergyStorage.ITEM);
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            test.assertTrue(staging.isEmpty() && energy.getEnergyStored() == 3_200_000 && !bench.installedPart(0).isEmpty(),
                    "Withdrawing a coil cannot make 3.2 million FE overflow the remaining 3 million FE capacity");
            drain(energy, 200_000);
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            test.assertTrue(staging.getStack().is(EnthalpyItems.HIGH_FLUX_ENERGY_COIL_AUGMENT.get()) && energy.getMaxEnergyStored() == 3_000_000,
                    "Once the contents fit, return the coil and preserve the full remaining energy");
            staging.setEmpty();
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_COMPONENT);
            test.assertTrue(staging.isEmpty() && energy.getEnergyStored() == 3_000_000, "Removing the integral must also respect the base buffer");
            drain(energy, 2_500_000);
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_COMPONENT);
            test.assertTrue(ItemStack.matches(staging.getStack(), named) && energy.getEnergyStored() == 500_000 && energy.getMaxEnergyStored() == 500_000,
                    "Return the exact integral with all energy that fits the original portable device");
            test.succeed();
        } finally {
            player.closeContainer();
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "fieldIntegralTiers")
    public static void highTierPotionAndAmmunitionContentsRoundTripWithoutTruncation(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        try {
            var part = EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack();
            var dose = PotionFluid.dose(new PotionContents(Potions.SWIFTNESS), PotionFluid.BOTTLE);
            for (var device : List.of(InnovationItems.INFUSER.toStack(), InnovationItems.QUIVER.toStack())) {
                fitInHands(test, player, device, part);
                var item = (PotionEquipmentItem) device.getItem();
                for (int bottle = 0; bottle < 96; bottle++) {
                    test.assertTrue(item.fillPotion(device, dose, Action.EXECUTE) == PotionFluid.BOTTLE,
                            "The actual potion interface must allow each of 96 bottles with the top integral");
                }
                var reloaded = InnovationEquipmentTest.reload(test, device);
                test.assertTrue(ItemStack.matches(device, reloaded) && item.fillPotion(reloaded, dose, Action.SIMULATE) == 0
                                && !item.canRemoveHardening(reloaded),
                        "The saved potion, charges and grade must read back and protect the full liquid contents");
            }

            var quiver = InnovationItems.QUIVER.toStack();
            fitInHands(test, player, quiver, part);
            var item = InnovationItems.QUIVER.get();
            player.setShiftKeyDown(false);
            int accepted = 0;
            for (int i = 0; i < 8; i++) {
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 64));
                item.use(test.getLevel(), player, InteractionHand.MAIN_HAND);
                accepted += 64 - player.getOffhandItem().getCount();
            }
            var reloaded = InnovationEquipmentTest.reload(test, quiver);
            test.assertTrue(accepted == 480 && ItemStack.matches(quiver, reloaded) && !item.canRemoveHardening(reloaded),
                    "The actual arrow intake and disk codec must preserve all 480 arrows at the top tier");
            player.setItemInHand(InteractionHand.MAIN_HAND, reloaded);
            int returned = 0;
            for (int i = 0; i < 8; i++) {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                item.use(test.getLevel(), player, InteractionHand.MAIN_HAND);
                returned += player.getOffhandItem().getCount();
            }
            test.assertTrue(returned == accepted && item.canRemoveHardening(reloaded), "The stored arrows must be withdrawable exactly once");
            test.succeed();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static void fitInHands(GameTestHelper test, ServerPlayer player, ItemStack device, ItemStack part) {
        player.setItemInHand(InteractionHand.MAIN_HAND, device);
        player.setItemInHand(InteractionHand.OFF_HAND, part.copy());
        player.setShiftKeyDown(true);
        test.assertTrue(device.getItem().use(test.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                        && player.getOffhandItem().isEmpty(), "Fit a real integral in hand and spend exactly the supplied component");
    }

    private static void drain(IEnergyStorage energy, int amount) {
        for (int remaining = amount; remaining > 0; ) {
            int moved = energy.extractEnergy(remaining, false);
            if (moved == 0) {
                throw new IllegalStateException("Fixture charge could not be drained");
            }
            remaining -= moved;
        }
    }

    private record Tool(ItemStack stack, int baseCapacity, int baseRate) {
    }
}
