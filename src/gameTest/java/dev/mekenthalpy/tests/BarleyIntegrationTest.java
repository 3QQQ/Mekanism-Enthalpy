package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.EnthalpyCrops;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class BarleyIntegrationTest {
    private static final BlockPos FIELD = new BlockPos(0, 1, 0);
    private static final BlockPos MACHINE = new BlockPos(2, 1, 1);

    @GameTest(template = "phase2", timeoutTicks = 300)
    public static void fieldSeedsGrowHarvestAndFeedTheNativeOrganicInfuser(GameTestHelper test) {
        var level = test.getLevel();
        var field = test.absolutePos(FIELD);
        var seed = wildSeed(test, field, EnthalpyItems.BARLEY_SEEDS.get());
        var crop = EnthalpyCrops.BARLEY.get();
        level.setBlockAndUpdate(field.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        level.setBlockAndUpdate(field.below().east(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(field.above(2), Blocks.SEA_LANTERN.defaultBlockState());
        test.runAfterDelay(4, () -> {
            plant(test, field.below(), seed);
            test.assertTrue(level.getBlockState(field).is(crop) && crop.getAge(level.getBlockState(field)) == 0 && seed.isEmpty(),
                    "A seed from wild grass must plant at age zero and leave the player's stack");
            var early = level.getBlockState(field).getDrops(loot(level, field, ItemStack.EMPTY));
            test.assertTrue(early.stream().noneMatch(stack -> stack.is(EnthalpyItems.BARLEY.get()))
                            && count(early, EnthalpyItems.BARLEY_SEEDS.toStack()) == 1,
                    "Breaking an immature plant must only return its original seed");

            var random = RandomSource.create(195);
            for (int tries = 0; tries < 400 && !crop.isMaxAge(level.getBlockState(field)); tries++) {
                level.getBlockState(field).randomTick(level, field, random);
            }
            test.assertTrue(crop.isMaxAge(level.getBlockState(field)), "The actual crop tick path must grow through to maturity");
            test.assertTrue(level.destroyBlock(field, true), "The real mature block must break and drop its harvest");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(field).inflate(0.6));
            var original = drops.stream().filter(entity -> entity.getItem().is(EnthalpyItems.BARLEY_SEEDS.get())).findFirst().orElseThrow();
            test.assertTrue(original.getItem().getCount() == 2
                            && count(drops.stream().map(ItemEntity::getItem).toList(), EnthalpyItems.BARLEY.toStack()) == 1,
                    "One mature crop must produce one grain and two seeds");
            var machineSeed = original.getItem().split(1);
            var reservedSeed = original.getItem().copy();
            original.discard();

            test.setBlock(MACHINE, OrganicInfuserBlocks.Variant.MACHINE.block());
            OrganicInfuserTile infuser = test.getBlockEntity(MACHINE);
            supply(test, infuser, machineSeed, 1);
            test.runAfterDelay(88, () -> {
                var slots = infuser.getInventorySlots(null);
                var output = level.getCapability(Capabilities.ItemHandler.BLOCK, infuser.getBlockPos(),
                        RelativeSide.FRONT.getDirection(infuser.getDirection()));
                test.assertTrue(output != null && ItemStack.matches(output.extractItem(0, 1, false), EnthalpyItems.BARLEY.toStack())
                                && slots.getFirst().isEmpty() && slots.get(1).isEmpty()
                                && infuser.liquid().isEmpty() && infuser.energy().getEnergy() == 0,
                        "A field-harvested seed, one bone meal, 250 mB and 2400 J must settle one industrial barley harvest");
                reservedSeed.set(DataComponents.CUSTOM_NAME, Component.literal("Field barley"));
                test.assertTrue(MachineUpgrades.installComponent(infuser, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                                && MachineUpgrades.installAugment(infuser, 0, EnthalpyItems.SEED_RECOVERY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                        "The barley recipe must run with the existing seed recovery hardware");
                supply(test, infuser, reservedSeed.copy(), 2);
                test.runAfterDelay(166, () -> {
                    test.assertTrue(ItemStack.matches(slots.getFirst().getStack(), reservedSeed)
                                    && ItemStack.matches(output.extractItem(0, 2, false), EnthalpyItems.BARLEY.toStack(2))
                                    && slots.get(1).isEmpty() && infuser.liquid().isEmpty() && infuser.energy().getEnergy() == 0,
                            "Seed recovery must keep the field seed while using up both doses of all other resources");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 100)
    public static void barleyRecipesMakeBreadAndUseTheNativeComposterAndFoodDynamo(GameTestHelper test) {
        var level = test.getLevel();
        var barley = EnthalpyItems.BARLEY.toStack();
        var grid = CraftingInput.of(3, 1, List.of(barley.copy(), barley.copy(), barley.copy()));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var bread = recipe.value().assemble(grid, level.registryAccess());
        test.assertTrue(recipe.id().equals(ResourceLocation.parse("mekenthalpy:bread_from_barley"))
                        && ItemStack.matches(bread, new ItemStack(Items.BREAD)),
                "Three grains through the recipe manager must assemble one bread");
        compost(test, FIELD, barley);
        compost(test, FIELD.east(), EnthalpyItems.BARLEY_SEEDS.toStack());
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.FOOD.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, dynamo.getBlockPos(),
                RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        test.assertTrue(input != null && input.insertItem(0, bread, false).isEmpty(),
                "The food dynamo must accept the actual crafted bread");
        test.runAfterDelay(84, () -> {
            test.assertTrue(input.getStackInSlot(0).isEmpty() && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == 3_000,
                    "The existing bread fuel recipe must settle exactly 3000 J");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 190)
    public static void barleyFactoryKeepsEachSeedAndSettlesAroundABlockedOutput(GameTestHelper test) {
        test.setBlock(MACHINE, OrganicInfuserBlocks.Variant.BASIC.block());
        OrganicInfuserTile factory = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var pos = factory.getBlockPos();
        var face = factory.getDirection();
        var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(face));
        var nutrients = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(face));
        var water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.BACK.getDirection(face));
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(face));
        var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        test.assertTrue(factory.lineCount() == 3 && feed != null && nutrients != null && water != null && output != null && power != null
                        && MachineUpgrades.installComponent(factory, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(factory, 0, EnthalpyItems.SEED_RECOVERY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The basic factory must expose all native ports and accept the existing seed hardware");
        var sources = List.of(named("North field"), named("Hill field"), named("South field"));
        for (int line = 0; line < 3; line++) {
            test.assertTrue(feed.insertItem(line, sources.get(line).copy(), false).isEmpty()
                            && nutrients.insertItem(line, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                    "Each native line must accept its own seeds and nutrient");
        }
        test.assertTrue(water.fill(new FluidStack(Fluids.WATER, 750), FluidAction.EXECUTE) == 750
                        && power.receiveEnergy(2_880, false) == 2_880,
                "The factory must receive exactly three paid batches of water and power");
        var obstructed = factory.getInventorySlots(null).get(6);
        obstructed.setStack(new ItemStack(Items.STONE, 64));
        test.runAfterDelay(85, () -> {
            test.assertTrue(ItemStack.matches(output.getStackInSlot(0), EnthalpyItems.BARLEY.toStack())
                            && ItemStack.matches(output.getStackInSlot(2), EnthalpyItems.BARLEY.toStack())
                            && nutrients.getStackInSlot(1).is(Items.BONE_MEAL) && factory.liquid(1).getFluidAmount() == 250
                            && factory.energy().getEnergy() == 2_400,
                    "The two open columns must settle while the obstructed column keeps its complete dose");
            obstructed.setStack(ItemStack.EMPTY);
            test.runAfterDelay(85, () -> {
                for (int line = 0; line < 3; line++) {
                    test.assertTrue(ItemStack.matches(feed.getStackInSlot(line), sources.get(line))
                                    && ItemStack.matches(output.extractItem(line, 1, false), EnthalpyItems.BARLEY.toStack())
                                    && nutrients.getStackInSlot(line).isEmpty() && factory.liquid(line).isEmpty(),
                            "Every factory column must finish once and retain only its own original seed");
                }
                test.assertTrue(factory.energy().getEnergy() == 0, "The factory must consume exactly the supplied 7200 J");
                test.succeed();
            });
        });
    }

    private static ItemStack named(String label) {
        var seed = EnthalpyItems.BARLEY_SEEDS.toStack();
        seed.set(DataComponents.CUSTOM_NAME, Component.literal(label));
        return seed;
    }

    static ItemStack wildSeed(GameTestHelper test, BlockPos pos, Item seedItem) {
        var level = test.getLevel();
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.withDefaultNamespace("blocks/short_grass")));
        var grass = Blocks.SHORT_GRASS.defaultBlockState();
        var open = loot(level, pos, ItemStack.EMPTY).withParameter(LootContextParams.BLOCK_STATE, grass).create(LootContextParamSets.BLOCK);
        var sheared = loot(level, pos, new ItemStack(Items.SHEARS)).withParameter(LootContextParams.BLOCK_STATE, grass).create(LootContextParamSets.BLOCK);
        var draw = RandomSource.create(2831);
        var cut = RandomSource.create(2831);
        var seed = ItemStack.EMPTY;
        int drops = 0;
        for (int i = 0; i < 256; i++) {
            var found = table.getRandomItems(open, draw).stream().filter(stack -> stack.is(seedItem)).findFirst();
            if (found.isPresent()) {
                drops++;
                seed = found.orElseThrow();
            }
            test.assertTrue(table.getRandomItems(sheared, cut).stream().noneMatch(stack -> stack.is(seedItem)),
                    "The native shears route must not add the crop's seeds");
        }
        test.assertTrue(drops > 0 && drops < 256 && !seed.isEmpty(), "Short grass must sometimes produce the crop's seeds");
        return seed;
    }

    private static LootParams.Builder loot(ServerLevel level, BlockPos pos, ItemStack tool) {
        return new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, tool);
    }

    @SuppressWarnings("removal")
    static void plant(GameTestHelper test, BlockPos soil, ItemStack seed) {
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(soil.getX() + 0.5, soil.getY() + 1, soil.getZ() + 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, seed);
            var hit = new BlockHitResult(Vec3.atCenterOf(soil).add(0, 0.5, 0), Direction.UP, soil, false);
            test.assertTrue(seed.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Planting " + seed + " on " + test.getLevel().getBlockState(soil)
                            + " under " + test.getLevel().getBlockState(soil.above()) + " must succeed");
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    static void supply(GameTestHelper test, OrganicInfuserTile tile, ItemStack seed, int batches) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var face = tile.getDirection();
        var seeds = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(face));
        var nutrient = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(face));
        var water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.BACK.getDirection(face));
        var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        test.assertTrue(seeds != null && nutrient != null && water != null && power != null
                        && seeds.insertItem(0, seed, false).isEmpty()
                        && nutrient.insertItem(0, new ItemStack(Items.BONE_MEAL, batches), false).isEmpty()
                        && water.fill(new FluidStack(Fluids.WATER, 250 * batches), FluidAction.EXECUTE) == 250 * batches
                        && power.receiveEnergy(960 * batches, false) == 960 * batches,
                "The crop must use the regular seed, nutrient, water and power ports");
    }

    static void compost(GameTestHelper test, BlockPos relative, ItemStack stack) {
        test.setBlock(relative, Blocks.COMPOSTER);
        var level = test.getLevel();
        var pos = test.absolutePos(relative);
        var state = level.getBlockState(pos);
        var filled = ComposterBlock.insertItem(null, state, level, stack, pos);
        test.assertTrue(filled.getValue(ComposterBlock.LEVEL) == 1 && stack.isEmpty(),
                "The built-in composter must accept and consume the eligible registered ingredient");
    }

    private static int count(List<ItemStack> stacks, ItemStack key) {
        return stacks.stream().filter(stack -> stack.is(key.getItem())).mapToInt(ItemStack::getCount).sum();
    }
}
