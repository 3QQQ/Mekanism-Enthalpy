package dev.mekenthalpy.tests;

import dev.mekenthalpy.explosive.EnthalpyExplosives;
import dev.mekenthalpy.explosive.Payload;
import dev.mekenthalpy.explosive.PayloadCart;
import dev.mekenthalpy.explosive.PayloadGrenade;
import dev.mekenthalpy.explosive.PayloadTnt;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ExplosivesIntegrationTest {
    private static final BlockPos A = new BlockPos(0, 1, 1);
    private static final BlockPos B = new BlockPos(1, 1, 1);
    private static final BlockPos C = new BlockPos(2, 1, 1);

    @GameTest(template = "phase2")
    public static void allChargeCartAndGrenadeRecipesAreInstalled(GameTestHelper test) {
        int blocks = 0;
        int carts = 0;
        int projectiles = 0;
        for (var payload : Payload.values()) {
            if (payload.hasBlock()) {
                blocks++;
                carts++;
                assertRecipe(test, payload.id + "_tnt");
                assertRecipe(test, payload.id + "_tnt_minecart");
                test.assertTrue(EnthalpyExplosives.cart(payload).create(test.getLevel()).getDisplayBlockState()
                        .is(EnthalpyExplosives.block(payload)), "A distinct cart must carry its own charge model");
            }
            projectiles++;
            assertRecipe(test, payload.id + "_grenade");
        }
        assertRecipe(test, "detonator");
        test.assertTrue(blocks == 10 && carts == 10 && projectiles == 11, "Validate the full release roles");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "payloadSignals", timeoutTicks = 275)
    public static void remoteLinksPersistAndBothFieldsExpireWithoutChangingReceivers(GameTestHelper test) {
        test.setBlock(A, EnthalpyExplosives.block(Payload.GLOWSTONE));
        test.setBlock(B, EnthalpyExplosives.block(Payload.REDSTONE));
        test.setBlock(C, Blocks.REDSTONE_LAMP);
        var level = test.getLevel();
        for (var relative : List.of(A, B, C)) {
            level.setBlockAndUpdate(test.absolutePos(relative.below()), Blocks.STONE.defaultBlockState());
        }
        var player = InnovationEquipmentTest.player(test);
        var stack = EnthalpyExplosives.DETONATOR.toStack();
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            for (var charge : List.of(A, B)) {
                var pos = test.absolutePos(charge);
                var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .49, 0), Direction.UP, pos, false);
                test.assertTrue(player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit).consumesAction(),
                        "The detonator must bind through normal use on a charge");
            }
            var synced = InnovationEquipmentTest.reload(test, stack);
            test.assertTrue(synced.get(EnthalpyExplosives.REMOTE_TARGETS).locations().size() == 2,
                    "Both dimensional positions must persist");
            player.setItemInHand(InteractionHand.MAIN_HAND, synced);
            player.setShiftKeyDown(true);
            test.assertTrue(synced.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                            && !synced.has(EnthalpyExplosives.REMOTE_TARGETS),
                    "Remote activation must spend exactly the two loaded links");
            test.assertTrue(level.getEntitiesOfClass(PayloadTnt.class, new AABB(test.absolutePos(B)).inflate(3)).size() == 2,
                    "Both charges must be primed once");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        test.runAfterDelay(40, () -> {
            test.assertTrue(level.getBlockState(test.absolutePos(C)).getValue(RedstoneLampBlock.LIT),
                    "The redstone pulse must temporarily turn on a real lamp");
            test.assertTrue(nodeCount(test, A, EnthalpyExplosives.RADIANCE.get()) > 0, "The radiant field must place light nodes");
            test.runAfterDelay(202, () -> {
                test.assertTrue(level.getBlockState(test.absolutePos(C)).is(Blocks.REDSTONE_LAMP)
                                && !level.getBlockState(test.absolutePos(C)).getValue(RedstoneLampBlock.LIT)
                                && nodeCount(test, B, EnthalpyExplosives.SIGNAL.get()) == 0
                                && nodeCount(test, A, EnthalpyExplosives.RADIANCE.get()) == 0,
                        "Every checked temporary node must disappear and the receiver must return to its previous state");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "payloadCart", timeoutTicks = 120)
    public static void dispenserAndPoweredRailPrimeTheGlacialCartAndReloadRetainsItsFuse(GameTestHelper test) {
        var level = test.getLevel();
        var cartPos = test.absolutePos(B);
        var launchPos = cartPos.west();
        level.setBlockAndUpdate(cartPos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(cartPos, Blocks.ACTIVATOR_RAIL.defaultBlockState());
        var water = test.absolutePos(C);
        level.setBlockAndUpdate(water.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(launchPos, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        ((DispenserBlockEntity) level.getBlockEntity(launchPos)).setItem(0, new ItemStack(EnthalpyExplosives.cartItem(Payload.ICE)));
        level.setBlockAndUpdate(launchPos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        test.runAfterDelay(10, () -> {
            var cart = level.getEntitiesOfClass(PayloadCart.class, new AABB(cartPos).inflate(2)).getFirst();
            test.assertTrue(cart.getFuse() > 0 && cart.isPrimed()
                            && ((DispenserBlockEntity) level.getBlockEntity(launchPos)).getItem(0).isEmpty(),
                    "A single dispensed cart must be armed by the native activator rail");
            var tag = new CompoundTag();
            test.assertTrue(cart.save(tag), "The primed entity must write its registry identity and positive fuse");
            int fuse = cart.getFuse();
            cart.discard();
            var restored = (PayloadCart) EntityType.loadEntityRecursive(tag, level, entity -> entity);
            test.assertTrue(restored != null && restored.getFuse() == fuse && level.addFreshEntity(restored),
                    "Recreating the entity from NBT must continue the same fuse");
            test.runAfterDelay(fuse + 4, () -> {
                test.assertTrue(restored.isRemoved() && level.getBlockState(water).is(Blocks.FROSTED_ICE),
                        "The reloaded cart must fire its own glacial effect only when the fuse expires");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "payloadCrop", timeoutTicks = 55)
    public static void thrownPhytoGrenadeCanActuallyGrowACrop(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = test.absolutePos(B);
        var chunk = new ChunkPos(anchor);
        var pos = new BlockPos(chunk.getMinBlockX() + 7, anchor.getY() + 254, chunk.getMinBlockZ() + 7);
        for (var ground : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, -1, 2))) {
            level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(pos.below().east(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        level.setBlockAndUpdate(pos, Blocks.WHEAT.defaultBlockState());
        level.setBlockAndUpdate(pos.above(3), Blocks.SEA_LANTERN.defaultBlockState());
        var player = InnovationEquipmentTest.player(test);
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
        player.setXRot(75F);
        player.setYRot(180F);
        var grenade = new ItemStack(EnthalpyExplosives.grenade(Payload.PHYTO));
        player.setItemInHand(InteractionHand.MAIN_HAND, grenade);
        try {
            test.assertTrue(grenade.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction()
                    && grenade.isEmpty(), "Normal use must throw and consume the actual grenade");
            test.runAfterDelay(20, () -> {
                try {
                    var crop = level.getBlockState(pos);
                    var projectiles = level.getEntitiesOfClass(PayloadGrenade.class, new AABB(pos).inflate(7));
                    test.assertTrue(crop.is(Blocks.WHEAT) && crop.getValue(CropBlock.AGE) >= 2 && projectiles.isEmpty(),
                            "Projectile impact must grow the wheat and remove the projectile; crop: " + crop + ", flying: " + projectiles.size());
                    test.succeed();
                } finally {
                    level.getServer().getPlayerList().remove(player);
                }
            });
        } catch (RuntimeException failure) {
            level.getServer().getPlayerList().remove(player);
            throw failure;
        }
    }

    @GameTest(template = "phase2", batch = "payloadMining")
    public static void tectonicChargeClearsRockAndLeavesABlockEntityIntact(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(B);
        level.setBlockAndUpdate(center.below(), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(center.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(center.west(), Blocks.CHEST.defaultBlockState());
        var bomb = fuse(test, Payload.EARTH, center);
        test.runAfterDelay(5, () -> {
            test.assertTrue(bomb.isRemoved() && level.isEmptyBlock(center.east())
                    && level.getBlockState(center.west()).is(Blocks.CHEST)
                    && level.getBlockState(center.below()).is(Blocks.OBSIDIAN), "Only permitted terrain must be removed");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "payloadEntity", timeoutTicks = 60)
    public static void enderFieldSuppressesEndermiteAndSlimeAddsBounce(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(B);
        level.setBlockAndUpdate(center.below(), Blocks.STONE.defaultBlockState());
        var mite = spawnMob(level, EntityType.ENDERMITE, center.east());
        var pig = spawnMob(level, EntityType.PIG, center.west());
        fuse(test, Payload.ENDER, center);
        fuse(test, Payload.SLIME, center);
        test.runAfterDelay(6, () -> {
            var fields = level.getEntitiesOfClass(AreaEffectCloud.class, new AABB(center).inflate(3));
            test.assertTrue(fields.stream().anyMatch(cloud -> cloud.getRadius() == 9)
                            && (!mite.isAlive() || mite.hasEffect(EnthalpyExplosives.DISRUPTED))
                            && pig.hasEffect(EnthalpyExplosives.BOUNCING),
                    "Ender cloud and slime effects must reach their actual living targets");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "payloadLightning", timeoutTicks = 50)
    public static void infernoAndFulminatingChargesUseNativeFireAndLightning(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(B);
        level.setBlockAndUpdate(center.below(), Blocks.STONE.defaultBlockState());
        for (var p : List.of(center.east(), center.west())) {
            level.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
        }
        var pig = spawnMob(level, EntityType.PIG, center.east());
        fuse(test, Payload.FIRE, center);
        fuse(test, Payload.LIGHTNING, center);
        test.runAfterDelay(4, () -> {
            test.assertTrue((pig.isOnFire() || !pig.isAlive())
                            && !level.getEntitiesOfClass(LightningBolt.class, new AABB(center).inflate(12)).isEmpty(),
                    "Inferno must ignite a mob and fulminating must spawn a native lightning entity");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "payloadIndustrial", timeoutTicks = 55)
    public static void industrialChargeUsesNativeDetonationAndConsumesItsOwnEntity(GameTestHelper test) {
        var level = test.getLevel();
        var center = test.absolutePos(B);
        level.setBlockAndUpdate(center.below(), Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(center.east(), Blocks.WHITE_WOOL.defaultBlockState());
        var nuke = fuse(test, Payload.NUKE, center);
        test.runAfterDelay(6, () -> {
            test.assertTrue(nuke.isRemoved() && level.isEmptyBlock(center.east())
                    && level.getBlockState(center.below()).is(Blocks.OBSIDIAN)
                    && level.getEntitiesOfClass(PayloadTnt.class, new AABB(center).inflate(4)).isEmpty(),
                    "The industrial charge must resolve one native blast, respect blast resistance and remove itself");
            test.succeed();
        });
    }

    private static int nodeCount(GameTestHelper test, BlockPos relative, Block node) {
        var center = test.absolutePos(relative);
        int count = 0;
        for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 2, 1))) {
            if (test.getLevel().getBlockState(pos).is(node)) {
                count++;
            }
        }
        return count;
    }

    private static PayloadTnt fuse(GameTestHelper test, Payload payload, BlockPos absolute) {
        var tnt = EnthalpyExplosives.primed(payload).create(test.getLevel());
        tnt.setPos(Vec3.atBottomCenterOf(absolute).add(0, .05, 0));
        tnt.setFuse(1);
        test.getLevel().addFreshEntity(tnt);
        return tnt;
    }

    private static <T extends Mob> T spawnMob(ServerLevel level, EntityType<T> type, BlockPos pos) {
        var entity = type.create(level);
        entity.setNoAi(true);
        entity.setPos(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(entity);
        return entity;
    }

    private static void assertRecipe(GameTestHelper test, String id) {
        test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:explosives/" + id)).isPresent(),
                "Recipe is required for " + id);
    }
}
