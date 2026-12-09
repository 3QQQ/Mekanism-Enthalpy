package dev.mekenthalpy.tests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class PackedGunpowderTest {
    @GameTest(template = "phase2", timeoutTicks = 40)
    public static void packedPowderKeepsItsOriginalFallingAndStorageBehavior(GameTestHelper test) {
        var level = test.getLevel();
        var block = powder();
        var landing = origin(test, 115);
        var upper = landing.above(4);
        level.setBlockAndUpdate(landing.below(), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(upper, block.defaultBlockState());
        test.runAfterDelay(25, () -> {
            test.assertTrue(level.getBlockState(upper).isAir() && level.getBlockState(landing).is(block)
                            && level.getEntitiesOfClass(FallingBlockEntity.class,
                                    new AABB(Vec3.atLowerCornerOf(landing), Vec3.atLowerCornerOf(upper)).inflate(2)).isEmpty()
                            && level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:pressing/catalog/unpack/gunpowder")).isPresent(),
                    "The same packed material must land as one recoverable block and retain its unpacking recipe");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "packedPowder", timeoutTicks = 30)
    public static void normalIgnitersAndAFlamingProjectileConsumeBlocksWithoutDroppingStoredPowder(GameTestHelper test) {
        var level = test.getLevel();
        var block = powder();
        var origin = origin(test, 146);
        var next = origin.east();
        var fireCharge = origin.east(10);
        var projectile = origin.south(10);
        for (var pos : new BlockPos[]{origin, next, fireCharge, projectile}) {
            level.setBlockAndUpdate(pos.below(), Blocks.OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
        var player = InnovationEquipmentTest.player(test);
        try {
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            var flint = new ItemStack(Items.FLINT_AND_STEEL);
            player.setItemInHand(InteractionHand.MAIN_HAND, flint);
            player.setPos(origin.getX() + .5, origin.getY(), origin.getZ() + 2);
            test.assertTrue(level.getBlockState(origin).useItemOn(flint, level, player, InteractionHand.MAIN_HAND, hit(origin)).consumesAction()
                            && flint.getDamageValue() == 1 && level.getBlockState(origin).isAir()
                            && level.getBlockState(next).isAir()
                            && level.getEntitiesOfClass(PrimedTnt.class, new AABB(origin).inflate(4)).size() == 1,
                    "Flint must spend one durability, consume the ignited block, and schedule exactly one adjacent blast");
            var charge = new ItemStack(Items.FIRE_CHARGE, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, charge);
            player.setPos(fireCharge.getX() + .5, fireCharge.getY(), fireCharge.getZ() + 2);
            test.assertTrue(level.getBlockState(fireCharge).useItemOn(charge, level, player, InteractionHand.MAIN_HAND, hit(fireCharge)).consumesAction()
                            && charge.getCount() == 1 && level.getBlockState(fireCharge).isAir(),
                    "The normal survival fire-charge action must consume exactly one charge");

            var arrow = new Arrow(EntityType.ARROW, level);
            arrow.setOwner(player);
            level.getBlockState(projectile).onProjectileHit(level, level.getBlockState(projectile), hit(projectile), arrow);
            test.assertTrue(level.getBlockState(projectile).is(block), "An ordinary arrow must leave the stored material recoverable");
            player.setPos(projectile.getX() + .5, projectile.getY(), projectile.getZ() + 2);
            arrow.setRemainingFireTicks(60);
            level.getBlockState(projectile).onProjectileHit(level, level.getBlockState(projectile), hit(projectile), arrow);
            test.assertTrue(level.getBlockState(projectile).isAir(), "A permitted burning projectile must ignite the packed block");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        test.runAfterDelay(10, () -> {
            var region = new AABB(Vec3.atLowerCornerOf(origin.offset(-6, -6, -6)),
                    Vec3.atLowerCornerOf(origin.offset(16, 6, 16)));
            test.assertTrue(level.getEntitiesOfClass(PrimedTnt.class, region).isEmpty()
                            && level.getEntitiesOfClass(ItemEntity.class, region,
                                    item -> item.getItem().is(block.asItem()) || item.getItem().is(Items.GUNPOWDER)).isEmpty(),
                    "All chain charges must settle and produce no duplicate packed block or loose gunpowder");
            test.succeed();
        });
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var reference = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(reference);
        return new BlockPos(chunk.getMinBlockX() + 2, reference.getY() + height, chunk.getMinBlockZ() + 2);
    }

    private static Block powder() {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("mekenthalpy:gunpowder_block")).orElseThrow();
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .49, 0), Direction.UP, pos, false);
    }
}
