package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.elemental.ElementKind;
import dev.mekenthalpy.elemental.ElementalBolt;
import dev.mekenthalpy.elemental.EnthalpyElementals;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.api.security.SecurityMode;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ElementalFieldToolsTest {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", batch = "fieldToolsEarth")
    public static void earthChargeDropsOneBlockAndRespectsTheNativeBreakEvent(GameTestHelper test) {
        var world = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var pos = test.absolutePos(CENTER);
        var charge = new ItemStack(EnthalpyElementals.charge(ElementKind.BASALZ), 2);
        try {
            test.setBlock(CENTER, Blocks.STONE);
            Consumer<BlockEvent.BreakEvent> deny = event -> {
                if (event.getPos().equals(pos) && event.getPlayer() == player) {
                    event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(deny);
            try {
                test.assertTrue(!use(player, charge, pos, Direction.UP) && world.getBlockState(pos).is(Blocks.STONE)
                                && charge.getCount() == 2 && drops(world, pos) == 0,
                        "A denied break must produce no loot and keep both charges");
            } finally {
                NeoForge.EVENT_BUS.unregister(deny);
            }
            test.assertTrue(use(player, charge, pos, Direction.UP) && world.isEmptyBlock(pos) && charge.getCount() == 1
                            && drops(world, pos) == 1,
                    "Native right click must spend exactly one charge and drop one cobblestone");
            test.setBlock(CENTER, Blocks.BEDROCK);
            test.assertTrue(!use(player, charge, pos, Direction.UP) && charge.getCount() == 1 && world.getBlockState(pos).is(Blocks.BEDROCK),
                    "An unbreakable block must remain unchanged");
            test.setBlock(CENTER, Blocks.FURNACE);
            player.setShiftKeyDown(true);
            test.assertTrue(!use(player, charge, pos, Direction.UP) && charge.getCount() == 1 && world.getBlockState(pos).is(Blocks.FURNACE),
                    "A block entity must remain in the world with its inventory");
            test.succeed();
        } finally {
            world.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "fieldToolsIce", timeoutTicks = 185)
    public static void iceChargeRollsBackDeniedPlacementAndRestoresCooledLava(GameTestHelper test) {
        var world = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var anchor = test.absolutePos(CENTER);
        var water = anchor.west();
        var lava = anchor.east();
        var campfire = anchor.north();
        var charge = new ItemStack(EnthalpyElementals.charge(ElementKind.BLIZZ), 4);
        try {
            world.setBlockAndUpdate(anchor, Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            test.assertTrue(!use(player, charge, anchor, Direction.WEST) && charge.getCount() == 4,
                    "Flowing water must not be converted into a source");
            world.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
            Consumer<BlockEvent.EntityPlaceEvent> deny = event -> {
                if (event.getPos().equals(water) && event.getEntity() == player) {
                    event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(deny);
            try {
                test.assertTrue(!use(player, charge, anchor, Direction.WEST) && charge.getCount() == 4 && world.getFluidState(water).isSource(),
                        "The actual placement hook must roll back both the block and charge on denial");
            } finally {
                NeoForge.EVENT_BUS.unregister(deny);
            }
            test.assertTrue(use(player, charge, anchor, Direction.WEST) && world.getBlockState(water).is(Blocks.FROSTED_ICE),
                    "A water source must become temporary ice by default");
            for (var direction : Direction.Plane.HORIZONTAL) {
                world.setBlockAndUpdate(lava.relative(direction), Blocks.STONE.defaultBlockState());
            }
            world.setBlockAndUpdate(lava.below(), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
            test.assertTrue(use(player, charge, anchor, Direction.EAST) && world.getBlockState(lava).is(EnthalpyElementals.COOLED_LAVA.get()),
                    "A lava source must become a scheduled temporary block");
            world.setBlockAndUpdate(campfire, Blocks.CAMPFIRE.defaultBlockState());
            test.assertTrue(use(player, charge, campfire, Direction.UP) && !world.getBlockState(campfire).getValue(BlockStateProperties.LIT)
                            && use(player, charge, anchor, Direction.UP) && world.getBlockState(anchor.above()).is(Blocks.SNOW)
                            && charge.isEmpty(),
                    "Extinguishing the campfire and placing snow must each spend one charge");
        } finally {
            world.getServer().getPlayerList().remove(player);
        }
        test.runAfterDelay(60, () -> test.assertTrue(world.getBlockState(lava).is(EnthalpyElementals.COOLED_LAVA.get()),
                "Cooled lava must not melt before its own scheduled tick"));
        test.runAfterDelay(130, () -> {
            test.assertTrue(world.getBlockState(lava).is(Blocks.LAVA) && world.getFluidState(lava).isSource(),
                    "The scheduled block tick must restore precisely one lava source");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "fieldToolsLightning")
    public static void lightningChargePowersTheRodAndSpendsOnlyWhenExposed(GameTestHelper test) {
        var world = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var column = test.absolutePos(CENTER);
        // Other tests can leave blocks above the template. Start above the actual column surface.
        int surface = world.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
        var rod = column.atY(Math.max(column.getY(), surface + 2));
        var charge = new ItemStack(EnthalpyElementals.charge(ElementKind.BLITZ), 2);
        for (var support : List.of(rod.below(), rod.east(2).below(), rod.south().below())) {
            world.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        }
        world.setBlockAndUpdate(rod, Blocks.LIGHTNING_ROD.defaultBlockState());
        world.setBlockAndUpdate(rod.above(3), Blocks.STONE.defaultBlockState());
        test.assertTrue(!use(player, charge, rod, Direction.UP) && charge.getCount() == 2, "A solid roof must prevent the strike");
        world.removeBlock(rod.above(3), false);
        for (int tick = 0; tick < 61; tick++) {
            player.tick();
        }
        test.runAfterDelay(6, () -> {
            player.setPos(rod.getX() + 2.5, rod.getY(), rod.getZ() + 0.5);
            float health = player.getHealth();
            var creeper = EntityType.CREEPER.create(world);
            creeper.setNoAi(true);
            creeper.setPos(Vec3.atBottomCenterOf(rod.south()));
            test.assertTrue(world.addFreshEntity(creeper), "The open-air fixture must contain a real creeper");
            var spawned = new AtomicInteger();
            Consumer<EntityJoinLevelEvent> watch = event -> {
                if (event.getLevel() == world && event.getEntity() instanceof LightningBolt bolt && bolt.getCause() == player) {
                    spawned.incrementAndGet();
                }
            };
            NeoForge.EVENT_BUS.addListener(watch);
            try {
                boolean invoked = use(player, charge, rod, Direction.UP);
                test.assertTrue(invoked && charge.getCount() == 1 && spawned.get() == 1,
                        "A valid use must produce one attributed bolt. Invoked=" + invoked + ", sky=" + world.canSeeSky(rod.above())
                                + ", surface=" + world.getHeight(Heightmap.Types.MOTION_BLOCKING, rod.getX(), rod.getZ())
                                + ", target=" + rod.above().getY() + ", charges=" + charge.getCount() + ", spawned=" + spawned.get());
            } catch (RuntimeException failure) {
                world.getServer().getPlayerList().remove(player);
                throw failure;
            } finally {
                NeoForge.EVENT_BUS.unregister(watch);
            }
            test.runAfterDelay(4, () -> {
                try {
                    test.assertTrue(creeper.isPowered() && world.getBlockState(rod).getValue(BlockStateProperties.POWERED)
                                    && player.getHealth() == health && !player.isOnFire(),
                            "The bolt must affect the rod and nearby mob while sparing its caster");
                    test.succeed();
                } finally {
                    world.getServer().getPlayerList().remove(player);
                }
            });
        });
    }

    @GameTest(template = "phase2", batch = "fieldToolsDispenser")
    public static void allThreeRecipesAndRealDispensersUseExistingElementalBolts(GameTestHelper test) {
        var world = test.getLevel();
        var slots = new EnumMap<ElementKind, DispenserBlockEntity>(ElementKind.class);
        var spawned = new EnumMap<ElementKind, Integer>(ElementKind.class);
        var bounds = new AABB(test.absolutePos(CENTER).above(6)).inflate(4, 12, 4);
        Consumer<EntityJoinLevelEvent> watch = event -> {
            if (event.getLevel() == world && event.getEntity() instanceof ElementalBolt bolt && bounds.contains(bolt.position())) {
                spawned.merge(bolt.kind(), 1, Integer::sum);
            }
        };
        for (var kind : ElementKind.values()) {
            var charge = EnthalpyElementals.charge(kind);
            var recipeId = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "portables/" + switch (kind) {
                case BASALZ -> "earth_charge";
                case BLIZZ -> "ice_charge";
                case BLITZ -> "lightning_charge";
            });
            var recipe = world.getRecipeManager().byKey(recipeId).orElseThrow().value();
            test.assertTrue(ItemStack.matches(recipe.getResultItem(world.registryAccess()), new ItemStack(charge, 3)),
                    "Each charge needs a survival recipe yielding exactly three");
            var pos = test.absolutePos(CENTER.above(3 + 4 * kind.ordinal()));
            world.setBlockAndUpdate(pos, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
            var dispenser = (DispenserBlockEntity) world.getBlockEntity(pos);
            dispenser.setItem(0, new ItemStack(charge, 2));
            slots.put(kind, dispenser);
        }
        NeoForge.EVENT_BUS.addListener(watch);
        for (var dispenser : slots.values()) {
            world.setBlockAndUpdate(dispenser.getBlockPos().west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        }
        test.runAfterDelay(12, () -> {
            try {
                for (var kind : ElementKind.values()) {
                    int remaining = slots.get(kind).getItem(0).getCount();
                    test.assertTrue(remaining == 1 && spawned.getOrDefault(kind, 0) == 1,
                            "Dispenser must spend one charge per projectile. Element=" + kind + ", remaining=" + remaining + ", spawned=" + spawned);
                }
                test.succeed();
            } finally {
                NeoForge.EVENT_BUS.unregister(watch);
            }
        });
    }

    @GameTest(template = "phase2", batch = "fieldToolsLock")
    public static void signalumLockAssignsNativeOwnershipOnceAndSavesIt(GameTestHelper test) {
        var world = test.getLevel();
        var owner = InnovationEquipmentTest.player(test);
        var other = InnovationEquipmentTest.player(test);
        var charged = PortableEquipment.SIGNALUM_LOCK.toStack(2);
        var spare = PortableEquipment.SIGNALUM_LOCK.toStack();
        try {
            var nativePos = test.absolutePos(CENTER);
            var addOnPos = nativePos.east();
            world.setBlockAndUpdate(nativePos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
            world.setBlockAndUpdate(addOnPos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState());
            var api = IBlockSecurityUtils.INSTANCE;
            for (var pos : List.of(nativePos, addOnPos)) {
                var security = api.securityCapability(world, pos);
                test.assertTrue(security != null && security.getOwnerUUID() == null && use(owner, charged, pos, Direction.UP)
                                && owner.getUUID().equals(security.getOwnerUUID()) && security.getSecurityMode() == SecurityMode.PUBLIC,
                        "The lock must assign native public ownership to previously unowned equipment");
                security.setSecurityMode(SecurityMode.PRIVATE);
                use(other, spare, pos, Direction.UP);
                test.assertTrue(spare.getCount() == 1 && owner.getUUID().equals(security.getOwnerUUID()) && !api.canAccess(other, world, pos),
                        "Another player cannot reclaim it or bypass the native security mode");
                var blockEntity = world.getBlockEntity(pos);
                var restored = BlockEntity.loadStatic(pos, world.getBlockState(pos), blockEntity.saveWithFullMetadata(world.registryAccess()), world.registryAccess());
                var reloaded = api.securityCapability(world, pos, world.getBlockState(pos), restored);
                test.assertTrue(reloaded != null && owner.getUUID().equals(reloaded.getOwnerUUID()) && reloaded.getSecurityMode() == SecurityMode.PRIVATE,
                        "Ownership and mode must be restored by the original device NBT");
            }
            test.assertTrue(charged.isEmpty(), "Each successful claim must use exactly one lock");
            test.succeed();
        } finally {
            world.getServer().getPlayerList().remove(owner);
            world.getServer().getPlayerList().remove(other);
        }
    }

    private static boolean use(ServerPlayer player, ItemStack stack, BlockPos pos, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)), face, pos, false);
        return player.gameMode.useItemOn(player, player.serverLevel(), stack, InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    private static int drops(net.minecraft.server.level.ServerLevel world, BlockPos pos) {
        return world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).stream()
                .filter(entity -> entity.getItem().is(Items.COBBLESTONE)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }
}
