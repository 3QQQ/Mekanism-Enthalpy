package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.CultivationBlocks;
import dev.mekenthalpy.crop.CultivationEffects;
import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.CultivationItems;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.menu.MachineAugmentControl;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import dev.mekenthalpy.mixin.ExperienceOrbAccessor;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
public final class CropMealEffectsTest {
    private static final BlockPos SITE = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", timeoutTicks = 125)
    public static void spiceCakeCleansesHarmfulEffectsForTheWholeDose(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(SITE).above(21);
        level.setBlockAndUpdate(pos, CultivationBlocks.SPICE_CAKE.get().defaultBlockState());
        var player = InnovationEquipmentTest.player(test);
        MobEffectInstance dose;
        try {
            player.setPos(Vec3.atBottomCenterOf(pos.south()));
            player.getFoodData().setFoodLevel(20);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            test.assertTrue(player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit).consumesAction()
                            && level.getBlockState(pos).getValue(BlockStateProperties.BITES) == 1,
                    "A real spice cake must spend one serving even at full hunger");
            dose = new MobEffectInstance(player.getEffect(CultivationEffects.PANACEA));
            test.assertTrue(dose.getDuration() == 100, "The serving must supply exactly five seconds of cleansing");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        var pig = EntityType.PIG.create(level);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPos(Vec3.atCenterOf(pos.above(2)));
        level.addFreshEntity(pig);
        pig.addEffect(dose);
        pig.addEffect(new MobEffectInstance(MobEffects.POISON, 160));
        pig.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 0, true, false));
        pig.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160));
        test.runAfterDelay(3, () -> {
            test.assertTrue(!pig.hasEffect(MobEffects.POISON) && pig.hasEffect(MobEffects.WEAKNESS)
                            && pig.hasEffect(MobEffects.REGENERATION), "Cleanse harmful effects while preserving beneficial and ambient effects");
            pig.addEffect(new MobEffectInstance(MobEffects.POISON, 160));
            test.runAfterDelay(4, () -> test.assertTrue(!pig.hasEffect(MobEffects.POISON), "A new harmful effect must also be cleansed"));
        });
        test.runAfterDelay(106, () -> {
            pig.addEffect(new MobEffectInstance(MobEffects.POISON, 160));
            test.runAfterDelay(3, () -> {
                test.assertTrue(!pig.hasEffect(CultivationEffects.PANACEA) && pig.hasEffect(MobEffects.POISON),
                        "After expiry the same harmful effect must persist");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 95)
    public static void clarityIncreasesFreshExperienceButKeepsStoredAndBottledTransfersExact(GameTestHelper test) {
        var level = test.getLevel();
        var position = test.absolutePos(SITE).above(23);
        var player = InnovationEquipmentTest.player(test);
        var meal = CultivationItems.XP_STEW.toStack();
        player.getFoodData().setFoodLevel(20);
        var bowl = meal.finishUsingItem(level, player);
        test.assertTrue(bowl.is(Items.BOWL) && player.totalExperience == 3
                        && player.getEffect(CultivationEffects.CLARITY).getDuration() == 3_600,
                "The old immediate three points and the timed bonus must both be served");
        player.giveExperiencePoints(10);
        test.assertTrue(player.totalExperience == 15, "A fresh ten-point grant must receive the twenty-percent bonus");

        level.setBlockAndUpdate(position, FluidTransposerBlocks.BLOCK.get().defaultBlockState());
        var machine = (FluidTransposerTile) level.getBlockEntity(position);
        var data = machine.saveWithoutMetadata(level.registryAccess());
        data.putInt("mekenthalpy_device_experience", 10);
        machine.loadWithComponents(data, level.registryAccess());
        player.setPos(Vec3.atBottomCenterOf(position.south()));
        var menu = new MekanismTileContainer<>(FluidTransposerBlocks.MENU, 8, player.getInventory(), machine);
        player.containerMenu = menu;
        test.assertTrue(MachineAugmentControl.claimExperience(player, menu.containerId)
                        && machine.storedExperience() == 0 && player.totalExperience == 25,
                "The real machine menu must transfer its stored balance without printing a bonus");
        player.closeContainer();

        var crystal = PortableEquipment.EXPERIENCE_CRYSTAL.toStack();
        var tank = crystal.getCapability(Capabilities.FluidHandler.ITEM);
        tank.fill(new FluidStack(ExperienceFluid.SOURCE.get(), 200), FluidAction.EXECUTE);
        player.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        player.setShiftKeyDown(true);
        for (int i = 0; i < 3 && !tank.getFluidInTank(0).isEmpty(); i++) {
            crystal.getItem().use(level, player, InteractionHand.MAIN_HAND);
            player.getCooldowns().removeCooldown(crystal.getItem());
        }
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        test.assertTrue(tank.getFluidInTank(0).isEmpty() && player.totalExperience == 35,
                "Moving ten points out of a liquid-fed crystal must preserve quantity under Clarity");

        var bottlePos = position.above(34);
        level.setBlockAndUpdate(bottlePos, Blocks.STONE.defaultBlockState());
        var bottle = new ThrownExperienceBottle(level, bottlePos.getX() + .5, bottlePos.getY() + 1.125, bottlePos.getZ() + .5) {
            void impact() {
                onHit(new BlockHitResult(Vec3.atCenterOf(bottlePos).add(0, .5, 0), Direction.UP, bottlePos, false));
            }
        };
        level.addFreshEntity(bottle);
        // Exercise the native impact without letting default orb motion take the fixture out of the sampled area.
        bottle.impact();
        var drops = level.getEntitiesOfClass(ExperienceOrb.class, new AABB(bottlePos).inflate(2), ExperienceOrb::isAlive);
        test.assertTrue(!bottle.isAlive() && !drops.isEmpty() && drops.stream().allMatch(CultivationEffects::bottledExperience),
                "Native bottle impact must produce only marked experience");
        int expected = drops.stream().mapToInt(drop -> count(drop) * drop.getValue()).sum();
        var snapshots = new ArrayList<CompoundTag>();
        for (var drop : drops) {
            var snapshot = new CompoundTag();
            drop.save(snapshot);
            snapshots.add(snapshot);
            drop.discard();
        }
        var mergePos = Vec3.atCenterOf(bottlePos.offset(4, 2, 0));
        var plain = steadyOrb(test, mergePos);
        var bottled = steadyOrb(test, mergePos);
        while ((bottled.getId() - plain.getId()) % 40 != 0) {
            bottled = steadyOrb(test, mergePos);
        }
        CultivationEffects.markBottledExperience(bottled);
        level.addFreshEntity(plain);
        level.addFreshEntity(bottled);
        var grouped = bottled;

        test.runAfterDelay(44, () -> {
            try {
                test.assertTrue(plain.isAlive() && grouped.isAlive()
                                && count(plain) == 1 && count(grouped) == 1,
                        "Equal denoms eligible for vanilla merging must stay separate across origins");
                for (var snapshot : snapshots) {
                    var restored = (ExperienceOrb) EntityType.loadEntityRecursive(snapshot, level, entity -> entity);
                    test.assertTrue(restored != null && CultivationEffects.bottledExperience(restored), "Bottle origin must survive entity save and load");
                    for (int shares = count(restored); shares > 0; shares--) {
                        player.takeXpDelay = 0;
                        restored.playerTouch(player);
                    }
                }
                test.assertTrue(player.totalExperience == 35 + expected, "All released bottle shares must pay their exact unboosted value");
                player.takeXpDelay = 0;
                plain.playerTouch(player);
                test.assertTrue(player.totalExperience == 35 + expected + 12, "A fresh orb in the same world must still gain the bonus");
                player.totalExperience = Integer.MAX_VALUE - 10;
                player.giveExperiencePoints(10);
                test.assertTrue(player.totalExperience == Integer.MAX_VALUE, "The bonus must saturate before vanilla adds the total");
                test.succeed();
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
        });
    }

    private static ExperienceOrb steadyOrb(GameTestHelper test, Vec3 at) {
        var orb = new ExperienceOrb(test.getLevel(), at.x, at.y, at.z, 10);
        orb.setNoGravity(true);
        orb.setDeltaMovement(Vec3.ZERO);
        return orb;
    }

    private static int count(ExperienceOrb orb) {
        return ((ExperienceOrbAccessor) orb).mekenthalpy$getCount();
    }
}
