package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.rail.RailDockBlock;
import dev.mekenthalpy.rail.RailDockTile;
import dev.mekenthalpy.rail.RailMinecart;
import dev.mekenthalpy.rail.RailTransport;
import dev.mekenthalpy.rail.RailTransport.Cart;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.item.ItemConfigurator.ConfiguratorMode;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import mekanism.common.tile.transmitter.TileEntityUniversalCable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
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
public final class RailIntegrationTest {
    private static final BlockPos CROSS = new BlockPos(1, 1, 1);
    private static final BlockPos DOCK = new BlockPos(2, 1, 1);
    private static final BlockPos WIRE = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", batch = "railCrafting")
    public static void straightAndCrossoverRailRecipesHaveDistinctInputs(GameTestHelper test) {
        var lumium = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("mekenthalpy", "lumium_ingot")).orElseThrow();
        var crossing = RailTransport.track("crossover_rail").asItem();
        assertRailCraft(test, "luminous_rail", 4, Items.RAIL, lumium, Items.AIR);
        assertRailCraft(test, "luminous_crossover_rail", 4, crossing, lumium, Items.AIR);
        assertRailCraft(test, "luminous_rail", 2, Items.RAIL, Items.GLOWSTONE_DUST, Items.COPPER_INGOT);
        assertRailCraft(test, "luminous_crossover_rail", 2, crossing, Items.GLOWSTONE_DUST, Items.COPPER_INGOT);
        assertRailCraft(test, "prismarine_rail", 2, Items.RAIL, Items.PRISMARINE_SHARD, Items.PRISMARINE_CRYSTALS);
        assertRailCraft(test, "prismarine_crossover_rail", 2, crossing, Items.PRISMARINE_SHARD, Items.PRISMARINE_CRYSTALS);
        test.succeed();
    }

    private static void assertRailCraft(GameTestHelper test, String expected, int amount, Item track, Item first, Item second) {
        var level = test.getLevel();
        var input = CraftingInput.of(2, 2, List.of(new ItemStack(track), new ItemStack(track), new ItemStack(first), new ItemStack(second)));
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var result = match.value().assemble(input, level.registryAccess());
        test.assertTrue(result.is(RailTransport.track(expected).asItem()) && result.getCount() == amount,
                "Expected " + amount + " " + expected + " from the native workbench, got " + match.id() + " / " + result);
    }

    @GameTest(template = "phase2")
    public static void nativeConfiguratorTurnsAndDismantlesMkeRails(GameTestHelper test) {
        var level = test.getLevel();
        var base = isolatedTrack(test, 148);
        var player = InnovationEquipmentTest.player(test);
        var wrench = MekanismItems.CONFIGURATOR.asStack();
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        try {
            int index = 0;
            for (String path : List.of("prismarine_crossover_rail", "luminous_powered_rail", "luminous_detector_rail")) {
                var pos = base.above(3 * index++);
                var rail = (BaseRailBlock) RailTransport.track(path);
                boolean wet = path.startsWith("prismarine");
                level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pos, rail.defaultBlockState()
                        .setValue(rail.getShapeProperty(), RailShape.NORTH_SOUTH).setValue(BlockStateProperties.WATERLOGGED, wet));
                player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 1.5);
                var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                wrench.set(MekanismDataComponents.CONFIGURATOR_MODE, ConfiguratorMode.ROTATE);
                test.assertTrue(player.gameMode.useItemOn(player, level, wrench, InteractionHand.MAIN_HAND, hit).consumesAction()
                                && rail.getRailDirection(level.getBlockState(pos), level, pos, null) == RailShape.EAST_WEST
                                && level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED) == wet,
                        "The native rotate mode must turn " + path + " without changing its water");
                wrench.set(MekanismDataComponents.CONFIGURATOR_MODE, ConfiguratorMode.CONFIGURATE_ITEMS);
                player.setShiftKeyDown(true);
                player.gameMode.useItemOn(player, level, wrench, InteractionHand.MAIN_HAND, hit);
                test.assertTrue(level.getBlockState(pos).is(rail), "The configuration mode must leave the rail in place");
                wrench.set(MekanismDataComponents.CONFIGURATOR_MODE, ConfiguratorMode.WRENCH);
                test.assertTrue(player.gameMode.useItemOn(player, level, wrench, InteractionHand.MAIN_HAND, hit).consumesAction()
                                && !level.getBlockState(pos).is(rail)
                                && (wet ? level.getFluidState(pos).isSource() && level.getFluidState(pos).is(FluidTags.WATER)
                                        : level.isEmptyBlock(pos)),
                        "The native wrench must remove only the rail and restore its original fluid state: " + path);
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1),
                        entity -> entity.getItem().is(rail.asItem()));
                test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
                        "Normal drop rules must return the rail once: " + path);
                player.setShiftKeyDown(false);
            }
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 24)
    public static void raisedNeighborsLeaveCrossingsFlatAndBothFastTracksMoveCarts(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = isolatedTrack(test, 155);
        for (String path : List.of("crossover_rail", "prismarine_crossover_rail", "luminous_crossover_rail")) {
            var crossing = (BaseRailBlock) RailTransport.track(path);
            var pos = anchor.above(4);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.east(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.east().above(), Blocks.RAIL.defaultBlockState());
            level.setBlockAndUpdate(pos, crossing.defaultBlockState());
            var state = level.getBlockState(pos);
            test.assertTrue(state.is(crossing) && !state.getValue(crossing.getShapeProperty()).isAscending(),
                    "A crossing placed against a raised rail must keep its real block state flat: " + path);
            anchor = anchor.above(4);
        }

        var start = isolatedTrack(test, 185);
        var luminous = start.above(3);
        var prismarine = start.above(6);
        for (int offset = 0; offset < 4; offset++) {
            lay(level, start.east(offset), Blocks.RAIL, RailShape.EAST_WEST);
            lay(level, luminous.east(offset), RailTransport.track("luminous_rail"), RailShape.EAST_WEST);
            var wet = prismarine.east(offset);
            lay(level, wet, RailTransport.track("prismarine_rail"), RailShape.EAST_WEST);
            level.setBlock(wet, level.getBlockState(wet).setValue(BlockStateProperties.WATERLOGGED, true),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        var vanilla = moving(level, start, new Vec3(.9, 0, 0));
        var glowing = moving(level, luminous, new Vec3(.9, 0, 0));
        var underwater = create(level, Cart.UNDERWATER, prismarine);
        underwater.setDeltaMovement(.9, 0, 0);
        test.runAfterDelay(1, () -> {
            double regularTravel = vanilla.getX() - (start.getX() + .5);
            double luminousTravel = glowing.getX() - (luminous.getX() + .5);
            double underwaterTravel = underwater.getX() - (prismarine.getX() + .5);
            test.assertTrue(Math.abs(regularTravel - .4) < .02 && Math.abs(luminousTravel - .6) < .02
                            && Math.abs(underwaterTravel - .6) < .02 && underwater.isInWater(),
                    "Real minecart travel should match all three track speeds: " + regularTravel + ", " + luminousTravel + ", " + underwaterTravel);
            test.succeed();
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 45)
    public static void allTrackRecipesLoadAndTheCrossingPassesBothAxes(GameTestHelper test) {
        var level = test.getLevel();
        for (String name : List.of("crossover_rail", "prismarine_rail", "prismarine_crossover_rail", "prismarine_powered_rail",
                "prismarine_detector_rail", "prismarine_activator_rail", "luminous_rail", "luminous_crossover_rail",
                "luminous_powered_rail", "luminous_detector_rail", "luminous_activator_rail")) {
            test.assertTrue(RailTransport.track(name).defaultBlockState().is(BlockTags.RAILS)
                            && level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:rail/" + name)).isPresent(),
                    "Every supported rail must join the native tag and have a usable recipe: " + name);
        }
        var center = test.absolutePos(CROSS);
        lay(level, center.west(), Blocks.RAIL, RailShape.EAST_WEST);
        lay(level, center.east(), Blocks.RAIL, RailShape.EAST_WEST);
        lay(level, center.north(), Blocks.RAIL, RailShape.NORTH_SOUTH);
        lay(level, center.south(), Blocks.RAIL, RailShape.NORTH_SOUTH);
        lay(level, center, RailTransport.track("crossover_rail"), RailShape.NORTH_SOUTH);

        var eastbound = moving(level, center.west(), new Vec3(0.37, 0, 0));
        test.runAfterDelay(6, () -> {
            test.assertTrue(eastbound.getX() > center.getX() + 1 && Math.abs(eastbound.getZ() - (center.getZ() + .5)) < .13,
                    "The crossing must take the east-west motion straight through from a north-south block state: " + eastbound.position());
            eastbound.discard();
            var southbound = moving(level, center.north(), new Vec3(0, 0, 0.37));
            test.runAfterDelay(6, () -> {
                test.assertTrue(southbound.getZ() > center.getZ() + 1 && Math.abs(southbound.getX() - (center.getX() + .5)) < .13,
                        "A distinct north-south trip must also cross without turning: " + southbound.position());
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 55)
    public static void underseaTrackRetainsWaterAndTheCartSuppliesAir(GameTestHelper test) {
        var level = test.getLevel();
        var track = test.absolutePos(CROSS);
        var prismarine = (BaseRailBlock) RailTransport.track("prismarine_rail");
        var dry = prismarine.defaultBlockState();
        var wet = dry.setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlockAndUpdate(track.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(track, wet);
        level.setBlockAndUpdate(track.above(), Blocks.WATER.defaultBlockState());
        var cart = create(level, Cart.UNDERWATER, track);
        var rider = InnovationEquipmentTest.player(test);
        rider.setPos(track.getX() + .5, track.getY() + 1, track.getZ() + .8);
        rider.setAirSupply(rider.getMaxAirSupply());
        try {
            test.assertTrue(level.getFluidState(track).isSource()
                            && prismarine.getRailMaxSpeed(wet, level, track, cart) > prismarine.getRailMaxSpeed(dry, level, track, cart)
                            && cart.interact(rider, InteractionHand.MAIN_HAND).consumesAction(),
                    "The waterlogged track must preserve its water and allow mounting a submersible cart");
            test.runAfterDelay(8, () -> {
                try {
                    test.assertTrue(cart.isInWater() && rider.getVehicle() == cart && rider.getAirSupply() >= rider.getMaxAirSupply() - 1,
                            "The mounted rider must remain underwater with a replenished air supply, air=" + rider.getAirSupply());
                    test.assertTrue(((PoweredRailBlock) RailTransport.track("luminous_activator_rail")).isActivatorRail()
                                    && !((PoweredRailBlock) RailTransport.track("luminous_powered_rail")).isActivatorRail(),
                            "Powered and activator track must retain vanilla role separation");
                    test.succeed();
                } finally {
                    level.getServer().getPlayerList().remove(rider);
                }
            });
        } catch (RuntimeException failure) {
            level.getServer().getPlayerList().remove(rider);
            throw failure;
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 160)
    public static void underwaterAirRunsOutAndPersistsThroughReplacement(GameTestHelper test) {
        var level = test.getLevel();
        var track = isolatedTrack(test, 344);
        var dry = track.east(4);
        putAirTrack(level, track, true);
        putAirTrack(level, dry, false);
        var cart = create(level, Cart.UNDERWATER, track);
        var legacy = cart.saveWithoutId(new CompoundTag());
        legacy.remove("rail_air_supply");
        cart.load(legacy);
        test.assertTrue(air(cart) == RailTransport.AIR_CAPACITY, "An older minecart entity must start with one full reserve");
        var low = legacy.copy();
        low.putInt("rail_air_supply", 3);
        cart.load(low);
        var pig = EntityType.PIG.create(level);
        pig.setNoAi(true);
        pig.setPos(Vec3.atBottomCenterOf(track));
        level.addFreshEntity(pig);
        test.assertTrue(pig.startRiding(cart, true), "Mount a living passenger that breathes underwater");

        test.runAfterDelay(13, () -> {
            test.assertTrue(cart.isInWater() && pig.isEyeInFluid(FluidTags.WATER) && air(cart) == 0
                            && pig.getAirSupply() < pig.getMaxAirSupply() - 3,
                    "An exhausted cart stops restoring breath while fully submerged");
            pig.stopRiding();
            pig.discard();
            var snapshot = new CompoundTag();
            cart.save(snapshot);
            var restored = (RailMinecart) EntityType.loadEntityRecursive(snapshot, level, entity -> entity);
            test.assertTrue(restored != null && air(restored) == 0, "A serialized cart must read back the exact empty reserve");
            restored.discard();
            cart.destroy(Cart.UNDERWATER.item());
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(track).inflate(2), entity -> entity.getItem().is(Cart.UNDERWATER.item()));
            test.assertTrue(drops.size() == 1, "Dismantling must yield one item for the empty cart");
            var stack = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            var player = InnovationEquipmentTest.player(test);
            try {
                player.setPos(Vec3.atBottomCenterOf(track.east()));
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var hit = new BlockHitResult(Vec3.atCenterOf(track), Direction.UP, track, false);
                test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction() && stack.isEmpty(),
                        "The dismantled cart must place exactly once through its normal item path");
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            var replaced = level.getEntitiesOfClass(RailMinecart.class, new AABB(track), entity -> entity.isAlive()).getFirst();
            test.assertTrue(air(replaced) == 0, "Dismantling and replacing underwater must preserve the depleted reserve");
            replaced.setPos(dry.getX() + .5, dry.getY() + .0625, dry.getZ() + .5);
            test.runAfterDelay(5, () -> test.assertTrue(air(replaced) == 200, "Dry track must replenish 40 units per tick"));
            test.runAfterDelay(128, () -> {
                test.assertTrue(air(replaced) == RailTransport.AIR_CAPACITY, "Refilling stops at the original 4,800-unit limit");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 90)
    public static void respirationIsAvailableNativelyAndExtendsSubmergedTravel(GameTestHelper test) {
        var level = test.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var respiration = registry.getHolderOrThrow(Enchantments.RESPIRATION);
        var table = isolatedTrack(test, 353);
        level.setBlockAndUpdate(table, Blocks.ENCHANTING_TABLE.defaultBlockState());
        for (var pos : BlockPos.betweenClosed(table.offset(-2, 0, -2), table.offset(2, 0, 2))) {
            if (Math.abs(pos.getX() - table.getX()) == 2 || Math.abs(pos.getZ() - table.getZ()) == 2) {
                level.setBlockAndUpdate(pos, Blocks.BOOKSHELF.defaultBlockState());
            }
        }
        var player = InnovationEquipmentTest.player(test);
        var base = new ItemStack(Cart.UNDERWATER.item());
        ItemStack fitted;
        try {
            player.setPos(Vec3.atBottomCenterOf(table));
            player.giveExperienceLevels(35);
            var access = ContainerLevelAccess.create(level, table);
            var menu = new EnchantmentMenu(41, player.getInventory(), access);
            player.containerMenu = menu;
            menu.getSlot(0).set(base.copy());
            menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
            test.assertTrue(menu.enchantClue[2] >= 0 && menu.clickMenuButton(player, 2)
                            && EnchantmentHelper.getItemEnchantmentLevel(respiration, menu.getSlot(0).getItem()) > 0,
                    "Apply Respiration through the vanilla enchanting table");
            player.closeContainer();

            level.setBlockAndUpdate(table, Blocks.ANVIL.defaultBlockState());
            var anvil = new AnvilMenu(42, player.getInventory(), access);
            player.containerMenu = anvil;
            anvil.getSlot(0).set(base.copy());
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(respiration, 3)));
            fitted = anvil.getSlot(2).getItem().copy();
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(respiration, fitted) == 3,
                    "Use the original Anvil menu to create a Respiration III cart");

            var track = table.above(5);
            var second = track.east(4);
            putAirTrack(level, track, true);
            putAirTrack(level, second, true);
            player.setPos(Vec3.atBottomCenterOf(second.east()));
            player.setItemInHand(InteractionHand.MAIN_HAND, fitted);
            var hit = new BlockHitResult(Vec3.atCenterOf(second), Direction.UP, second, false);
            test.assertTrue(fitted.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Place the actually enchanted item while submerged");
            var boosted = level.getEntitiesOfClass(RailMinecart.class, new AABB(second)).getFirst();
            var normal = create(level, Cart.UNDERWATER, track);
            for (var cart : List.of(normal, boosted)) {
                cart.getRandom().setSeed(234L);
                var pig = EntityType.PIG.create(level);
                pig.setNoAi(true);
                pig.setPos(cart.position());
                level.addFreshEntity(pig);
                pig.startRiding(cart, true);
            }
            test.runAfterDelay(58, () -> {
                int normalUsed = RailTransport.AIR_CAPACITY - air(normal);
                int enchantedUsed = RailTransport.AIR_CAPACITY - air(boosted);
                test.assertTrue(normalUsed > 45 && enchantedUsed > 0 && enchantedUsed < normalUsed / 2,
                        "The real Respiration III cart must spend substantially less air for the same submerged time");
                test.succeed();
            });
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 45)
    public static void dockIgnoresDetectorAboveButReversesFromExternalRedstone(GameTestHelper test) {
        var level = test.getLevel();
        var track = isolatedTrack(test, 348);
        var pos = track.below();
        level.setBlockAndUpdate(pos, RailTransport.DOCK.get().defaultBlockState());
        level.setBlockAndUpdate(track, RailTransport.track("luminous_detector_rail").defaultBlockState());
        var dock = (RailDockTile) level.getBlockEntity(pos);
        dock.energy().receiveEnergy(4_000, false);
        dock.energy().receiveEnergy(3_500, false);
        var cart = create(level, Cart.ENERGY, track);
        test.runAfterDelay(7, () -> {
            test.assertTrue(level.getBlockState(track).getValue(BlockStateProperties.POWERED) && level.hasSignal(track, Direction.UP)
                            && cart.energy().getEnergyStored() == 7_500 && dock.energy().getEnergyStored() == 0,
                    "A live detector above the dock must not reverse its loading direction");
            level.setBlockAndUpdate(pos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            test.runAfterDelay(4, () -> {
                test.assertTrue(cart.energy().getEnergyStored() == 0 && dock.energy().getEnergyStored() == 7_500,
                        "A real signal at the lower control face must reverse the direction without losing energy");
                level.removeBlock(pos.below(), false);
                test.runAfterDelay(4, () -> {
                    test.assertTrue(cart.energy().getEnergyStored() == 7_500 && dock.energy().getEnergyStored() == 0,
                            "After power is removed the originally selected loading direction must resume");
                    test.succeed();
                });
            });
        });
    }

    private static BlockPos isolatedTrack(GameTestHelper test, int height) {
        var chunk = new net.minecraft.world.level.ChunkPos(test.absolutePos(CROSS));
        return new BlockPos(chunk.getMinBlockX() + 5, test.absolutePos(CROSS).getY() + height, chunk.getMinBlockZ() + 5);
    }

    private static void putAirTrack(ServerLevel level, BlockPos pos, boolean submerged) {
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        if (submerged) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int y = 0; y < 3; y++) {
                    level.setBlockAndUpdate(pos.relative(side).above(y), Blocks.GLASS.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(pos, RailTransport.track("prismarine_rail").defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, submerged));
        if (submerged) {
            level.setBlockAndUpdate(pos.above(), Blocks.WATER.defaultBlockState());
            level.setBlockAndUpdate(pos.above(2), Blocks.WATER.defaultBlockState());
        }
    }

    private static int air(RailMinecart cart) {
        return cart.saveWithoutId(new CompoundTag()).getInt("rail_air_supply");
    }

    @GameTest(template = "phase2", timeoutTicks = 45)
    public static void detectorAndActivatorRailsUseTheNativeRedstoneCycle(GameTestHelper test) {
        var level = test.getLevel();
        var anchor = test.absolutePos(CROSS);
        var chunk = new net.minecraft.world.level.ChunkPos(anchor);
        var detectorPos = new BlockPos(chunk.getMinBlockX() + 5, anchor.getY() + 174, chunk.getMinBlockZ() + 7);
        var activatorPos = detectorPos.east(5);
        level.setBlockAndUpdate(detectorPos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(activatorPos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(detectorPos, RailTransport.track("prismarine_detector_rail").defaultBlockState());
        level.setBlockAndUpdate(activatorPos, RailTransport.track("luminous_activator_rail").defaultBlockState());
        level.updateNeighborsAt(activatorPos.below(), Blocks.REDSTONE_BLOCK);
        var marker = create(level, Cart.ENERGY, detectorPos);
        var passengerCart = create(level, Cart.UNDERWATER, activatorPos);
        var rider = InnovationEquipmentTest.player(test);
        rider.setPos(Vec3.atBottomCenterOf(activatorPos.south()));
        test.assertTrue(passengerCart.interact(rider, InteractionHand.MAIN_HAND).consumesAction()
                && rider.getVehicle() == passengerCart, "Rider must actually board the cart before the redstone tick");
        test.runAfterDelay(5, () -> {
            try {
                test.assertTrue(level.getBlockState(detectorPos).getValue(BlockStateProperties.POWERED)
                                && level.getBlockState(activatorPos).getValue(BlockStateProperties.POWERED) && !rider.isPassenger(),
                        "A detected cart must assert a signal and a separately powered activator must eject the rider");
                marker.discard();
                test.runAfterDelay(23, () -> {
                    test.assertTrue(!level.getBlockState(detectorPos).getValue(BlockStateProperties.POWERED),
                            "Detection must clear after the cart leaves");
                    test.succeed();
                });
            } finally {
                level.getServer().getPlayerList().remove(rider);
            }
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 120)
    public static void theNativeCableLoadsAndUnloadsAnEnergyCartWithoutLoss(GameTestHelper test) {
        var level = test.getLevel();
        var dock = setupDock(test);
        var cart = create(level, Cart.ENERGY, dock.getBlockPos().above());
        var feed = test.absolutePos(WIRE.west());
        var pipe = test.absolutePos(WIRE);
        level.setBlockAndUpdate(feed, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) level.getBlockEntity(feed);
        var config = cube.getConfig().getConfig(TransmissionType.ENERGY);
        for (var side : RelativeSide.values()) {
            config.setDataType(DataType.OUTPUT, side);
            cube.getConfig().sideChanged(TransmissionType.ENERGY, side);
        }
        config.setEjecting(true);
        cube.getEnergyContainer().setEnergy(16_000);
        level.setBlockAndUpdate(pipe, MekanismBlocks.BASIC_UNIVERSAL_CABLE.get().defaultBlockState());
        var cable = (TileEntityUniversalCable) level.getBlockEntity(pipe);

        test.runAfterDelay(45, () -> {
            test.assertTrue(cube.getEnergyContainer().getEnergy() == 0 && dock.energy().getEnergyStored() == 0
                            && cart.energy().getEnergyStored() == 6_400,
                    "The actual MEK network must load all 16000 J as 6400 FE");
            for (var side : RelativeSide.values()) {
                config.setDataType(DataType.INPUT, side);
                cube.getConfig().sideChanged(TransmissionType.ENERGY, side);
            }
            config.setEjecting(false);
            level.invalidateCapabilities(feed);
            cable.getTransmitter().setConnectionTypeRaw(Direction.EAST, ConnectionType.PULL);
            cable.getTransmitter().onModeChange(Direction.EAST);
            cable.getTransmitter().refreshConnections();
            level.setBlockAndUpdate(dock.getBlockPos(), dock.getBlockState().setValue(RailDockBlock.UNLOAD, true));
        });
        test.runAfterDelay(100, () -> {
            test.assertTrue(cart.energy().getEnergyStored() == 0 && dock.energy().getEnergyStored() == 0
                            && cube.getEnergyContainer().getEnergy() == 16_000,
                    "Reverse cargo must return through the native cable, got cart " + cart.energy().getEnergyStored()
                            + ", dock " + dock.energy().getEnergyStored() + ", cube " + cube.getEnergyContainer().getEnergy());
            test.succeed();
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 110)
    public static void theNativeMechanicalPipeLoadsAndUnloadsOnlyMatchingLiquid(GameTestHelper test) {
        var level = test.getLevel();
        var dock = setupDock(test);
        var cart = create(level, Cart.FLUID, dock.getBlockPos().above());
        var pipe = test.absolutePos(WIRE);
        var feed = pipe.above();
        level.setBlockAndUpdate(feed, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var source = (TileEntityFluidTank) level.getBlockEntity(feed);
        source.fluidTank.setStack(new FluidStack(Fluids.WATER, 2_400));
        level.setBlockAndUpdate(pipe, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipeTile = (TileEntityMechanicalPipe) level.getBlockEntity(pipe);
        pipeTile.getTransmitter().setConnectionTypeRaw(Direction.UP, ConnectionType.PULL);
        cart.tank().fill(new FluidStack(Fluids.LAVA, 1), FluidAction.EXECUTE);

        test.runAfterDelay(30, () -> {
            test.assertTrue(cart.tank().getFluid().is(Fluids.LAVA) && cart.tank().getFluidAmount() == 1
                            && dock.tank().getFluidAmount() == 2_400 && source.fluidTank.isEmpty(),
                    "A cart carrying lava must reject the full water load while the pipe still fills the dock");
            cart.tank().drain(1, FluidAction.EXECUTE);
            test.runAfterDelay(8, () -> {
                test.assertTrue(cart.tank().getFluidAmount() == 2_400 && dock.tank().isEmpty(),
                        "After removing the incompatible liquid the parked cart must accept all water");
                pipeTile.getTransmitter().setConnectionTypeRaw(Direction.UP, ConnectionType.NORMAL);
                pipeTile.getTransmitter().setConnectionTypeRaw(Direction.EAST, ConnectionType.PULL);
                pipeTile.getTransmitter().onModeChange(Direction.UP);
                pipeTile.getTransmitter().onModeChange(Direction.EAST);
                pipeTile.getTransmitter().refreshConnections();
                level.setBlockAndUpdate(dock.getBlockPos(), dock.getBlockState().setValue(RailDockBlock.UNLOAD, true));
                test.runAfterDelay(55, () -> {
                    test.assertTrue(cart.tank().isEmpty() && dock.tank().isEmpty() && source.fluidTank.getFluidAmount() == 2_400,
                            "Exactly 2400 mB must return through the same pipe, got cart " + cart.tank().getFluidAmount()
                                    + ", dock " + dock.tank().getFluidAmount() + ", tank " + source.fluidTank.getFluidAmount());
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 90)
    public static void cartCapsuleSurvivesDispenserPlacementEntityReadbackAndOneDrop(GameTestHelper test) {
        var level = test.getLevel();
        var rails = test.absolutePos(CROSS);
        lay(level, rails, RailTransport.track("prismarine_rail"), RailShape.EAST_WEST);
        var launcher = rails.west();
        level.setBlockAndUpdate(launcher, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        var capsule = new ItemStack(Cart.FLUID.item());
        var loaded = capsule.getCapability(Capabilities.FluidHandler.ITEM);
        loaded.fill(new FluidStack(Fluids.LAVA, 675), FluidAction.EXECUTE);
        ((DispenserBlockEntity) level.getBlockEntity(launcher)).setItem(0, capsule);
        level.setBlockAndUpdate(launcher.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());

        test.runAfterDelay(7, () -> {
            var initial = level.getEntitiesOfClass(RailMinecart.class, new AABB(rails)).getFirst();
            test.assertTrue(initial.tank().getFluidAmount() == 675 && ((DispenserBlockEntity) level.getBlockEntity(launcher)).getItem(0).isEmpty(),
                    "The dispenser must spend the exact stack and place the original cargo once");
            var player = InnovationEquipmentTest.player(test);
            try {
                var upgrade = EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack();
                player.setItemInHand(InteractionHand.MAIN_HAND, upgrade);
                player.setShiftKeyDown(true);
                test.assertTrue(initial.interact(player, InteractionHand.MAIN_HAND).consumesAction() && upgrade.isEmpty()
                                && initial.tank().getCapacity() == 64_000 && initial.tank().getFluidAmount() == 675
                                && initial.tank().fill(new FluidStack(Fluids.LAVA, 37_000), FluidAction.EXECUTE) == 37_000,
                        "Installing a hardened component must conserve the initial 675 mB and allow loads above the old limit");
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            var saved = new CompoundTag();
            test.assertTrue(initial.save(saved), "The registry-based entity save must serialize this cart");
            initial.discard();
            var restored = (RailMinecart) EntityType.loadEntityRecursive(saved, level, entity -> entity);
            test.assertTrue(restored != null && level.addFreshEntity(restored)
                            && restored.tank().getFluidAmount() == 37_675 && restored.tank().getCapacity() == 64_000,
                    "Cart cargo must survive reconstruction by registry id");
            restored.hurt(level.damageSources().generic(), 5F);
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(rails).inflate(1),
                    entity -> entity.getItem().is(Cart.FLUID.item()));
            var dropTank = drops.size() == 1 ? drops.getFirst().getItem().getCapability(Capabilities.FluidHandler.ITEM) : null;
            test.assertTrue(restored.isRemoved() && dropTank != null
                            && dropTank.getTankCapacity(0) == 64_000 && dropTank.getFluidInTank(0).getAmount() == 37_675,
                    "Dismantling a loaded cart must drop exactly one cargo item");
            test.succeed();
        });
    }

    @GameTest(template = "phase2")
    public static void dockDropsCarryBothBuffersAndInstalledDirection(GameTestHelper test) {
        var dock = setupDock(test);
        var level = test.getLevel();
        var pos = dock.getBlockPos();
        level.setBlockAndUpdate(pos, dock.getBlockState().setValue(RailDockBlock.UNLOAD, true));
        dock.energy().receiveEnergy(1_200, false);
        dock.tank().fill(new FluidStack(Fluids.WATER, 525), FluidAction.EXECUTE);
        var tool = new ItemStack(Items.IRON_PICKAXE);
        var plant = level.getBlockState(pos);
        var loot = plant.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, tool).withParameter(LootContextParams.BLOCK_ENTITY, dock));
        test.assertTrue(loot.size() == 1 && loot.getFirst().is(RailTransport.DOCK_ITEM.get()), "One station drop is required");
        var drop = loot.getFirst();
        var player = InnovationEquipmentTest.player(test);
        try {
            level.removeBlock(pos, false);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, drop);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, .49, 0), Direction.UP, pos.below(), false);
            test.assertTrue(player.gameMode.useItemOn(player, level, drop, InteractionHand.MAIN_HAND, hit).consumesAction(),
                    "The carried dock must be placeable through the normal item interaction");
            var restored = (RailDockTile) level.getBlockEntity(pos);
            test.assertTrue(restored != null && restored.energy().getEnergyStored() == 1200 && restored.tank().getFluidAmount() == 525
                            && restored.getBlockState().getValue(RailDockBlock.UNLOAD) && drop.isEmpty(),
                    "Both buffer contents and direction must survive one item placement");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 35)
    public static void dockComparatorReportsEmptyAndFullCartsAndDeparture(GameTestHelper test) {
        var level = test.getLevel();
        var dock = setupDock(test);
        var cart = create(level, Cart.ENERGY, dock.getBlockPos().above());
        test.runAfterDelay(4, () -> {
            var pos = dock.getBlockPos();
            test.assertTrue(level.getBlockState(pos).getAnalogOutputSignal(level, pos) == 1, "An empty parked cart must signal 1");
            var energy = cart.energy();
            while (energy.receiveEnergy(RailTransport.ENERGY_RATE, false) > 0) {
                // Fill the cart through its real capability.
            }
            test.runAfterDelay(4, () -> {
                test.assertTrue(level.getBlockState(pos).getAnalogOutputSignal(level, pos) == 15, "A full parked cart must signal 15");
                cart.discard();
                test.runAfterDelay(4, () -> {
                    test.assertTrue(level.getBlockState(pos).getAnalogOutputSignal(level, pos) == 0, "A vacant dock must reset the signal");
                    test.succeed();
                });
            });
        });
    }

    private static RailDockTile setupDock(GameTestHelper test) {
        test.setBlock(DOCK, RailTransport.DOCK.get());
        test.setBlock(DOCK.above(), Blocks.POWERED_RAIL);
        return test.getBlockEntity(DOCK);
    }

    private static void lay(ServerLevel level, BlockPos pos, Block track, RailShape shape) {
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlock(pos, track.defaultBlockState().setValue(RailBlock.SHAPE, shape), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static Minecart moving(ServerLevel level, BlockPos pos, Vec3 speed) {
        var cart = new Minecart(level, pos.getX() + .5, pos.getY() + .0625, pos.getZ() + .5);
        cart.setDeltaMovement(speed);
        level.addFreshEntity(cart);
        return cart;
    }

    private static RailMinecart create(ServerLevel level, Cart kind, BlockPos pos) {
        var cart = kind.type().create(level);
        cart.setPos(pos.getX() + .5, pos.getY() + .0625, pos.getZ() + .5);
        level.addFreshEntity(cart);
        return cart;
    }
}
