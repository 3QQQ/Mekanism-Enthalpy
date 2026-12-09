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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class GrainCultivationIntegrationTest {
    private static final BlockPos RICE_FIELD = new BlockPos(0, 1, 0);
    private static final BlockPos AMARANTH_FIELD = new BlockPos(2, 1, 0);
    private static final BlockPos FACTORY = new BlockPos(1, 1, 2);

    @GameTest(template = "phase2", timeoutTicks = 205)
    public static void riceAndAmaranthFromActualFieldsShareAFourGrainFactory(GameTestHelper test) {
        var rice = test.absolutePos(RICE_FIELD);
        var amaranth = test.absolutePos(AMARANTH_FIELD);
        var level = test.getLevel();
        var riceSeed = BarleyIntegrationTest.wildSeed(test, rice, EnthalpyItems.RICE_SEEDS.get());
        var amaranthSeed = BarleyIntegrationTest.wildSeed(test, amaranth, EnthalpyItems.AMARANTH_SEEDS.get());
        for (var field : List.of(rice, amaranth)) {
            level.setBlockAndUpdate(field.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
            level.setBlockAndUpdate(field, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(field.above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(field.above(3), Blocks.SEA_LANTERN.defaultBlockState());
        }
        level.setBlockAndUpdate(rice.below().east(), Blocks.WATER.defaultBlockState());
        test.runAfterDelay(4, () -> {
            var riceCrop = EnthalpyCrops.RICE.get();
            var amaranthCrop = EnthalpyCrops.AMARANTH.get();
            BarleyIntegrationTest.plant(test, rice.below(), riceSeed);
            BarleyIntegrationTest.plant(test, amaranth.below(), amaranthSeed);
            test.assertTrue(riceSeed.isEmpty() && amaranthSeed.isEmpty(), "Planting must spend both actual wild seeds");
            ripen(test, rice, riceCrop);
            ripen(test, amaranth, amaranthCrop);
            var top = level.getBlockState(amaranth.above());
            test.assertTrue(level.getBlockState(rice.above()).isAir() && top.is(amaranthCrop)
                            && top.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER && amaranthCrop.isMaxAge(top),
                    "Rice must stay short, while mature amaranth uses the synchronized upper half");
            var harvestedRice = harvest(test, rice, rice, EnthalpyItems.RICE.get(), EnthalpyItems.RICE_SEEDS.get());
            var harvestedAmaranth = harvest(test, amaranth, amaranth.above(), EnthalpyItems.AMARANTH.get(), EnthalpyItems.AMARANTH_SEEDS.get());
            test.assertTrue(level.getBlockState(amaranth).isAir() && level.getBlockState(amaranth.above()).isAir(),
                    "A single top harvest must clear both amaranth halves");
            verifyFactory(test, harvestedRice, harvestedAmaranth);
        });
    }

    private static void verifyFactory(GameTestHelper test, ItemStack rice, ItemStack amaranth) {
        test.setBlock(FACTORY, OrganicInfuserBlocks.Variant.ADVANCED.block());
        OrganicInfuserTile tile = test.getBlockEntity(FACTORY);
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var face = tile.getDirection();
        var seeds = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(face));
        var nutrients = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(face));
        var water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.BACK.getDirection(face));
        var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(face));
        test.assertTrue(tile.lineCount() == 5 && seeds != null && nutrients != null && water != null && power != null && output != null
                        && MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, EnthalpyItems.SEED_RECOVERY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The advanced factory must expose the original ports and accept its seed augmentation");
        var inputs = List.of(EnthalpyItems.BARLEY_SEEDS.toStack(), EnthalpyItems.CORN_SEEDS.toStack(), rice, amaranth);
        var grains = List.of(EnthalpyItems.BARLEY.get(), EnthalpyItems.CORN.get(), EnthalpyItems.RICE.get(), EnthalpyItems.AMARANTH.get());
        for (int i = 0; i < inputs.size(); i++) {
            inputs.get(i).set(DataComponents.CUSTOM_NAME, Component.literal("Grain line " + i));
            test.assertTrue(seeds.insertItem(i, inputs.get(i), false).isEmpty() && nutrients.insertItem(i, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                    "Each grain and its nutrient must use the corresponding native ports");
        }
        test.assertTrue(water.fill(new FluidStack(Fluids.WATER, 1_000), FluidAction.EXECUTE) == 1_000
                        && power.receiveEnergy(3_840, false) == 3_840, "Supply exactly the four batches");
        var blocked = tile.getInventorySlots(null).get(9);
        blocked.setStack(new ItemStack(Items.STONE, 64));
        test.runAfterDelay(86, () -> {
            test.assertTrue(output.getStackInSlot(0).is(grains.get(0)) && output.getStackInSlot(1).is(grains.get(1))
                            && output.getStackInSlot(3).is(grains.get(3)) && tile.energy().getEnergy() == 2_400
                            && nutrients.getStackInSlot(2).is(Items.BONE_MEAL) && tile.liquid(2).getFluidAmount() == 250,
                    "A blocked rice column must preserve its charge while the other three crops settle");
            blocked.setStack(ItemStack.EMPTY);
            test.runAfterDelay(85, () -> {
                for (int i = 0; i < inputs.size(); i++) {
                    test.assertTrue(ItemStack.matches(seeds.getStackInSlot(i), inputs.get(i))
                                    && ItemStack.matches(output.extractItem(i, 1, false), new ItemStack(grains.get(i)))
                                    && nutrients.getStackInSlot(i).isEmpty() && tile.liquid(i).isEmpty(),
                            "Each grain must settle once and keep its original, named seed");
                }
                test.assertTrue(output.getStackInSlot(4).isEmpty() && tile.energy().getEnergy() == 0,
                        "The unused column must remain empty and the total charge must be 9600 J");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 340)
    public static void grainFoodsCookCraftNourishAndProducePower(GameTestHelper test) {
        var level = test.getLevel();
        var oven = RICE_FIELD;
        test.setBlock(oven, Blocks.FURNACE);
        FurnaceBlockEntity furnace = test.getBlockEntity(oven);
        var rice = EnthalpyItems.RICE.toStack();
        var raw = new SingleRecipeInput(rice);
        for (var type : List.of(RecipeType.SMELTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING)) {
            var recipe = level.getRecipeManager().getRecipeFor(type, raw, level).orElseThrow();
            test.assertTrue(ItemStack.matches(recipe.value().assemble(raw, level.registryAccess()), EnthalpyItems.COOKED_RICE.toStack()),
                    "Every supported cooking route must yield cooked rice");
        }
        furnace.setItem(0, rice);
        furnace.setItem(1, new ItemStack(Items.CHARCOAL));
        BarleyIntegrationTest.compost(test, new BlockPos(-1, 1, 1), EnthalpyItems.RICE_SEEDS.toStack());
        BarleyIntegrationTest.compost(test, new BlockPos(0, 1, 1), EnthalpyItems.AMARANTH.toStack());
        test.runAfterDelay(210, () -> {
            var cooked = furnace.removeItem(2, 1);
            test.assertTrue(ItemStack.matches(cooked, EnthalpyItems.COOKED_RICE.toStack()) && furnace.getItem(0).isEmpty(),
                    "The actual furnace must cook real rice");
            var bowl = craft(test, List.of(cooked.copy(), new ItemStack(Items.DRIED_KELP), new ItemStack(Items.BOWL)));
            var cake = craft(test, List.of(EnthalpyItems.AMARANTH.toStack(), EnthalpyItems.AMARANTH.toStack(), new ItemStack(Items.SUGAR)));
            test.assertTrue(ItemStack.matches(bowl, EnthalpyItems.RICE_BOWL.toStack()) && ItemStack.matches(cake, EnthalpyItems.AMARANTH_CAKE.toStack()),
                    "The native crafting manager must prepare both dishes");
            eat(test, List.of(cooked.copy(), bowl.copy(), cake.copy()));
            var foods = List.of(cooked, bowl, cake);
            var machines = List.of(new BlockPos(1, 1, 0), new BlockPos(2, 1, 0), new BlockPos(2, 1, 1)).stream().map(pos -> {
                test.setBlock(pos, CombustionDynamoBlocks.Variant.FOOD.block());
                return (CombustionDynamoTile) test.getBlockEntity(pos);
            }).toList();
            for (int i = 0; i < foods.size(); i++) {
                var target = machines.get(i);
                var input = level.getCapability(Capabilities.ItemHandler.BLOCK, target.getBlockPos(),
                        RelativeSide.LEFT.getDirection(target.getDirection()));
                test.assertTrue(input != null && input.insertItem(0, foods.get(i), false).isEmpty(),
                        "Each real prepared food must enter its native dynamo port");
            }
            test.runAfterDelay(107, () -> {
                test.assertTrue(machines.get(0).energy().getEnergy() == 1_800 && machines.get(1).energy().getEnergy() == 4_000
                                && machines.get(2).energy().getEnergy() == 3_600
                                && machines.stream().allMatch(machine -> machine.getInventorySlots(null).getFirst().isEmpty() && machine.burnRemaining() == 0)
                                && ItemStack.matches(machines.get(1).getInventorySlots(null).get(2).getStack(), new ItemStack(Items.BOWL)),
                        "Actual power and the rice bowl return must each settle exactly once");
                test.succeed();
            });
        });
    }

    private static void ripen(GameTestHelper test, BlockPos pos, CropBlock crop) {
        var level = test.getLevel();
        var random = RandomSource.create(2175);
        for (int i = 0; i < 400 && !crop.isMaxAge(level.getBlockState(pos)); i++) {
            level.getBlockState(pos).randomTick(level, pos, random);
        }
        test.assertTrue(crop.isMaxAge(level.getBlockState(pos)), "The registered crop must ripen naturally at " + pos);
    }

    private static ItemStack harvest(GameTestHelper test, BlockPos root, BlockPos hit, Item grain, Item seed) {
        test.assertTrue(test.getLevel().destroyBlock(hit, true), "Harvest the actual crop block");
        var drops = test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(root).expandTowards(0, 1, 0).inflate(0.4));
        var seeds = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(seed)).toList();
        test.assertTrue(drops.stream().filter(item -> item.getItem().is(grain)).mapToInt(item -> item.getItem().getCount()).sum() == 1
                        && seeds.stream().mapToInt(ItemStack::getCount).sum() == 2,
                "Each harvested plant must contribute exactly one grain and two seeds");
        return seeds.getFirst().split(1);
    }

    private static ItemStack craft(GameTestHelper test, List<ItemStack> ingredients) {
        var level = test.getLevel();
        var grid = CraftingInput.of(3, 1, ingredients);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value().assemble(grid, level.registryAccess());
    }

    @SuppressWarnings("removal")
    private static void eat(GameTestHelper test, List<ItemStack> foods) {
        var level = test.getLevel();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            player.setGameMode(GameType.SURVIVAL);
            var expected = List.of(13, 16, 15);
            for (int i = 0; i < foods.size(); i++) {
                player.getFoodData().setFoodLevel(10);
                var rest = foods.get(i).finishUsingItem(level, player);
                test.assertTrue(player.getFoodData().getFoodLevel() == expected.get(i)
                                && (i == 1 ? ItemStack.matches(rest, new ItemStack(Items.BOWL)) : rest.isEmpty()),
                        "The dish must be edible and its container must follow native food consumption");
            }
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }
}
