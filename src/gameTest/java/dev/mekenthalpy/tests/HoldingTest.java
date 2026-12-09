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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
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
            test.assertTrue(!holding.value().canEnchant(PortableEquipment.SATCHEL.toStack()),
                    "Inventory-only satchels are outside the released enchantment's coverage");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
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
            crystal.enchant(holding, 4);
            var xp = new FluidStack(ExperienceFluid.SOURCE.get(), 600_000);
            var xpTank = crystal.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(xpTank.getTankCapacity(0) == 600_000 && xpTank.fill(xp, FluidAction.EXECUTE) == 600_000,
                    "Holding IV must allow exactly 30000 complete XP points in the crystal");
            var plainXp = InnovationEquipmentTest.reload(test, disenchant(test, player, crystal));
            var oldCapacity = plainXp.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(oldCapacity.getTankCapacity(0) == 200_000 && oldCapacity.getFluidInTank(0).getAmount() == 600_000
                            && oldCapacity.fill(xp, FluidAction.SIMULATE) == 0 && oldCapacity.fill(xp, FluidAction.EXECUTE) == 0
                            && oldCapacity.drain(400_000, FluidAction.EXECUTE).getAmount() == 400_000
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
            item.enchant(holding, 4);
            var water = new FluidStack(Fluids.WATER, 200_000);
            var tank = item.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.getTankCapacity(0) == 288_000 && tank.fill(water, FluidAction.EXECUTE) == 200_000,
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
            test.assertTrue(FluidStack.matches(reloaded.tank().getFluid(), water) && reloaded.tank().getCapacity() == 288_000,
                    "The entity must recover both capacity and all paid fluid from its saved form");
            reloaded.destroy(kind.item());
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
            test.assertTrue(drops.size() == 1, "Dismantling must drop exactly one cart with its cargo");
            var drop = InnovationEquipmentTest.reload(test, drops.getFirst().getItem());
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, drop) == 4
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
