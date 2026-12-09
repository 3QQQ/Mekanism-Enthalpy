package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.CultivationBlocks;
import dev.mekenthalpy.crop.FertileSoil;
import dev.mekenthalpy.item.CultivationItems;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.WateringCanItem;
import dev.mekenthalpy.machine.SolidProcessorBlocks.Variant;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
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
public final class CultivationProcessingTest {
    private static final BlockPos SITE = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2")
    public static void upgradedWateringCanFillsFromMekAndWorksOutsideFarmland(GameTestHelper test) {
        var level = test.getLevel();
        var plot = test.absolutePos(SITE).above(17);
        var benchPos = plot.south(3);
        level.setBlockAndUpdate(benchPos, WorkbenchBlocks.Variant.TINKER.block().defaultBlockState());
        var bench = (WorkbenchTile) level.getBlockEntity(benchPos);
        var player = player(test, benchPos);
        var menu = new WorkbenchMenu(1, player.getInventory(), bench);
        player.containerMenu = menu;
        try {
            test.assertTrue(menu.clickMenuButton(player, WorkbenchMenu.MODE), "Enter native assembly mode");
            var equipment = bench.getInventorySlots(null).getFirst();
            var staging = bench.getInventorySlots(null).getLast();
            equipment.setStack(CultivationItems.WATERING_CAN.toStack());
            staging.setStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT);
            staging.setStack(EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            var tank = equipment.getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(staging.isEmpty() && tank.getTankCapacity(0) == 24_000
                            && tank.fill(new FluidStack(Fluids.WATER, 20_000), FluidAction.EXECUTE) == 20_000,
                    "Use both physical capacity parts and the ordinary fluid item port");
            equipment.setStack(InnovationEquipmentTest.reload(test, equipment.getStack()));
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            test.assertTrue(staging.isEmpty() && !bench.installedPart(0).isEmpty(), "Protect the reloaded 20,000 mB when removing the augment");
            tank = equipment.getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.drain(4_000, FluidAction.EXECUTE).getAmount() == 4_000, "Withdraw only the excess before downgrade");
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_SOCKET);
            test.assertTrue(staging.getStack().is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get()), "The physical augment must be returned");
            tank = equipment.getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(tank.getTankCapacity(0) == 16_000 && tank.getFluidInTank(0).getAmount() == 16_000,
                    "Removing the augment must preserve all water that still fits");
            tank.drain(16_000, FluidAction.EXECUTE);
            staging.setStack(EnthalpyItems.RADIAL_ENHANCEMENT_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            var can = equipment.getStack().copy();
            equipment.setEmpty();
            player.closeContainer();
            for (int i = 0; i < 3; i++) {
                InnovationEquipmentTest.activate(player, can);
            }
            can = InnovationEquipmentTest.reload(test, can);

            var sourcePos = plot.north(2);
            level.setBlockAndUpdate(sourcePos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            var source = (TileEntityFluidTank) level.getBlockEntity(sourcePos);
            source.fluidTank.setStack(new FluidStack(Fluids.WATER, 1_500));
            player.setPos(Vec3.atBottomCenterOf(plot.north()));
            var contents = can.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(click(test, player, sourcePos, can) && contents.getFluidInTank(0).getAmount() == 1_000
                            && source.fluidTank.getFluidAmount() == 500, "Scoop an exact bucket from an actual MEK tank");
            level.setBlockAndUpdate(plot, Blocks.SAND.defaultBlockState());
            var cactus = plot.above();
            level.setBlockAndUpdate(cactus, Blocks.CACTUS.defaultBlockState().setValue(BlockStateProperties.AGE_15, 15));
            var inner = plot.east(4);
            var outer = plot.east(5);
            level.setBlockAndUpdate(inner, Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(outer, Blocks.FARMLAND.defaultBlockState());
            test.assertTrue(click(test, player, cactus, can) && level.getBlockState(cactus.above()).is(Blocks.CACTUS)
                            && level.getBlockState(inner).getValue(FarmBlock.MOISTURE) == 7
                            && level.getBlockState(outer).getValue(FarmBlock.MOISTURE) == 0
                            && contents.getFluidInTank(0).getAmount() == 350,
                    "A persisted 9×9 setting must spend 650 mB, water the far edge and run the native cactus tick");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2")
    public static void fieldFoodsAndCarrotCakeApplyTheirEffectsAtFullHunger(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(SITE);
        var player = player(test, pos);
        try {
            player.getFoodData().setFoodLevel(20);
            var frostMelon = CultivationItems.FROST_MELON_SLICE.toStack();
            var salad = CultivationItems.SPRING_SALAD.toStack();
            var stew = CultivationItems.HEARTY_STEW.toStack();
            for (var food : List.of(frostMelon, salad, stew)) {
                player.setItemInHand(InteractionHand.MAIN_HAND, food);
                test.assertTrue(food.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                        "Food with a native crop effect must be edible even when full");
            }
            var melonRemains = frostMelon.finishUsingItem(level, player);
            var saladBowl = salad.finishUsingItem(level, player);
            var stewBowl = stew.finishUsingItem(level, player);
            test.assertTrue(melonRemains.isEmpty() && saladBowl.is(Items.BOWL) && stewBowl.is(Items.BOWL)
                            && player.getEffect(MobEffects.FIRE_RESISTANCE).getDuration() == 200
                            && player.getEffect(MobEffects.JUMP).getDuration() == 3_600
                            && player.getEffect(MobEffects.HEALTH_BOOST).getDuration() == 3_600,
                    "All three food effects and the bowls must settle during native consumption");
            level.setBlockAndUpdate(pos, CultivationBlocks.CARROT_CAKE.get().defaultBlockState());
            test.assertTrue(click(test, player, pos, ItemStack.EMPTY)
                            && level.getBlockState(pos).getValue(BlockStateProperties.BITES) == 1
                            && player.getEffect(MobEffects.NIGHT_VISION).getDuration() == 1_800,
                    "Eating an actual carrot cake slice must grant night vision and spend one of the seven servings");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 105)
    public static void jarsAreSpentOnceAndSharedWithThePressFactory(GameTestHelper test) {
        test.setBlock(SITE, Variant.BASIC_PRESSING.block());
        SolidProcessorTile press = test.getBlockEntity(SITE);
        var level = test.getLevel();
        var facing = press.getDirection();
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, press.getBlockPos(), RelativeSide.LEFT.getDirection(facing));
        var jars = level.getCapability(Capabilities.ItemHandler.BLOCK, press.getBlockPos(), RelativeSide.RIGHT.getDirection(facing));
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, press.getBlockPos(), RelativeSide.FRONT.getDirection(facing));
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, press.getBlockPos(), Direction.UP);
        var tomato = CultivationFieldTest.item("tomato");
        for (int line = 0; line < 3; line++) {
            test.assertTrue(input.insertItem(line, new ItemStack(tomato, 3), false).isEmpty(),
                    "Each line must accept exactly one tomato dose");
        }
        test.assertTrue(jars.insertItem(0, CultivationItems.JAR.toStack(), false).isEmpty()
                && energy.receiveEnergy(1920, false) == 1920, "The factory must accept one jar and the three prospective FE doses");
        test.runAfterDelay(45, () -> {
            int completed = 0;
            for (int line = 0; line < 3; line++) {
                if (output.getStackInSlot(line).is(CultivationItems.TOMATO_SAUCE.get())) {
                    completed++;
                }
            }
            test.assertTrue(completed == 1 && jars.getStackInSlot(0).isEmpty() && press.energy().getEnergy() == 3200,
                    "Three lanes may consume the shared jar only once and charge one batch");
            test.assertTrue(jars.insertItem(0, CultivationItems.JAR.toStack(2), false).isEmpty(), "Supply the other two containers");
            test.runAfterDelay(45, () -> {
                for (int line = 0; line < 3; line++) {
                    test.assertTrue(input.getStackInSlot(line).isEmpty()
                                    && ItemStack.matches(output.extractItem(line, 1, false), CultivationItems.TOMATO_SAUCE.toStack()),
                            "Each order must return its own jar of sauce");
                }
                test.assertTrue(jars.getStackInSlot(0).isEmpty() && press.energy().getEnergy() == 0,
                        "Three containers and exactly 4800 J must be accounted for");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2")
    public static void everyAgriculturalRecipeLoadsAndPackingConservesNineItems(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager();
        for (String crop : CultivationBlocks.STORAGE_CROPS) {
            var input = CultivationFieldTest.item(crop);
            var all = CraftingInput.of(3, 3, java.util.Collections.nCopies(9, new ItemStack(input)));
            var packed = recipes.getRecipeFor(RecipeType.CRAFTING, all, level).orElseThrow().value().assemble(all, level.registryAccess());
            test.assertTrue(packed.is(CultivationFieldTest.item(crop + "_block")), "Must compress nine matching items: " + crop);
            var unpack = CraftingInput.of(1, 1, List.of(packed));
            var unpacked = recipes.getRecipeFor(RecipeType.CRAFTING, unpack, level).orElseThrow().value().assemble(unpack, level.registryAccess());
            test.assertTrue(ItemStack.matches(unpacked, new ItemStack(input, 9)), "Unpacking must exactly recover the bundle: " + crop);
            assertRecipe(test, "pressing/cultivation/" + crop + "_packing");
            assertRecipe(test, "pressing/cultivation/" + crop + "_unpacking");
        }
        for (var mushroom : CultivationBlocks.Mushroom.values()) {
            assertRecipe(test, "cultivation/" + mushroom.id + "_spores");
            assertRecipe(test, "centrifuging/cultivation/" + mushroom.id + "_to_resource");
            var spores = new SingleRecipeInput(CultivationItems.spores(mushroom).toStack());
            var smelt = recipes.getRecipeFor(RecipeType.SMELTING, spores, level).orElseThrow();
            test.assertTrue(smelt.id().equals(CultivationBlocks.id("cultivation/" + mushroom.id + "_to_resource_smelting"))
                            && smelt.value().assemble(spores, level.registryAccess()).getCount() == 1,
                    "Furnace must consume a single spore for one resource");
        }
        for (String food : List.of("flour", "dough", "peanut_butter", "jelly", "tomato_sauce", "cheese_wheel",
                "fortune_cookie", "green_bean_pie", "pbj_sandwich", "stuffed_pepper", "sushi_maki",
                "spring_salad", "hearty_stew", "xp_stew", "stuffed_pumpkin", "carrot_cake", "chocolate_cake", "spice_cake",
                "potion_cake", "first_frost_melon_slice", "watering_can", "phytosoil")) {
            assertRecipe(test, "cultivation/" + food);
        }
        assertRecipe(test, "reclaiming_sawing/frost_melon");
        var flax = CraftingInput.of(1, 1, List.of(new ItemStack(CultivationFieldTest.item("flax"))));
        var string = recipes.getRecipeFor(RecipeType.CRAFTING, flax, level).orElseThrow();
        test.assertTrue(string.id().equals(CultivationBlocks.id("cultivation/flax_string"))
                        && ItemStack.matches(string.value().assemble(flax, level.registryAccess()), new ItemStack(Items.STRING)),
                "One harvested flax must be enough to craft one string");
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 100)
    public static void centrifugingSpendsEachSporeForOneMatchingResource(GameTestHelper test) {
        var variants = CultivationBlocks.Mushroom.values();
        var resources = List.of(Items.GLOWSTONE_DUST, Items.GUNPOWDER, Items.REDSTONE, Items.SLIME_BALL);
        var machines = new java.util.ArrayList<SolidProcessorTile>();
        for (int i = 0; i < variants.length; i++) {
            var at = new BlockPos(i % 2 * 2, 1, i / 2 * 2);
            test.setBlock(at, Variant.CENTRIFUGE.block());
            SolidProcessorTile tile = test.getBlockEntity(at);
            machines.add(tile);
            tile.getInventorySlots(null).getFirst().setStack(CultivationItems.spores(variants[i]).toStack());
            tile.energy().setEnergy(4_000);
        }
        test.runAfterDelay(85, () -> {
            for (int i = 0; i < variants.length; i++) {
                var tile = machines.get(i);
                var slots = tile.getInventorySlots(null);
                test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(1).getStack(), new ItemStack(resources.get(i)))
                                && slots.get(2).isEmpty() && tile.energy().getEnergy() == 0,
                        "Every spore must spend its dose and yield exactly its own resource: " + variants[i].id);
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2")
    public static void aPotionCakeKeepsItsFillingAfterReadbackAndCannotBeEatenTwice(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(SITE);
        var amaranth = CultivationFieldTest.item("amaranth");
        var potion = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
        var grid = CraftingInput.of(3, 3, List.of(new ItemStack(Items.MILK_BUCKET), potion, new ItemStack(Items.MILK_BUCKET),
                new ItemStack(Items.SUGAR), new ItemStack(Items.EGG), new ItemStack(Items.SUGAR),
                new ItemStack(amaranth), new ItemStack(amaranth), new ItemStack(amaranth)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var cake = recipe.value().assemble(grid, level.registryAccess());
        var residues = recipe.value().getRemainingItems(grid);
        test.assertTrue(cake.is(CultivationFieldTest.item("potion_cake"))
                        && potion.get(DataComponents.POTION_CONTENTS).equals(cake.get(DataComponents.POTION_CONTENTS))
                        && residues.get(1).is(Items.GLASS_BOTTLE) && residues.getFirst().is(Items.BUCKET),
                "The shaped recipe must keep the actual potion and return the original vessels once");
        var player = player(test, pos);
        try {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            click(test, player, pos.below(), cake);
            var tile = level.getBlockEntity(pos);
            test.assertTrue(tile != null && level.getBlockState(pos).is(CultivationBlocks.POTION_CAKE.get()) && cake.isEmpty(),
                    "Survival placement must consume the cake and create its persistent filling");
            var saved = tile.saveWithoutMetadata(level.registryAccess());
            level.removeBlock(pos, false);
            level.setBlockAndUpdate(pos, CultivationBlocks.POTION_CAKE.get().defaultBlockState());
            level.getBlockEntity(pos).loadWithComponents(saved, level.registryAccess());

            player.getFoodData().setFoodLevel(4);
            for (int slice = 0; slice < 7; slice++) {
                test.assertTrue(click(test, player, pos, ItemStack.EMPTY), "Each portion must be edible exactly once");
                if (slice == 0) {
                    var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
                    test.assertTrue(speed != null && speed.getDuration() == 3600 / 7 && player.getFoodData().getFoodLevel() == 6,
                            "Reloaded filling must grant a proportional dose and nutritional gain");
                }
            }
            test.assertTrue(level.isEmptyBlock(pos) && !click(test, player, pos, ItemStack.EMPTY), "There must be no eighth slice");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", timeoutTicks = 80)
    public static void theCanPersistsWaterAndChargedSoilDebitsGrowth(GameTestHelper test) {
        var level = test.getLevel();
        var plot = test.absolutePos(SITE);
        var dry = plot.east();
        var player = player(test, plot);
        try {
            var can = CultivationItems.WATERING_CAN.toStack();
            var storage = can.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(storage != null && storage.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 0
                            && storage.fill(new FluidStack(Fluids.WATER, 9000), FluidAction.SIMULATE) == WateringCanItem.CAPACITY
                            && storage.getFluidInTank(0).isEmpty()
                            && storage.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000,
                    "The watering can must expose a water-only bounded fluid capability");
            var packed = can.save(level.registryAccess());
            can = ItemStack.parse(level.registryAccess(), packed).orElseThrow();
            storage = can.getCapability(Capabilities.FluidHandler.ITEM);
            level.setBlockAndUpdate(plot, Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(dry, Blocks.FARMLAND.defaultBlockState());
            test.assertTrue(click(test, player, plot, can) && storage.getFluidInTank(0).getAmount() == 1000 - WateringCanItem.WATER_PER_USE
                            && level.getBlockState(plot).getValue(FarmBlock.MOISTURE) == 7
                            && level.getBlockState(dry).getValue(FarmBlock.MOISTURE) == 7,
                    "A reloaded watering can must debit one exact watering and hydrate nearby plots");

            player.setShiftKeyDown(true);
            can.getItem().use(level, player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            player.getCooldowns().removeCooldown(can.getItem());
            var far = plot.offset(-2, 0, 0);
            level.setBlockAndUpdate(far, Blocks.FARMLAND.defaultBlockState());
            var dyeing = CraftingInput.of(2, 1, List.of(can, new ItemStack(Items.ORANGE_DYE)));
            var dyeRecipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, dyeing, level).orElseThrow();
            var dyed = dyeRecipe.value().assemble(dyeing, level.registryAccess());
            var dyedStorage = dyed.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(dyed.has(DataComponents.DYED_COLOR) && dyedStorage.getFluidInTank(0).getAmount() == 875
                            && click(test, player, plot, dyed) && dyedStorage.getFluidInTank(0).getAmount() == 625
                            && level.getBlockState(far).getValue(FarmBlock.MOISTURE) == 7,
                    "Dyeing must preserve water and range while the 5x5 mode uses 250 mB");

            level.setBlockAndUpdate(plot, CultivationBlocks.FERTILE_SOIL.get().defaultBlockState().setValue(FertileSoil.CHARGE, 0));
            level.setBlockAndUpdate(plot.above(), Blocks.AIR.defaultBlockState());
            test.assertTrue(click(test, player, plot, new ItemStack(Items.IRON_HOE))
                            && level.getBlockState(plot).getValue(FertileSoil.CHARGE) == 0,
                    "A native hoe must preserve the charge of the tilled block");
            var charge = new ItemStack(Items.BONE_MEAL);
            test.assertTrue(click(test, player, plot, charge) && charge.isEmpty(), "One bone meal must restore one unit");
            var soil = level.getBlockState(plot);
            test.assertTrue(soil.getValue(FertileSoil.CHARGE) == 1, "Recharged soil must retain one unit");
            var drops = soil.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(plot))
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_SHOVEL)));
            var dropState = drops.getFirst().get(DataComponents.BLOCK_STATE);
            test.assertTrue(dropState != null && dropState.get(FertileSoil.CHARGE) == 1, "Moving soil must preserve its exact charge");
            level.setBlockAndUpdate(plot.above(3), Blocks.SEA_LANTERN.defaultBlockState());
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        test.runAfterDelay(4, () -> {
            BarleyIntegrationTest.plant(test, plot, CultivationItems.seeds(CultivationBlocks.Crop.TOMATO).toStack());
            for (int i = 0; i < 250 && level.getBlockState(plot).getValue(FertileSoil.CHARGE) > 0; i++) {
                level.getBlockState(plot).randomTick(level, plot, RandomSource.create(i));
            }
            test.assertTrue(level.getBlockState(plot.above()).getValue(BlockStateProperties.AGE_7) == 1
                            && level.getBlockState(plot).getValue(FertileSoil.CHARGE) == 0,
                    "One successful boost must consume exactly one stored unit");
            test.succeed();
        });
    }

    private static ServerPlayer player(GameTestHelper test, BlockPos pos) {
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        return player;
    }

    private static boolean click(GameTestHelper test, ServerPlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .49, 0), Direction.UP, pos, false);
        return player.gameMode.useItemOn(player, test.getLevel(), held, InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    private static void assertRecipe(GameTestHelper test, String path) {
        test.assertTrue(test.getLevel().getRecipeManager().byKey(CultivationBlocks.id(path)).isPresent(),
                "Missing common agriculture recipe: " + path);
    }
}
