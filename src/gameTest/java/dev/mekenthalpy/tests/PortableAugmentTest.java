package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.AugmentableEquipment;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.innovation.PotionEquipmentItem;
import dev.mekenthalpy.item.innovation.PotionInfuserItem;
import dev.mekenthalpy.item.innovation.PotionQuiverItem;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class PortableAugmentTest {
    @GameTest(template = "phase2", batch = "portableAugments")
    public static void theWorkbenchFitsAndSafelyRemovesPortableFluidCapacity(GameTestHelper test) {
        var level = test.getLevel();
        var position = new BlockPos(0, 1, 0);
        test.setBlock(position, WorkbenchBlocks.Variant.TINKER.block());
        WorkbenchTile bench = test.getBlockEntity(position);
        var player = InnovationEquipmentTest.player(test);
        player.setPos(Vec3.atBottomCenterOf(bench.getBlockPos().south()));
        var menu = new WorkbenchMenu(1, player.getInventory(), bench);
        player.containerMenu = menu;
        try {
            test.assertTrue(menu.clickMenuButton(player, WorkbenchMenu.MODE), "The normal menu must enter assembly mode");
            var equipment = bench.getInventorySlots(null).getFirst();
            var staging = bench.getInventorySlots(null).getLast();
            equipment.setStack(InnovationItems.RESERVOIR.toStack());
            staging.setStack(EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
            test.assertTrue(bench.attachPart(player, 0) == InstallResult.COMPONENT_REQUIRED, "The existing component prerequisite applies to a reservoir");
            staging.setStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT);
            staging.setStack(EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            var reservoir = equipment.getStack();
            var tank = reservoir.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(staging.isEmpty() && tank.getTankCapacity(0) == 96_000
                            && tank.fill(new FluidStack(Fluids.WATER, 70_000), FluidAction.EXECUTE) == 70_000,
                    "The normal reservoir capability must use the additional stored space");
            equipment.setStack(InnovationEquipmentTest.reload(test, reservoir));
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            tank = equipment.getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(staging.isEmpty() && tank.getFluidInTank(0).getAmount() == 70_000 && !bench.installedPart(0).isEmpty(),
                    "Readback must keep all stored water and refuse a destructive downgrade");
            test.assertTrue(tank.drain(6_000, FluidAction.EXECUTE).getAmount() == 6_000, "Withdraw the exact excess");
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            tank = equipment.getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(staging.getStack().is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get()) && tank.getTankCapacity(0) == 64_000
                            && tank.getFluidInTank(0).getAmount() == 64_000, "Recover the physical part and leave all legal fluid in the tank");

            var raw = new PotionContents(Potions.SWIFTNESS);
            for (ItemStack gear : List.of(InnovationItems.INFUSER.toStack(), InnovationItems.QUIVER.toStack())) {
                equip(test, gear, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
                var tool = (PotionEquipmentItem) gear.getItem();
                var dose = PotionFluid.dose(raw, PotionFluid.BOTTLE);
                for (int bottle = 0; bottle < 33; bottle++) {
                    test.assertTrue(tool.fillPotion(gear, dose, Action.EXECUTE) == PotionFluid.BOTTLE, "Accept whole bottles above the hardened limit");
                }
                gear = InnovationEquipmentTest.reload(test, gear);
                test.assertTrue(!tool.removeAugment(gear) && gear.getCapability(Capabilities.EnergyStorage.ITEM).getMaxEnergyStored() == 100_000,
                        "Potion storage must survive save and gate detachment while the unrelated energy capacity stays at its hardened rating");
                test.assertTrue(unbottle(player, gear).equals(raw) && tool.removeAugment(gear),
                        "Removing exactly one stored bottle must preserve its raw effects and make the remaining 32 bottles fit");
                test.assertTrue(tool.fillPotion(gear, dose, Action.SIMULATE) == 0 && unbottle(player, gear).equals(raw),
                        "The remaining tank must be full at the normal capacity and retain the original potion");
            }
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "portableAugments", timeoutTicks = 30)
    public static void alchemyChangesAnActualInjectionAndArrowImpactWithoutChangingBottledStock(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var raw = new PotionContents(Potions.SWIFTNESS);
        var source = PotionFluid.dose(raw, PotionFluid.BOTTLE);
        int baseDuration = Potions.SWIFTNESS.value().getEffects().getFirst().getDuration();
        var infuser = equip(test, InnovationItems.INFUSER.toStack(), EnthalpyItems.ALCHEMICAL_AMPLIFIER_AUGMENT.toStack());
        InnovationItems.INFUSER.get().fillPotion(infuser, source, Action.EXECUTE);
        InnovationItems.INFUSER.get().fillPotion(infuser, source, Action.EXECUTE);
        infuser = InnovationEquipmentTest.reload(test, infuser);
        InnovationEquipmentTest.fill(infuser, PotionInfuserItem.COST);
        player.setItemInHand(InteractionHand.MAIN_HAND, infuser);
        infuser.getItem().use(level, player, InteractionHand.MAIN_HAND);
        var injected = player.getEffect(MobEffects.MOVEMENT_SPEED);
        test.assertTrue(injected != null && injected.getAmplifier() == 1 && injected.getDuration() == 3 * baseDuration / 4
                        && InnovationEquipmentTest.energy(infuser) == 0 && unbottle(player, infuser).equals(raw),
                "The actual injection must pay one dose for shortened Speed II while the other bottle remains unchanged");

        var quiver = equip(test, InnovationItems.QUIVER.toStack(), EnthalpyItems.ALCHEMICAL_EXTENDER_AUGMENT.toStack());
        player.setItemInHand(InteractionHand.MAIN_HAND, quiver);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW));
        quiver.getItem().use(level, player, InteractionHand.MAIN_HAND);
        InnovationItems.QUIVER.get().fillPotion(quiver, source, Action.EXECUTE);
        InnovationEquipmentTest.fill(quiver, PotionQuiverItem.TIPPING_COST);
        InnovationEquipmentTest.activate(player, quiver);
        player.getInventory().setItem(4, quiver);
        var bow = new ItemStack(Items.BOW);
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        var preview = player.getProjectile(bow);
        int expected = baseDuration * 2 / 8;
        test.assertTrue(PotionQuiverItem.isSample(preview) && preview.get(DataComponents.POTION_CONTENTS).customEffects().getFirst().getDuration() == expected
                        && InnovationEquipmentTest.energy(quiver) == PotionQuiverItem.TIPPING_COST,
                "An extended base arrow effect must preserve the native one-eighth duration rule out of the preview without charging it");
        player.startUsingItem(InteractionHand.MAIN_HAND);
        bow.getItem().releaseUsing(bow, level, player, bow.getUseDuration(player) - 20);
        player.stopUsingItem();
        var shot = level.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(4)).getFirst();
        test.assertTrue(InnovationEquipmentTest.energy(quiver) == 0 && !PotionQuiverItem.isSample(player.getProjectile(bow)),
                "Actual bow release must settle exactly 125 FE and the sole arrow");
        var anchor = test.absolutePos(new BlockPos(1, 1, 1)).above(110);
        var cow = EntityType.COW.create(level);
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.setPos(Vec3.atBottomCenterOf(anchor));
        level.addFreshEntity(cow);
        shot.setNoGravity(true);
        shot.setPos(cow.getX() - 1.25, cow.getY() + 0.9, cow.getZ());
        shot.setDeltaMovement(0.8, 0, 0);
        test.runAfterDelay(6, () -> {
            try {
                var struck = cow.getEffect(MobEffects.MOVEMENT_SPEED);
                test.assertTrue(struck != null && struck.getDuration() >= expected - 6 && struck.getDuration() <= expected,
                        "A native arrow collision must apply the measured doubled arrow duration, got " + struck);
                test.succeed();
            } finally {
                cow.discard();
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    @GameTest(template = "phase2", batch = "portableAugments", timeoutTicks = 28)
    public static void radialEnhancementExtendsPhysicalDrillSawAndMagnetBehavior(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var center = test.absolutePos(new BlockPos(1, 1, 1)).above(130);
        var radial = EnthalpyItems.RADIAL_ENHANCEMENT_AUGMENT;
        var drill = equip(test, InnovationItems.DRILL.toStack(), radial.toStack());
        InnovationEquipmentTest.fill(drill, 600);
        InnovationEquipmentTest.activate(player, drill);
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() - 2);
        player.setYRot(0F);
        player.setXRot(0F);
        for (int offset : new int[] {0, 1, 4, 5}) {
            level.setBlockAndUpdate(center.east(offset), Blocks.STONE.defaultBlockState());
        }
        test.assertTrue(player.gameMode.destroyBlock(center) && level.getBlockState(center.east(4)).isAir()
                        && level.getBlockState(center.east(5)).is(Blocks.STONE) && InnovationEquipmentTest.energy(drill) == 0,
                "A real drill cut must extend past the hardened range and pay for all three blocks");

        var saw = equip(test, InnovationItems.SAW.toStack(), radial.toStack());
        InnovationEquipmentTest.fill(saw, 6_800);
        InnovationEquipmentTest.activate(player, saw);
        var tree = center.south(3);
        for (int i = 0; i < 34; i++) {
            level.setBlockAndUpdate(tree.above(i), Blocks.OAK_LOG.defaultBlockState());
        }
        test.assertTrue(player.gameMode.destroyBlock(tree) && level.getBlockState(tree.above(33)).isAir()
                        && InnovationEquipmentTest.energy(saw) == 0, "An augmented saw must cut a connected 34th log and pay every cut");

        var magnet = equip(test, InnovationItems.MAGNET.toStack(), radial.toStack());
        InnovationEquipmentTest.fill(magnet, 25);
        var place = Vec3.atCenterOf(center.above(3));
        player.setPos(place);
        test.runAfterDelay(5 - level.getGameTime() % 5, () -> {
            try {
                InnovationEquipmentTest.activate(player, magnet);
                var near = new ItemEntity(level, place.x + 6.25, place.y, place.z, new ItemStack(Items.IRON_INGOT));
                var far = new ItemEntity(level, place.x + 7.5, place.y, place.z, new ItemStack(Items.GOLD_INGOT));
                near.setDeltaMovement(Vec3.ZERO);
                far.setDeltaMovement(Vec3.ZERO);
                level.addFreshEntity(near);
                level.addFreshEntity(far);
                InnovationItems.MAGNET.get().inventoryTick(magnet, level, player, 0, true);
                test.assertTrue(near.getDeltaMovement().x < 0 && far.getDeltaMovement().equals(Vec3.ZERO)
                                && InnovationEquipmentTest.energy(magnet) == 0,
                        "The in-world magnet must extend pickup reach for exactly one paid attraction");
                test.succeed();
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    private static ItemStack equip(GameTestHelper test, ItemStack gear, ItemStack part) {
        ((AugmentableEquipment) gear.getItem()).setHardened(gear, true);
        test.assertTrue(MachineUpgrades.installEquipmentAugment(test.getLevel(), gear, 0, part) == InstallResult.INSTALLED
                        && part.isEmpty(), "Install the actual data-backed portable augment");
        return gear;
    }

    private static PotionContents unbottle(ServerPlayer player, ItemStack gear) {
        player.setItemInHand(InteractionHand.MAIN_HAND, gear);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE));
        player.setShiftKeyDown(true);
        try {
            gear.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            return player.getOffhandItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        } finally {
            player.setShiftKeyDown(false);
        }
    }
}
