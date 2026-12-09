package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.innovation.PotionInfuserItem;
import dev.mekenthalpy.item.innovation.PotionQuiverItem;
import java.util.List;
import java.util.Optional;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class InnovationPotionTest {
    @GameTest(template = "phase2")
    public static void portablePotionCapabilitiesKeepHalfMillibucketsAndTransferThroughMekTank(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var potion = new PotionContents(Optional.of(Potions.SWIFTNESS), Optional.of(0x1537CD),
                    List.of(new MobEffectInstance(MobEffects.JUMP, 400)));
            var base = InnovationItems.INFUSER.toStack();
            base.getCapability(Capabilities.FluidHandler.ITEM).fill(PotionFluid.dose(potion, 100), FluidAction.EXECUTE);
            var encoded = (CompoundTag) base.save(level.registryAccess());
            var components = encoded.getCompound("components");
            components.remove("mekenthalpy:field_potion_volume");
            components.putInt("mekenthalpy:field_doses", 1);
            var legacy = ItemStack.parse(level.registryAccess(), encoded).orElseThrow();
            var tank = legacy.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.drain(62, FluidAction.SIMULATE).getAmount() == 62 && ItemStack.matches(legacy,
                            ItemStack.parse(level.registryAccess(), encoded).orElseThrow()), "Simulating an old dose must keep the original serialized data");
            test.assertTrue(tank.drain(62, FluidAction.EXECUTE).getAmount() == 62 && tank.getFluidInTank(0).isEmpty()
                            && !tank.isFluidValid(0, PotionFluid.dose(new PotionContents(Potions.HEALING), 250)),
                    "Its retained half millibucket must still reject mixing another potion");
            legacy = InnovationEquipmentTest.reload(test, legacy);
            var position = test.absolutePos(new BlockPos(1, 1, 1)).above(11);
            level.setBlockAndUpdate(position, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            var source = (TileEntityFluidTank) level.getBlockEntity(position);
            source.fluidTank.setStack(PotionFluid.dose(potion, 386));
            player.setPos(Vec3.atBottomCenterOf(position.east()));
            player.setItemInHand(InteractionHand.MAIN_HAND, legacy);
            tank = legacy.getCapability(Capabilities.FluidHandler.ITEM);
            var hit = new BlockHitResult(Vec3.atCenterOf(position).add(0, .49, 0), Direction.UP, position, false);
            test.assertTrue(player.gameMode.useItemOn(player, level, legacy, InteractionHand.MAIN_HAND, hit).consumesAction()
                            && source.fluidTank.getFluidAmount() == 136 && tank.getFluidInTank(0).getAmount() == 250,
                    "Draw a measured dose from a real MEK tank without replacing the item");
            player.setShiftKeyDown(true);
            test.assertTrue(player.gameMode.useItemOn(player, level, legacy, InteractionHand.MAIN_HAND, hit).consumesAction()
                            && FluidStack.matches(source.fluidTank.getFluid(), PotionFluid.dose(potion, 386))
                            && tank.getFluidInTank(0).isEmpty() && !tank.isFluidValid(0, PotionFluid.dose(new PotionContents(Potions.POISON), 1))
                            && ((CompoundTag) legacy.save(level.registryAccess())).getCompound("components")
                                    .getInt("mekenthalpy:field_potion_volume") == 1,
                    "Returning the raw potion must restore its complete components and leave exactly half a millibucket in the item");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 65)
    public static void automaticInfusionBudgetsSmallDosesAndPlayerInfusionHonorsPvp(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var infuser = InnovationItems.INFUSER.toStack();
        var swiftness = new PotionContents(Potions.SWIFTNESS);
        var tank = infuser.getCapability(Capabilities.FluidHandler.ITEM);
        tank.fill(PotionFluid.dose(swiftness, 125), FluidAction.EXECUTE);
        InnovationEquipmentTest.fill(infuser, 100);
        InnovationEquipmentTest.activate(player, infuser);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        test.runAfterDelay(20 - level.getGameTime() % 20, () -> {
            boolean originalPvp = level.getServer().isPvpAllowed();
            try {
                var tool = InnovationItems.INFUSER.get();
                tool.inventoryTick(infuser, level, player, 0, false);
                test.assertTrue(player.getEffect(MobEffects.MOVEMENT_SPEED).getDuration()
                                == Potions.SWIFTNESS.value().getEffects().getFirst().getDuration() / 4
                                && tank.getFluidInTank(0).getAmount() == 75 && InnovationEquipmentTest.energy(infuser) == 50,
                        "A low-volume automatic injection must pay 50 mB and 50 FE and apply one quarter of the duration");
                player.getCooldowns().removeCooldown(tool);
                tool.inventoryTick(infuser, level, player, 0, false);
                test.assertTrue(tank.getFluidInTank(0).getAmount() == 75 && InnovationEquipmentTest.energy(infuser) == 50,
                        "An active long-duration effect must not use another dose");
                player.removeEffect(MobEffects.MOVEMENT_SPEED);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 39));
                tool.inventoryTick(infuser, level, player, 0, false);
                test.assertTrue(tank.getFluidInTank(0).getAmount() == 25 && InnovationEquipmentTest.energy(infuser) == 0,
                        "Only the short remaining effect is eligible for a refresh");

                player.getCooldowns().removeCooldown(tool);
                var recipient = test.makeMockPlayer(GameType.SURVIVAL);
                level.getServer().setPvpAllowed(false);
                tank.drain(25, FluidAction.EXECUTE);
                var poison = PotionFluid.dose(new PotionContents(Potions.POISON), 250);
                tank.fill(poison, FluidAction.EXECUTE);
                InnovationEquipmentTest.fill(infuser, 250);
                test.assertTrue(!tool.interactLivingEntity(infuser, player, recipient, InteractionHand.MAIN_HAND).consumesAction()
                                && !recipient.hasEffect(MobEffects.POISON) && FluidStack.matches(tank.getFluidInTank(0), poison)
                                && InnovationEquipmentTest.energy(infuser) == 250,
                        "PvP restrictions must protect the recipient and both stored resources");
                tank.drain(250, FluidAction.EXECUTE);
                tank.fill(PotionFluid.dose(swiftness, 250), FluidAction.EXECUTE);
                test.assertTrue(tool.interactLivingEntity(infuser, player, recipient, InteractionHand.MAIN_HAND).consumesAction()
                                && recipient.hasEffect(MobEffects.MOVEMENT_SPEED) && tank.getFluidInTank(0).isEmpty()
                                && InnovationEquipmentTest.energy(infuser) == 0,
                        "A cooperative full injection must apply the raw effect and pay exactly once");
                test.succeed();
            } finally {
                level.getServer().setPvpAllowed(originalPvp);
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    @GameTest(template = "phase2")
    public static void quiverLoadsPlainArrowsFromInventoryUpToCapacity(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var quiver = InnovationItems.QUIVER.toStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, quiver);
            var first = new ItemStack(Items.ARROW, 64);
            var second = new ItemStack(Items.ARROW, 32);
            var named = new ItemStack(Items.ARROW, 3);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep the named arrows"));
            var tipped = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.SWIFTNESS);
            for (var inventorySlot : List.of(first, second, named, tipped)) {
                player.getInventory().add(inventorySlot.copy());
            }
            test.assertTrue(quiver.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                            && ((CompoundTag) quiver.save(level.registryAccess())).getCompound("components").getInt("mekenthalpy:field_arrows") == 80
                            && player.getInventory().items.stream().filter(stack -> stack.is(Items.ARROW) && !stack.has(DataComponents.CUSTOM_NAME))
                                    .mapToInt(ItemStack::getCount).sum() == 16
                            && player.getInventory().items.stream().anyMatch(stack -> ItemStack.matches(named, stack))
                            && player.getInventory().items.stream().anyMatch(stack -> ItemStack.matches(tipped, stack)),
                    "Load only eighty existing plain arrows and preserve the named and previously tipped supplies");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2")
    public static void infuserRetainsPotionAndChargesOncePerBottledDose(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        var level = test.getLevel();
        try {
            var infuser = InnovationItems.INFUSER.toStack();
            var realPotion = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
            test.assertTrue(load(player, infuser, realPotion) && player.getOffhandItem().is(Items.GLASS_BOTTLE),
                    "Loading one potion must return exactly its empty bottle");
            var healing = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
            test.assertTrue(!load(player, infuser, healing) && player.getOffhandItem().is(Items.POTION),
                    "A mismatched mixture must leave the offered bottle intact");
            var saved = InnovationEquipmentTest.reload(test, infuser);
            var used = load(player, saved, new ItemStack(Items.GLASS_BOTTLE));
            test.assertTrue(used && player.getOffhandItem().is(Items.POTION)
                            && player.getOffhandItem().get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS),
                    "An empty bottle must recover the exact saved potion");
            test.assertTrue(load(player, saved, player.getOffhandItem()), "Reload the returned potion for an injection");
            InnovationEquipmentTest.fill(saved, PotionInfuserItem.COST);
            player.setItemInHand(InteractionHand.MAIN_HAND, saved);
            test.assertTrue(saved.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                            && player.hasEffect(MobEffects.MOVEMENT_SPEED)
                            && InnovationEquipmentTest.energy(saved) == 0,
                    "Injection must apply the stored effect and spend exactly 250 FE");
            test.assertTrue(!saved.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                    "The depleted dose must not be usable twice");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2")
    public static void quiverPaysOnlyWhenVanillaBowOrCrossbowCommitsAmmo(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var quiver = InnovationItems.QUIVER.toStack();
            var arrows = new ItemStack(Items.ARROW, 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, quiver);
            player.setItemInHand(InteractionHand.OFF_HAND, arrows);
            test.assertTrue(quiver.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                            && arrows.isEmpty(), "Supply three distinct vanilla arrows");
            test.assertTrue(load(player, quiver, PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS)),
                    "Quiver must preserve the original potion metadata");
            InnovationEquipmentTest.fill(quiver, 2 * PotionQuiverItem.TIPPING_COST);
            var saved = InnovationEquipmentTest.reload(test, quiver);
            InnovationEquipmentTest.activate(player, saved);
            player.getInventory().setItem(4, saved);

            var bow = new ItemStack(Items.BOW);
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            for (int i = 0; i < 5; i++) {
                var preview = player.getProjectile(bow);
                test.assertTrue(preview.is(Items.TIPPED_ARROW) && PotionQuiverItem.isSample(preview),
                        "Vanilla must discover coated ammunition, got " + preview + ", quiver " + saved.save(level.registryAccess()));
            }
            player.startUsingItem(InteractionHand.MAIN_HAND);
            int duration = bow.getUseDuration(player);
            bow.getItem().releaseUsing(bow, level, player, duration);
            test.assertTrue(InnovationEquipmentTest.energy(saved) == 250,
                    "A projectile preview or aborted draw must not use a dose");
            bow.getItem().releaseUsing(bow, level, player, duration - 20);
            player.stopUsingItem();
            var shots = level.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(3));
            test.assertTrue(InnovationEquipmentTest.energy(saved) == 125 && shots.size() == 1,
                    "One native bow shot must spawn one arrow and deduct 125 FE");
            test.assertTrue(saved.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount() == 200,
                    "The first native shot must withdraw exactly 50 mB of raw potion");
            var arrowTag = shots.getFirst().saveWithoutId(new CompoundTag());
            test.assertTrue(arrowTag.toString().contains("minecraft:tipped_arrow")
                            && !arrowTag.toString().contains("field_quiver_ammo"),
                    "The paid projectile must store its actual effect and omit the preview marker");

            var crossbow = new ItemStack(Items.CROSSBOW);
            var multishot = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MULTISHOT);
            EnchantmentHelper.updateEnchantments(crossbow, mutable -> mutable.set(multishot, 1));
            player.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
            player.startUsingItem(InteractionHand.MAIN_HAND);
            crossbow.getItem().releaseUsing(crossbow, level, player, 0);
            player.stopUsingItem();
            var loaded = crossbow.get(DataComponents.CHARGED_PROJECTILES);
            test.assertTrue(loaded != null && loaded.getItems().size() == 3 && loaded.getItems().getFirst().is(Items.TIPPED_ARROW)
                            && !loaded.getItems().getFirst().has(DataComponents.INTANGIBLE_PROJECTILE)
                            && loaded.getItems().subList(1, 3).stream().allMatch(shot -> shot.has(DataComponents.INTANGIBLE_PROJECTILE))
                            && InnovationEquipmentTest.energy(saved) == 0,
                    "Multishot must spend exactly one quiver arrow and give two unrecoverable copies");
            test.assertTrue(player.getProjectile(bow).is(Items.ARROW),
                    "One genuine ordinary arrow must still be available after the electrical charge is exhausted");
            player.setItemInHand(InteractionHand.MAIN_HAND, saved);
            saved.getItem().use(level, player, InteractionHand.MAIN_HAND);
            test.assertTrue(player.getOffhandItem().is(Items.ARROW) && player.getOffhandItem().getCount() == 1
                            && !PotionQuiverItem.isSample(player.getProjectile(bow)),
                    "Unloading must recover exactly the third physical arrow and leave no quiver preview");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static boolean load(ServerPlayer player, ItemStack gear, ItemStack ingredient) {
        player.setItemInHand(InteractionHand.MAIN_HAND, gear);
        player.setItemInHand(InteractionHand.OFF_HAND, ingredient);
        player.setShiftKeyDown(true);
        try {
            return gear.getItem().use(player.level(), player, InteractionHand.MAIN_HAND).getResult().consumesAction();
        } finally {
            player.setShiftKeyDown(false);
        }
    }
}
