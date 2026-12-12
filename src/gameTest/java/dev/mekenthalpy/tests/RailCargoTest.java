package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.rail.RailCargoMenu;
import dev.mekenthalpy.rail.RailDockBlock;
import dev.mekenthalpy.rail.RailDockTile;
import dev.mekenthalpy.rail.RailMinecart;
import dev.mekenthalpy.rail.RailTransport;
import dev.mekenthalpy.rail.RailTransport.Cart;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class RailCargoTest {
    @GameTest(template = "phase2", batch = "railIntegralTiers")
    public static void bothCartFamiliesKeepNamedTiersChargedCargoAndHoldingThroughPlacementAndDrop(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var holding = HoldingTest.enchantment(test);
        var tiers = List.of(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack(), EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack(),
                EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack(), EnthalpyItems.ATOMIC_INTEGRAL_COMPONENT.toStack(),
                EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack());
        try {
            for (int i = 0; i < tiers.size(); i++) {
                tiers.get(i).set(DataComponents.CUSTOM_NAME, Component.literal("Rail integral " + (i + 1)));
            }
            var potion = PotionFluid.dose(new PotionContents(Potions.SWIFTNESS), 30_000);
            for (var kind : List.of(Cart.ENERGY, Cart.FLUID)) {
                boolean electric = kind == Cart.ENERGY;
                var pos = test.absolutePos(new BlockPos(electric ? 0 : 4, 2, 0));
                var item = new ItemStack(kind.item());
                item.enchant(holding, 2);
                if (electric) {
                    chargeBuffer(item.getCapability(Capabilities.EnergyStorage.ITEM), 490_000);
                } else {
                    test.assertTrue(item.getCapability(Capabilities.FluidHandler.ITEM).fill(potion, FluidAction.EXECUTE) == 30_000,
                            "Prepare the actual held tank with a component-bearing liquid");
                }
                var cart = place(test, player, pos, item);
                for (int i = 0; i < tiers.size(); i++) {
                    fit(test, player, cart, tiers.get(i));
                    var menu = open(test, player, cart);
                    test.assertTrue(ItemStack.matches(menu.integral(), tiers.get(i))
                                    && (i == 0 || player.getInventory().contains(tiers.get(i - 1)))
                                    && menu.capacity() == (electric ? 500_000 : 32_000) * (i + 2) * 2,
                            "Every upgrade must keep and display the exact component, Holding and the prior receipt");
                    test.assertTrue(electric ? menu.storedEnergy() == 490_000 && cart.energy().extractEnergy(80_000, true) == 2_000 * (i + 2)
                                    : FluidStack.matches(cart.tank().getFluid(), potion),
                            "The profile must keep all existing energy or typed liquid");
                    player.closeContainer();
                }
                var augment = electric ? EnthalpyItems.HIGH_FLUX_ENERGY_COIL_AUGMENT.toStack() : EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack();
                augment.set(DataComponents.CUSTOM_NAME, Component.literal(electric ? "Rail coil" : "Rail tank augment"));
                fit(test, player, cart, augment);
                int cargo = electric ? 7_000_000 : 420_000;
                int capacity = electric ? 12_000_000 : 576_000;
                if (electric) {
                    chargeBuffer(cart.energy(), cargo - 490_000);
                } else {
                    test.assertTrue(cart.tank().fill(potion.copyWithAmount(cargo - 30_000), FluidAction.EXECUTE) == cargo - 30_000,
                            "The liquid augment expands the tank beyond the high tier's own capacity");
                }
                var saved = cart.saveWithoutId(new CompoundTag());
                cart.discard();
                var restored = kind.type().create(level);
                restored.load(saved);
                test.assertTrue(level.addFreshEntity(restored), "Read the actual vehicle save back into the level");
                var menu = open(test, player, restored);
                test.assertTrue(menu.capacity() == capacity && ItemStack.matches(menu.integral(), tiers.getLast()) && ItemStack.matches(menu.augment(), augment),
                        "Entity save must retain both named parts and the combined capacity limit");
                menu.clickMenuButton(player, RailCargoMenu.REMOVE_INTEGRAL);
                menu.clickMenuButton(player, RailCargoMenu.REMOVE_AUGMENT);
                test.assertTrue(ItemStack.matches(menu.integral(), tiers.getLast()) && ItemStack.matches(menu.augment(), augment),
                        "Neither part may be withdrawn while cargo relies on its capacity");
                restored.destroy(kind.item());
                player.closeContainer();
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), drop -> drop.getItem().is(kind.item()));
                test.assertTrue(drops.size() == 1, "Dismantling must emit one physical cart");
                var serialized = InnovationEquipmentTest.reload(test, drops.getFirst().getItem());
                drops.getFirst().discard();
                test.assertTrue(ItemStack.matches(kind.item().integralPart(serialized), tiers.getLast()) && serialized.isEnchanted(),
                        "The held item must retain the exact named component and enchantment");
                var placed = place(test, player, pos, serialized);
                test.assertTrue(electric ? placed.energy().getEnergyStored() == cargo && placed.energy().extractEnergy(100_000, true) == 72_000
                                : FluidStack.matches(placed.tank().getFluid(), potion.copyWithAmount(cargo)),
                        "Re-deployment must preserve the full raw charge or the exact liquid identity and amount");
            }
            LogUtils.getLogger().info("MKE_RAIL_INTEGRAL_QA: ten tier changes and both combined post-drop cargo states verified");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "railIntegralTiers")
    public static void legacyCartReadsOldHardeningAndReturnsTheActualNamedPartAfterDischarge(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var position = test.absolutePos(new BlockPos(0, 2, 0));
            var cart = place(test, player, position, new ItemStack(Cart.ENERGY.item()));
            var legacy = cart.saveWithoutId(new CompoundTag());
            legacy.putBoolean("rail_hardened", true);
            legacy.putInt("rail_energy", 990_000);
            cart.discard();
            var restored = Cart.ENERGY.type().create(level);
            restored.load(legacy);
            level.addFreshEntity(restored);
            var before = open(test, player, restored);
            test.assertTrue(before.capacity() == 1_000_000 && before.storedEnergy() == 990_000
                            && before.integral().is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()),
                    "Read the old entity boolean and retain the 990,000 FE that it originally allowed");
            player.closeContainer();
            var part = EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack();
            part.set(DataComponents.CUSTOM_NAME, Component.literal("Identified resonant"));
            fit(test, player, restored, part);
            var menu = open(test, player, restored);
            test.assertTrue(player.getInventory().contains(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                            && menu.capacity() == 2_000_000 && menu.storedEnergy() == 990_000 && ItemStack.matches(menu.integral(), part),
                    "Return the legacy hardened part while retaining all the cargo");
            menu.clickMenuButton(player, RailCargoMenu.REMOVE_INTEGRAL);
            test.assertTrue(ItemStack.matches(menu.integral(), part) && menu.storedEnergy() == 990_000,
                    "The actual cargo menu must reject the overfilled downgrade");
            int discharged = 0;
            while (discharged < 490_000) {
                int moved = restored.energy().extractEnergy(Math.min(8_000, 490_000 - discharged), false);
                test.assertTrue(moved > 0, "The placed cart must allow discharge at its new rate");
                discharged += moved;
            }
            menu.clickMenuButton(player, RailCargoMenu.REMOVE_INTEGRAL);
            test.assertTrue(menu.integral().isEmpty() && menu.storedEnergy() == 500_000 && menu.capacity() == 500_000
                            && player.getInventory().contains(part),
                    "The actual button must return the named part after safe discharge, retaining exact base charge");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "railIntegralStation", timeoutTicks = 38)
    public static void theStationKeepsItsOwnRateWhileTheHighTierCartTransfersCargo(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var energyPos = test.absolutePos(new BlockPos(0, 2, 0));
            var fluidPos = energyPos.east(5);
            var energy = place(test, player, energyPos, new ItemStack(Cart.ENERGY.item()));
            fit(test, player, energy, EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack());
            chargeBuffer(energy.energy(), 2_990_000);
            var fluid = place(test, player, fluidPos, new ItemStack(Cart.FLUID.item()));
            fit(test, player, fluid, EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack());

            var container = InnovationItems.RESERVOIR.toStack();
            container.getCapability(Capabilities.FluidHandler.ITEM).fill(new FluidStack(Fluids.WATER, 6_000), FluidAction.EXECUTE);
            var menu = open(test, player, fluid);
            fillSlot(test, player, menu, 0, container);
            fluid.tick();
            test.assertTrue(fluid.tank().getFluidAmount() == 3_000 && menu.getSlot(0).getItem().getCapability(Capabilities.FluidHandler.ITEM)
                            .getFluidInTank(0).getAmount() == 3_000,
                    "The actual onboard reservoir transfer must use the top tier 3,000 mB budget");
            menu.clicked(0, 0, ClickType.PICKUP, player);
            player.closeContainer();
            fluid.tank().fill(new FluidStack(Fluids.WATER, 187_000), FluidAction.EXECUTE);

            var energyDock = dock(test, energyPos.below());
            var fluidDock = dock(test, fluidPos.below());
            chargeBuffer(energyDock.energy(), 12_000);
            fluidDock.tank().fill(new FluidStack(Fluids.WATER, 4_000), FluidAction.EXECUTE);
            test.runAfterDelay(1, () -> test.assertTrue(energy.energy().getEnergyStored() <= 2_994_000 && fluid.tank().getFluidAmount() <= 191_000,
                    "One station tick cannot exceed its physical 4,000 FE / 1,000 mB rating"));
            test.runAfterDelay(7, () -> {
                test.assertTrue(energy.energy().getEnergyStored() == 3_000_000 && energyDock.energy().getEnergyStored() == 2_000
                                && fluid.tank().getFluidAmount() == 192_000 && fluidDock.tank().getFluidAmount() == 2_000,
                        "The stations must pause at the new exact cargo limits and retain the untransferred supply");
                for (var dock : List.of(energyDock, fluidDock)) {
                    level.setBlockAndUpdate(dock.getBlockPos(), dock.getBlockState().setValue(RailDockBlock.UNLOAD, true));
                }
                test.runAfterDelay(5, () -> {
                    test.assertTrue(energy.energy().getEnergyStored() < 3_000_000
                                    && energy.energy().getEnergyStored() + energyDock.energy().getEnergyStored() == 3_002_000
                                    && fluid.tank().getFluidAmount() < 192_000 && fluid.tank().getFluidAmount() + fluidDock.tank().getFluidAmount() == 194_000,
                            "Reversing the stations must transfer back and preserve both real totals");
                    LogUtils.getLogger().info("MKE_RAIL_INTEGRAL_QA: both dock budgets and reversible cargo totals verified");
                    test.succeed();
                });
            });
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "railCargo", timeoutTicks = 34)
    public static void energyCargoPortsCoilAndEquipmentSurviveDismantlingAndPlacement(GameTestHelper test) {
        var level = test.getLevel();
        var position = test.absolutePos(new BlockPos(0, 1, 0));
        var player = InnovationEquipmentTest.player(test);
        var benchPos = position.east(2);
        level.setBlockAndUpdate(benchPos, WorkbenchBlocks.Variant.TINKER.block().defaultBlockState());
        var bench = (WorkbenchTile) level.getBlockEntity(benchPos);
        var staged = bench.getInventorySlots(null);
        bench.toggleMode();
        staged.getFirst().setStack(new ItemStack(Cart.ENERGY.item()));
        staged.getLast().setStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        test.assertTrue(bench.attachPart(player, -1) == InstallResult.INSTALLED, "Harden the vehicle item in the workbench");
        var coil = EnthalpyItems.HIGH_FLUX_ENERGY_COIL_AUGMENT.toStack();
        coil.set(DataComponents.CUSTOM_NAME, Component.literal("Certified rail coil"));
        staged.getLast().setStack(coil);
        test.assertTrue(bench.attachPart(player, 0) == InstallResult.INSTALLED && staged.getLast().isEmpty(), "Install a real named coil in the workbench");
        var cartItem = staged.getFirst().getStack();
        var energy = cartItem.getCapability(Capabilities.EnergyStorage.ITEM);
        test.assertTrue(energy != null && energy.getMaxEnergyStored() == 2_000_000
                        && energy.receiveEnergy(80_000, true) == 24_000, "The inventory item must respect capacity and transfer settings");
        for (int i = 0; i < 45; i++) {
            energy.receiveEnergy(24_000, false);
        }
        staged.getFirst().setEmpty();
        var cart = place(test, player, position, cartItem);
        var menu = open(test, player, cart);
        test.assertTrue(menu.energyCart() && menu.capacity() == 2_000_000 && menu.storedEnergy() == 1_080_000
                        && ItemStack.matches(menu.augment(), coil) && cart.energy().extractEnergy(80_000, true) == 24_000,
                "Placement must transfer the original named part and its actual rates to the vehicle and menu");
        var input = InnovationItems.CAPACITOR.toStack();
        for (int i = 0; i < 20; i++) {
            input.getCapability(Capabilities.EnergyStorage.ITEM).receiveEnergy(2_000, false);
        }
        fillSlot(test, player, menu, 0, input);
        fillSlot(test, player, menu, 1, InnovationItems.CAPACITOR.toStack());
        test.runAfterDelay(8, () -> {
            try {
                int donor = charge(menu, 0);
                int receiver = charge(menu, 1);
                test.assertTrue(receiver > 0 && donor + receiver == 40_000 && menu.storedEnergy() == 1_080_000,
                        "Both real onboard slots must debit and credit the shared cart buffer without loss");
                menu.clickMenuButton(player, RailCargoMenu.REMOVE_AUGMENT);
                test.assertTrue(ItemStack.matches(menu.augment(), coil), "The onboard menu must block removal above hardened capacity");
                cart.destroy(Cart.ENERGY.item());
                menu.clicked(0, 0, ClickType.PICKUP, player);
                test.assertTrue(menu.getCarried().isEmpty() && !menu.stillValid(player), "A stale open menu cannot take equipment after the cart drops");
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(position).inflate(2));
                test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(Cart.ENERGY.item()), "Dismantling must drop one vehicle containing its equipment");
                var serialized = InnovationEquipmentTest.reload(test, drops.getFirst().getItem());
                drops.getFirst().discard();
                player.closeContainer();
                var restored = place(test, player, position, serialized);
                var restoredMenu = open(test, player, restored);
                test.assertTrue(charge(restoredMenu, 0) == donor && charge(restoredMenu, 1) == receiver
                                && restoredMenu.storedEnergy() == 1_080_000 && ItemStack.matches(restoredMenu.augment(), coil),
                        "The item serialization route must retain both slots, original part and full buffer");
                for (int i = 0; i < 4; i++) {
                    restored.energy().extractEnergy(20_000, false);
                }
                restoredMenu.clickMenuButton(player, RailCargoMenu.REMOVE_AUGMENT);
                long recovered = player.getInventory().items.stream().filter(stack -> ItemStack.matches(stack, coil)).count();
                test.assertTrue(recovered == 1 && restoredMenu.augment().isEmpty() && restoredMenu.capacity() == 1_000_000
                                && restoredMenu.storedEnergy() == 1_000_000,
                        "After draining excess, recovery must return the exact part once and keep the entire remaining buffer");
                test.succeed();
            } finally {
                player.closeContainer();
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    @GameTest(template = "phase2", batch = "railCargo", timeoutTicks = 26)
    public static void fluidCartRejectsMixedCargoAndPersistsTheLiveInstalledPartAndBuckets(GameTestHelper test) {
        var level = test.getLevel();
        var position = test.absolutePos(new BlockPos(0, 1, 0));
        var player = InnovationEquipmentTest.player(test);
        var cart = place(test, player, position, new ItemStack(Cart.FLUID.item()));
        var augment = EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack();
        augment.set(DataComponents.CUSTOM_NAME, Component.literal("Calibrated tank"));
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        cart.interact(player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, augment.copy());
        cart.interact(player, InteractionHand.MAIN_HAND);
        test.assertTrue(player.getMainHandItem().isEmpty() && cart.tank().getCapacity() == 96_000, "Install the data-driven augment directly on the loaded cart");
        player.setShiftKeyDown(false);
        test.assertTrue(cart.tank().fill(new FluidStack(Fluids.WATER, 69_000), FluidAction.EXECUTE) == 69_000, "Supply the augmented tank with water");
        var menu = open(test, player, cart);
        fillSlot(test, player, menu, 0, new ItemStack(Items.LAVA_BUCKET));
        fillSlot(test, player, menu, 1, new ItemStack(Items.BUCKET));
        test.runAfterDelay(5, () -> {
            try {
                test.assertTrue(menu.getSlot(0).getItem().is(Items.LAVA_BUCKET) && menu.getSlot(1).getItem().is(Items.WATER_BUCKET)
                                && cart.tank().getFluid().is(Fluids.WATER) && cart.tank().getFluidAmount() == 68_000,
                        "The cart must reject mixed fluids and fill exactly one real water bucket");
                var saved = cart.saveWithoutId(new CompoundTag());
                cart.discard();
                var restored = Cart.FLUID.type().create(level);
                restored.load(saved);
                level.addFreshEntity(restored);
                player.closeContainer();
                var revived = open(test, player, restored);
                test.assertTrue(revived.capacity() == 96_000 && ItemStack.matches(revived.augment(), augment)
                                && revived.getSlot(0).getItem().is(Items.LAVA_BUCKET) && revived.getSlot(1).getItem().is(Items.WATER_BUCKET)
                                && restored.tank().getFluidAmount() == 68_000, "Read back both cargo slots, exact fluid and the actual part from the entity NBT");
                revived.clickMenuButton(player, RailCargoMenu.REMOVE_AUGMENT);
                test.assertTrue(!revived.augment().isEmpty(), "The augmented tank must retain its part while above the fallback capacity");
                test.assertTrue(restored.tank().drain(4_000, FluidAction.EXECUTE).getAmount() == 4_000, "Withdraw exactly the stored excess");
                revived.clickMenuButton(player, RailCargoMenu.REMOVE_AUGMENT);
                test.assertTrue(revived.augment().isEmpty() && revived.capacity() == 64_000 && restored.tank().getFluidAmount() == 64_000,
                        "The actual menu must return the part without discarding any fluid after the excess is withdrawn");
                test.succeed();
            } finally {
                player.closeContainer();
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    private static RailMinecart place(GameTestHelper test, ServerPlayer player, BlockPos pos, ItemStack item) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.RAIL.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        test.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))).consumesAction(), "Place the actual vehicle item on rail");
        return level.getEntitiesOfClass(RailMinecart.class, new AABB(pos).inflate(1)).getFirst();
    }

    private static void fit(GameTestHelper test, ServerPlayer player, RailMinecart cart, ItemStack part) {
        var offered = part.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, offered);
        player.setShiftKeyDown(true);
        test.assertTrue(cart.interact(player, InteractionHand.MAIN_HAND).consumesAction() && offered.isEmpty(),
                "Fit the real part to the placed cart and consume exactly one");
        player.setShiftKeyDown(false);
    }

    private static void chargeBuffer(IEnergyStorage storage, int amount) {
        for (int remaining = amount; remaining > 0; ) {
            int added = storage.receiveEnergy(remaining, false);
            if (added == 0) {
                throw new IllegalStateException("The prepared charge cannot fit into its cart or station");
            }
            remaining -= added;
        }
    }

    private static RailDockTile dock(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, RailTransport.DOCK.get().defaultBlockState());
        return (RailDockTile) level.getBlockEntity(pos);
    }

    private static RailCargoMenu open(GameTestHelper test, ServerPlayer player, RailMinecart cart) {
        var hand = player.getMainHandItem().isEmpty() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        test.assertTrue(player.getItemInHand(hand).isEmpty() && cart.interact(player, hand).consumesAction()
                        && player.containerMenu instanceof RailCargoMenu,
                "Use the actual empty-hand vehicle menu entry");
        return (RailCargoMenu) player.containerMenu;
    }

    private static void fillSlot(GameTestHelper test, ServerPlayer player, RailCargoMenu menu, int slot, ItemStack item) {
        menu.setCarried(item);
        menu.clicked(slot, 0, ClickType.PICKUP, player);
        test.assertTrue(menu.getCarried().isEmpty() && !menu.getSlot(slot).getItem().isEmpty(), "Use the actual menu slot exactly once");
    }

    private static int charge(RailCargoMenu menu, int slot) {
        return menu.getSlot(slot).getItem().getCapability(Capabilities.EnergyStorage.ITEM).getEnergyStored();
    }
}
