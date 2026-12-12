package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.rail.RailMinecart;
import dev.mekenthalpy.rail.RailTransport;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.IMekanismChemicalHandler;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.fluid.IMekanismFluidHandler;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.registries.MekanismItems;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class HoldingTest {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", batch = "holdingNativeMenus")
    public static void enchantmentTableAndAnvilApplyHoldingAndCoilsComposeWithIt(GameTestHelper test) {
        var level = test.getLevel();
        var holding = enchantment(test);
        var player = InnovationEquipmentTest.player(test);
        try {
            player.giveExperienceLevels(35);
            test.setBlock(CENTER, Blocks.ENCHANTING_TABLE);
            var menu = new EnchantmentMenu(41, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(CENTER)));
            player.containerMenu = menu;
            menu.getSlot(0).set(InnovationItems.CAPACITOR.toStack());
            menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
            int available = -1;
            for (int slot = 0; slot < menu.costs.length; slot++) {
                if (menu.levelClue[slot] > 0 && menu.costs[slot] > 0 && menu.enchantClue[slot] >= 0) {
                    available = slot;
                    break;
                }
            }
            test.assertTrue(available >= 0 && menu.clickMenuButton(player, available)
                            && EnchantmentHelper.getItemEnchantmentLevel(holding, menu.getSlot(0).getItem()) > 0,
                    "Using the actual enchanting table must apply a valid Holding level to the capacitor");
            player.closeContainer();

            test.setBlock(CENTER, Blocks.ANVIL);
            var anvil = new AnvilMenu(42, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(CENTER)));
            player.containerMenu = anvil;
            var capacitor = InnovationItems.CAPACITOR.toStack();
            InnovationItems.CAPACITOR.get().setHardened(capacitor, true);
            test.assertTrue(MachineUpgrades.installEquipmentAugment(level, capacitor, 0, EnthalpyItems.HIGH_FLUX_ENERGY_COIL_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED, "Use the real high-flux coil");
            anvil.getSlot(0).set(capacitor);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
            var fitted = anvil.getSlot(2).getItem().copy();
            test.assertTrue(!fitted.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, fitted) == 4,
                    "The actual anvil must create the maximum-level enchanted equipment");
            var storage = fitted.getCapability(Capabilities.EnergyStorage.ITEM);
            test.assertTrue(storage.getMaxEnergyStored() == 6_000_000 && storage.getEnergyStored() == 0
                            && storage.receiveEnergy(40_000, true) == 12_000 && storage.getEnergyStored() == 0,
                    "Holding IV must triple the coil-adjusted capacity without charging the item or changing the rate");
            test.assertTrue(!holding.value().canEnchant(new ItemStack(Items.CHEST)),
                    "The vanilla chest has no compatible capacity implementation");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "holdingNativeMenus")
    public static void nativeGearEnchantsAndUsesItsActualStorageCapacities(GameTestHelper test) {
        var level = test.getLevel();
        var holding = enchantment(test);
        var protection = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.PROTECTION);
        var player = InnovationEquipmentTest.player(test);
        try {
            player.giveExperienceLevels(40);
            test.setBlock(CENTER, Blocks.ANVIL);
            var anvil = new AnvilMenu(44, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(CENTER)));
            player.containerMenu = anvil;
            var gear = BuiltInRegistries.ITEM.getTag(Holding.NATIVE_EQUIPMENT).orElseThrow();
            test.assertTrue(gear.size() == 19, "All nineteen native portable items must be registered in the Holding tag");
            for (var entry : gear) {
                var input = new ItemStack(entry.value());
                String name = BuiltInRegistries.ITEM.getKey(entry.value()).toString();
                test.assertTrue(input.isEnchantable() && input.getEnchantmentValue() > 0 && input.isPrimaryItemFor(holding),
                        "The enchanting table must allow Holding on " + name);
                anvil.getSlot(0).set(input);
                anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
                var result = anvil.getSlot(2).getItem().copy();
                test.assertTrue(!result.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4,
                        "The vanilla anvil must apply Holding IV to " + name);
                boolean checked = false;
                var energy = StorageUtils.getEnergyContainer(input, 0);
                if (energy != null) {
                    var expanded = StorageUtils.getEnergyContainer(result, 0);
                    test.assertTrue(expanded.getMaxEnergy() == 3 * energy.getMaxEnergy(), "Actual stored energy capacity must triple: " + name);
                    checked = true;
                }
                var chemical = input.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.item());
                if (chemical != null) {
                    var expanded = result.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.item());
                    test.assertTrue(expanded.getChemicalTankCapacity(0) == 3 * chemical.getChemicalTankCapacity(0),
                            "Actual chemical capacity must triple: " + name);
                    checked = true;
                }
                var fluid = input.getCapability(Capabilities.FluidHandler.ITEM);
                if (fluid != null) {
                    var expanded = result.getCapability(Capabilities.FluidHandler.ITEM);
                    test.assertTrue(expanded.getTankCapacity(0) == 3 * fluid.getTankCapacity(0), "Actual fluid capacity must triple: " + name);
                    checked = true;
                }
                test.assertTrue(checked, "A supported item must expose a real capacity: " + name);
            }
            test.assertTrue(!MekanismItems.MEKASUIT_HELMET.asStack().supportsEnchantment(protection),
                    "Expanding a MekaSuit's battery must not unlock vanilla protective enchantments");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "holdingNativeMenus")
    public static void removingHoldingKeepsExcessNativeEnergyGasAndFluidAccessible(GameTestHelper test) {
        var level = test.getLevel();
        var holding = enchantment(test);
        var player = InnovationEquipmentTest.player(test);
        try {
            test.setBlock(CENTER, Blocks.GRINDSTONE);
            var tablet = MekanismItems.ENERGY_TABLET.asStack();
            long baseEnergy = StorageUtils.getEnergyContainer(tablet, 0).getMaxEnergy();
            tablet.enchant(holding, 4);
            StorageUtils.getEnergyContainer(tablet, 0).setEnergy(2 * baseEnergy);
            var battery = StorageUtils.getEnergyContainer(disenchant(test, player, tablet), 0);
            test.assertTrue(battery.getMaxEnergy() == baseEnergy && battery.getEnergy() == 2 * baseEnergy
                            && battery.insert(1, Action.SIMULATE, AutomationType.MANUAL) == 1
                            && battery.extract(1, Action.EXECUTE, AutomationType.MANUAL) == 1
                            && battery.getEnergy() == 2 * baseEnergy - 1,
                    "A plain tablet must retain its entire previous charge and discharge above its limit");

            var jetpack = MekanismItems.JETPACK.asStack();
            long baseGas = chemicalTank(jetpack).getCapacity();
            jetpack.enchant(holding, 4);
            var gas = chemicalTank(jetpack);
            var hydrogen = MekanismChemicals.HYDROGEN.asStack(2 * baseGas);
            test.assertTrue(gas.insert(MekanismChemicals.OXYGEN.asStack(1), Action.SIMULATE, AutomationType.MANUAL).getAmount() == 1
                            && gas.insert(hydrogen, Action.EXECUTE, AutomationType.MANUAL).isEmpty(),
                    "The original jetpack's hydrogen filter must govern its expanded input");
            gas = chemicalTank(disenchant(test, player, jetpack));
            test.assertTrue(gas.getCapacity() == baseGas && gas.getStack().getAmount() == 2 * baseGas
                            && gas.insert(hydrogen.copyWithAmount(1), Action.SIMULATE, AutomationType.MANUAL).getAmount() == 1
                            && gas.extract(1, Action.EXECUTE, AutomationType.MANUAL).getAmount() == 1
                            && gas.getStack().getAmount() == 2 * baseGas - 1,
                    "A plain jetpack must keep and use its excess hydrogen without accepting more");

            var canteen = MekanismItems.CANTEEN.asStack();
            int baseFluid = fluidTank(canteen).getCapacity();
            canteen.enchant(holding, 4);
            var fluid = fluidTank(canteen);
            var paste = MekanismFluids.NUTRITIONAL_PASTE.asStack(2 * baseFluid);
            test.assertTrue(fluid.insert(new FluidStack(Fluids.WATER, 1), Action.SIMULATE, AutomationType.MANUAL).getAmount() == 1
                            && fluid.insert(paste, Action.EXECUTE, AutomationType.MANUAL).isEmpty(),
                    "The original canteen must accept its expanded paste volume and still reject water");
            fluid = fluidTank(disenchant(test, player, canteen));
            test.assertTrue(fluid.getCapacity() == baseFluid && fluid.getFluidAmount() == 2 * baseFluid
                            && fluid.insert(paste.copyWithAmount(1), Action.SIMULATE, AutomationType.MANUAL).getAmount() == 1
                            && fluid.extract(1, Action.EXECUTE, AutomationType.MANUAL).getAmount() == 1
                            && fluid.getFluidAmount() == 2 * baseFluid - 1,
                    "A plain canteen must keep and use its excess paste without accepting more");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "holdingNativeMenus")
    public static void enchantedQuiverStoresAndRecoversMoreThanThePreviousArrowLimit(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var quiver = InnovationItems.QUIVER.toStack();
            var item = InnovationItems.QUIVER.get();
            test.assertTrue(item.installIntegral(level, quiver, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
                    == MachineUpgrades.InstallResult.INSTALLED, "A reinforced quiver must accept the real integral component");
            quiver.enchant(enchantment(test), 4);
            player.setItemInHand(InteractionHand.MAIN_HAND, quiver);
            int loaded = 0;
            for (int stack = 0; stack < 12; stack++) {
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 64));
                item.use(level, player, InteractionHand.MAIN_HAND);
                loaded += 64 - player.getOffhandItem().getCount();
            }
            test.assertTrue(loaded == 720, "Reinforced Holding IV must store exactly 720 ordinary arrows");
            var loadedQuiver = ItemStack.parse(level.registryAccess(), quiver.save(level.registryAccess())).orElseThrow();
            test.setBlock(CENTER, Blocks.GRINDSTONE);
            var reduced = disenchant(test, player, loadedQuiver);
            player.setItemInHand(InteractionHand.MAIN_HAND, reduced);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
            item.use(level, player, InteractionHand.MAIN_HAND);
            test.assertTrue(player.getOffhandItem().getCount() == 1, "An overfilled quiver must reject additional arrows");
            int recovered = 0;
            for (int stack = 0; stack < 12; stack++) {
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                item.use(level, player, InteractionHand.MAIN_HAND);
                recovered += player.getOffhandItem().getCount();
            }
            test.assertTrue(recovered == loaded, "Readback and grindstone removal must preserve every arrow");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static IChemicalTank chemicalTank(ItemStack stack) {
        var handler = (IMekanismChemicalHandler) stack.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.item());
        return handler.getChemicalTank(0, null);
    }

    private static IExtendedFluidTank fluidTank(ItemStack stack) {
        var handler = (IMekanismFluidHandler) stack.getCapability(Capabilities.FluidHandler.ITEM);
        return handler.getFluidTank(0, null);
    }

    @GameTest(template = "phase2", batch = "holdingGrindstone")
    public static void grindstoneLeavesLiquidAndExperienceAvailableAboveTheNewCapacity(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            test.setBlock(CENTER, Blocks.GRINDSTONE);
            var holding = enchantment(test);
            var reservoir = InnovationItems.RESERVOIR.toStack();
            var water = new FluidStack(Fluids.WATER, 95_000);
            reservoir.enchant(holding, 4);
            var tank = reservoir.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.getTankCapacity(0) == 96_000 && tank.fill(water, FluidAction.EXECUTE) == 95_000,
                    "The unmodified reservoir should store three times its normal volume at Holding IV");
            var plain = disenchant(test, player, reservoir);
            var reloaded = InnovationEquipmentTest.reload(test, plain);
            var reduced = reloaded.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(reduced.getTankCapacity(0) == 32_000 && FluidStack.matches(reduced.getFluidInTank(0), water)
                            && reduced.fill(water, FluidAction.EXECUTE) == 0 && reduced.drain(63_000, FluidAction.EXECUTE).getAmount() == 63_000,
                    "Disenchanting must preserve over-capacity liquid, close the inlet, and permit discharge");

            var crystal = PortableEquipment.EXPERIENCE_CRYSTAL.toStack();
            crystal.enchant(holding, 32);
            var xp = new FluidStack(ExperienceFluid.SOURCE.get(), 3_400_000);
            var xpTank = crystal.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(xpTank.getTankCapacity(0) == 3_400_000 && xpTank.fill(xp, FluidAction.EXECUTE) == 3_400_000,
                    "Holding XXXII must allow exactly 170000 complete XP points in the crystal");
            var plainXp = InnovationEquipmentTest.reload(test, disenchant(test, player, crystal));
            var oldCapacity = plainXp.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(oldCapacity.getTankCapacity(0) == 200_000 && oldCapacity.getFluidInTank(0).getAmount() == 3_400_000
                            && oldCapacity.fill(xp, FluidAction.SIMULATE) == 0 && oldCapacity.fill(xp, FluidAction.EXECUTE) == 0
                            && oldCapacity.drain(3_200_000, FluidAction.EXECUTE).getAmount() == 3_200_000
                            && oldCapacity.getFluidInTank(0).getAmount() == 200_000,
                    "Excess XP must retain exactly its value on readback and be withdrawable in whole units");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "holdingPotions")
    public static void holdingRaisesPotionStockWithoutChangingItsContents(GameTestHelper test) {
        var holding = enchantment(test);
        var healing = new PotionContents(Potions.HEALING);
        var dose = PotionFluid.dose(healing, PotionFluid.BOTTLE);
        var item = InnovationItems.INFUSER.get();
        var infuser = InnovationItems.INFUSER.toStack();
        infuser.enchant(holding, 4);
        for (int i = 0; i < 48; i++) {
            test.assertTrue(item.fillPotion(infuser, dose, Action.EXECUTE) == PotionFluid.BOTTLE, "Each of the first 48 complete bottles must fit");
        }
        test.assertTrue(item.fillPotion(infuser, dose, Action.EXECUTE) == 0, "The forty-ninth bottle must be rejected");
        test.setBlock(CENTER, Blocks.GRINDSTONE);
        var player = InnovationEquipmentTest.player(test);
        try {
            var reduced = InnovationEquipmentTest.reload(test, disenchant(test, player, infuser));
            test.assertTrue(item.fillPotion(reduced, dose, Action.EXECUTE) == 0, "Existing stock above the new limit must stop new bottle intake");
            player.setItemInHand(InteractionHand.MAIN_HAND, reduced);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE));
            player.setShiftKeyDown(true);
            var result = item.use(test.getLevel(), player, InteractionHand.MAIN_HAND);
            test.assertTrue(result.getResult().consumesAction() && healing.equals(player.getOffhandItem().get(DataComponents.POTION_CONTENTS)),
                    "A real bottle returned after capacity shrink must contain the unchanged potion");
            test.succeed();
        } finally {
            player.closeContainer();
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "holdingRail")
    public static void enchantedCartPreservesItsCargoThroughPlacementEntityReadbackAndDrop(GameTestHelper test) {
        var level = test.getLevel();
        var holding = enchantment(test);
        var player = InnovationEquipmentTest.player(test);
        var pos = test.absolutePos(CENTER);
        try {
            var kind = RailTransport.Cart.FLUID;
            var item = new ItemStack(kind.item());
            kind.item().setHardened(item, true);
            test.assertTrue(MachineUpgrades.installEquipmentAugment(level, item, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED, "Install the existing fluid expansion before enchantment");
            item.enchant(holding, 32);
            var water = new FluidStack(Fluids.WATER, 1_500_000);
            var tank = item.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.getTankCapacity(0) == 1_632_000 && tank.fill(water, FluidAction.EXECUTE) == 1_500_000,
                    "The cart item must store holding-adjusted fluid cargo");
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.RAIL.defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(pos.south(2)));
            player.setItemInHand(InteractionHand.MAIN_HAND, item);
            test.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))).consumesAction(), "Place the actual enchanted cart");
            var live = level.getEntitiesOfClass(RailMinecart.class, new AABB(pos).inflate(1)).getFirst();
            var nbt = live.saveWithoutId(new CompoundTag());
            live.discard();
            var reloaded = kind.type().create(level);
            reloaded.load(nbt);
            level.addFreshEntity(reloaded);
            test.assertTrue(FluidStack.matches(reloaded.tank().getFluid(), water) && reloaded.tank().getCapacity() == 1_632_000,
                    "The entity must recover both capacity and all paid fluid from its saved form");
            reloaded.destroy(kind.item());
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
            test.assertTrue(drops.size() == 1, "Dismantling must drop exactly one cart with its cargo");
            var drop = InnovationEquipmentTest.reload(test, drops.getFirst().getItem());
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, drop) == 32
                            && FluidStack.matches(drop.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0), water),
                    "The original enchantment and entire cargo must move back into the same item");
            var energyCart = new ItemStack(RailTransport.Cart.ENERGY.item());
            energyCart.enchant(holding, 4);
            test.assertTrue(energyCart.getCapability(Capabilities.EnergyStorage.ITEM).getMaxEnergyStored() == 1_500_000,
                    "The energy cart item must scale its capacitive buffer by the same enchantment rule");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    static Holder<Enchantment> enchantment(GameTestHelper test) {
        return test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Holding.ID));
    }

    static ItemStack disenchant(GameTestHelper test, ServerPlayer player, ItemStack input) {
        var grindstone = new GrindstoneMenu(43, player.getInventory(), ContainerLevelAccess.create(test.getLevel(), test.absolutePos(CENTER)));
        player.containerMenu = grindstone;
        grindstone.getSlot(0).set(input);
        var result = grindstone.getSlot(2).getItem().copy();
        test.assertTrue(!result.isEmpty() && !result.isEnchanted(), "The actual vanilla grindstone must produce the disenchant result");
        player.closeContainer();
        return result;
    }
}
