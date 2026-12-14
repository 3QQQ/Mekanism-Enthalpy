package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.fluid.IMekanismFluidHandler;
import mekanism.common.attachments.containers.energy.AttachedEnergy;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.StorageUtils;
import mekanism.common.util.WorldUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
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
public final class NativeStorageHoldingTest {
    private static final BlockPos MENU = new BlockPos(1, 1, 1);
    private static final BlockPos STORAGE = new BlockPos(3, 1, 3);

    @GameTest(template = "phase2", batch = "nativeStorageHolding")
    public static void theRealEnchantingTableAndAnvilAcceptOrdinaryNativeStorage(GameTestHelper test) {
        var level = test.getLevel();
        var holding = HoldingTest.enchantment(test);
        var player = InnovationEquipmentTest.player(test);
        try {
            player.giveExperienceLevels(40);
            test.setBlock(MENU, Blocks.ENCHANTING_TABLE);
            var menu = new EnchantmentMenu(41, player.getInventory(), access(test));
            player.containerMenu = menu;
            menu.getSlot(0).set(new ItemStack(MekanismBlocks.BASIC_FLUID_TANK.get()));
            menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
            int available = -1;
            for (int slot = 0; slot < menu.costs.length; slot++) {
                if (menu.levelClue[slot] > 0 && menu.costs[slot] > 0 && menu.enchantClue[slot] >= 0) {
                    available = slot;
                    break;
                }
            }
            test.assertTrue(available >= 0 && menu.clickMenuButton(player, available)
                            && EnchantmentHelper.getItemEnchantmentLevel(holding, menu.getSlot(0).getItem()) > 0,
                    "The original enchanting table must offer and apply Holding to an ordinary native tank");
            player.closeContainer();

            var cube = anvil(test, player, holding, new ItemStack(MekanismBlocks.BASIC_ENERGY_CUBE.get()));
            test.assertTrue(StorageUtils.getEnergyContainer(cube, 0).getMaxEnergy() == 12_000_000,
                    "Holding IV must triple the basic cube's held capacity");
            test.assertTrue(!holding.value().canEnchant(new ItemStack(MekanismBlocks.CREATIVE_ENERGY_CUBE.get()))
                            && !holding.value().canEnchant(new ItemStack(MekanismBlocks.CREATIVE_FLUID_TANK.get())),
                    "Creative storage is outside the survival enchantment tag");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "nativeStorageHolding")
    public static void bothRealMekanismCraftingRecipesRetainHoldingBeforeTransferringResources(GameTestHelper test) {
        var holding = HoldingTest.enchantment(test);
        var alloy = stock("mekanism:alloy_infused");
        var osmium = stock("mekanism:ingot_osmium");
        var tablet = MekanismItems.ENERGY_TABLET.asStack();
        StorageUtils.getEnergyContainer(tablet, 0).setEnergy(56_000);
        var basicCube = new ItemStack(MekanismBlocks.BASIC_ENERGY_CUBE.get());
        basicCube.enchant(holding, 4);
        StorageUtils.getEnergyContainer(basicCube, 0).setEnergy(9_876_540);
        var craftedCube = craft(test, alloy, tablet, osmium, basicCube);
        var energy = StorageUtils.getEnergyContainer(craftedCube, 0);
        test.assertTrue(craftedCube.is(MekanismBlocks.ADVANCED_ENERGY_CUBE.get().asItem())
                        && EnchantmentHelper.getItemEnchantmentLevel(holding, craftedCube) == 4
                        && energy.getMaxEnergy() == 48_000_000 && energy.getEnergy() == 9_988_540,
                "The upgraded cube must count the enchantment and the exact charge of the consumed cube and both tablets");

        var basicTank = new ItemStack(MekanismBlocks.BASIC_FLUID_TANK.get());
        basicTank.enchant(holding, 4);
        var liquid = new FluidStack(Fluids.LAVA, 93_456);
        var inputTank = (IMekanismFluidHandler) basicTank.getCapability(Capabilities.FluidHandler.ITEM);
        test.assertTrue(inputTank.getFluidTank(0, null).insert(liquid, Action.EXECUTE, AutomationType.MANUAL).isEmpty(),
                "Prepare more fluid than the unenchanted advanced tank would hold");
        var iron = new ItemStack(Items.IRON_INGOT);
        var craftedTank = craft(test, alloy, iron, iron, basicTank);
        var fluid = craftedTank.getCapability(Capabilities.FluidHandler.ITEM);
        test.assertTrue(craftedTank.is(MekanismBlocks.ADVANCED_FLUID_TANK.get().asItem())
                        && EnchantmentHelper.getItemEnchantmentLevel(holding, craftedTank) == 4
                        && fluid.getTankCapacity(0) == 192_000 && FluidStack.matches(fluid.getFluidInTank(0), liquid),
                "The upgraded tank must be enchanted early enough to move all fluid through the real recipe");

        var overflow = new ItemStack(MekanismBlocks.BASIC_ENERGY_CUBE.get());
        overflow.set(MekanismDataComponents.ATTACHED_ENERGY.get(), new AttachedEnergy(List.of(17_000_000L)));
        test.assertTrue(craft(test, alloy, tablet, osmium, overflow).isEmpty()
                        && StorageUtils.getEnergyContainer(overflow, 0).getEnergy() == 17_000_000,
                "A crafting upgrade that would trim energy must yield no result and preserve the input");
        LogUtils.getLogger().info("MKE_NATIVE_HOLDING_QA: both native shaped upgrades preserve resources and refuse energy truncation");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "nativeStorageHolding")
    public static void nativeCubesKeepLongEnergyThroughThreeInstallersDismantlingAndGrindstone(GameTestHelper test) {
        var level = test.getLevel();
        var holding = HoldingTest.enchantment(test);
        var pos = test.absolutePos(STORAGE);
        var player = InnovationEquipmentTest.player(test);
        try {
            var item = anvil(test, player, holding, new ItemStack(MekanismBlocks.BASIC_ENERGY_CUBE.get()));
            var portable = StorageUtils.getEnergyContainer(item, 0);
            test.assertTrue(portable.insert(20_000, Action.EXECUTE, AutomationType.EXTERNAL) == 8_000
                    && portable.extract(20_000, Action.EXECUTE, AutomationType.EXTERNAL) == 12_000,
                    "Holding IV alone triples both portable rates");
            test.assertTrue(portable.insert(10_000_000, Action.EXECUTE, AutomationType.MANUAL) == 0, "Charge beyond normal held capacity");
            var cube = (TileEntityEnergyCube) place(test, player, pos, item);
            test.assertTrue(cube.getEnergyContainer().getEnergy() == 10_000_000 && cube.getEnergyContainer().getMaxEnergy() == 12_000_000,
                    "Actual block placement must retain the enchantment and exact stored amount");
            var placed = cube.getEnergyContainer();
            test.assertTrue(placed.insert(20_000, Action.EXECUTE, AutomationType.INTERNAL) == 8_000
                    && placed.extract(20_000, Action.EXECUTE, AutomationType.INTERNAL) == 12_000
                    && placed.insert(200_000, Action.SIMULATE, AutomationType.EXTERNAL) == 0
                    && placed.extract(200_000, Action.SIMULATE, AutomationType.EXTERNAL) == 200_000,
                    "Triple the two finite rates and keep external network requests uncapped");
            test.assertTrue(MachineUpgrades.installComponent(cube, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED
                            && MachineUpgrades.installAugment(cube, 0, EnthalpyItems.STABILIZED_ENERGY_COIL_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED,
                    "Install real existing parts before the tier migration");
            test.assertTrue(cube.getEnergyContainer().getMaxEnergy() == 108_000_000
                            && cube.getEnergyContainer().extract(200_000, Action.SIMULATE, AutomationType.INTERNAL) == 108_000
                    && cube.getEnergyContainer().insert(200_000, Action.SIMULATE, AutomationType.INTERNAL) == 92_000,
                    "Holding must triple the nine-fold capacity produced by the integral and coil");
            cube.getEnergyContainer().setEnergy(61_000_000);
            var installers = installers();
            for (int i = 0; i < installers.size(); i++) {
                cube = (TileEntityEnergyCube) upgrade(test, player, pos, installers.get(i));
                long base = cube.getTier().getMaxEnergy();
                test.assertTrue(cube.getEnergyContainer().getEnergy() == 61_000_000 && cube.getEnergyContainer().getMaxEnergy() == base * 27,
                        "Every native tier installer must preserve charge, Holding and the fitted parts");
            }
            cube.getEnergyContainer().setEnergy(3_000_000_000L);
            var saved = cube.saveWithFullMetadata(level.registryAccess());
            var persisted = (TileEntityEnergyCube) BlockEntity.loadStatic(pos, cube.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(persisted);
            test.assertTrue(persisted.getEnergyContainer().getMaxEnergy() == 6_912_000_000L
                            && persisted.getEnergyContainer().getEnergy() == 3_000_000_000L,
                    "Chunk data must retain amounts and capacity above Integer.MAX_VALUE");

            var drop = dismantle(test, persisted);
            var battery = StorageUtils.getEnergyContainer(drop, 0);
            long rate = persisted.getTier().getOutput() * 27;
            test.assertTrue(battery.getMaxEnergy() == 256_000_000L * 27
                    && battery.extract(rate * 2, Action.EXECUTE, AutomationType.EXTERNAL) == rate
                    && battery.insert(rate * 2, Action.EXECUTE, AutomationType.EXTERNAL) == rate
                    && battery.getEnergy() == 3_000_000_000L, "Portable capacity, insert and extract must match the placed cube");
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, drop) == 4
                            && StorageUtils.getEnergyContainer(drop, 0).getEnergy() == 3_000_000_000L,
                    "One native loot drop must carry all energy and the enchantment");
            test.setBlock(MENU, Blocks.GRINDSTONE);
            var plain = InnovationEquipmentTest.reload(test, HoldingTest.disenchant(test, player, drop));
            var overfilled = StorageUtils.getEnergyContainer(plain, 0);
            test.assertTrue(overfilled.getMaxEnergy() == 2_304_000_000L && overfilled.getEnergy() == 3_000_000_000L
                            && overfilled.getNeeded() == 0 && overfilled.insert(90_000, Action.EXECUTE, AutomationType.MANUAL) == 90_000
                            && overfilled.extract(1_019, Action.SIMULATE, AutomationType.MANUAL) == 1_019
                            && overfilled.getEnergy() == 3_000_000_000L
                            && overfilled.extract(1_019, Action.EXECUTE, AutomationType.MANUAL) == 1_019
                            && overfilled.getEnergy() == 2_999_998_981L,
                    "Grindstone output must conserve excess energy, accept zero charging and deduct only executed discharge");
            var restored = (TileEntityEnergyCube) place(test, player, pos, plain);
            var energy = restored.getEnergyContainer();
            test.assertTrue(energy.getMaxEnergy() == 2_304_000_000L && energy.getEnergy() == 2_999_998_981L
                            && energy.getNeeded() == 0 && restored.getRedstoneLevel() == 15
                            && energy.extract(2_003, Action.EXECUTE, AutomationType.MANUAL) == 2_003
                            && energy.getEnergy() == 2_999_996_978L,
                    "Placing back must retain installed parts and drain an exact amount above the new capacity");

            var legacy = new ItemStack(MekanismBlocks.BASIC_ENERGY_CUBE.get());
            legacy.set(MekanismDataComponents.ATTACHED_ENERGY.get(), new AttachedEnergy(List.of(4_000_000L)));
            MachineUpgrades.writeCarriedParts(restored, legacy, 7_999_993);
            var upgradedSave = (TileEntityEnergyCube) place(test, player, pos.south(3), legacy);
            test.assertTrue(upgradedSave.getEnergyContainer().getEnergy() == 11_999_993,
                    "Legacy carried cubes must still load both the native base and the old reserve field exactly once");
            LogUtils.getLogger().info("MKE_NATIVE_HOLDING_QA: cube all tiers, old reserve, and drain above 32-bit range conserved");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "nativeStorageHolding")
    public static void nativeFluidTanksKeepTypedLiquidThroughThreeInstallersDismantlingAndGrindstone(GameTestHelper test) {
        var level = test.getLevel();
        var holding = HoldingTest.enchantment(test);
        var pos = test.absolutePos(STORAGE);
        var player = InnovationEquipmentTest.player(test);
        try {
            var item = anvil(test, player, holding, new ItemStack(MekanismBlocks.BASIC_FLUID_TANK.get()));
            var portable = item.getCapability(Capabilities.FluidHandler.ITEM);
            var portableTank = ((IMekanismFluidHandler) portable).getFluidTank(0, null);
            var lava = new FluidStack(Fluids.LAVA, 93_456);
            test.assertTrue(portable.getTankCapacity(0) == 96_000 && portable.fill(lava, FluidAction.EXECUTE) == 1_000
                            && portableTank.insert(lava.copyWithAmount(92_456), Action.EXECUTE, AutomationType.MANUAL).isEmpty(),
                    "Portable tank extends capacity without changing the basic native transfer rate");
            var tile = (TileEntityFluidTank) place(test, player, pos, item);
            test.assertTrue(tile.fluidTank.getCapacity() == 96_000 && FluidStack.matches(tile.fluidTank.getFluid(), lava),
                    "Actual placement must retain the exact held liquid and capacity");
            for (var installer : installers()) {
                tile = (TileEntityFluidTank) upgrade(test, player, pos, installer);
                test.assertTrue(tile.fluidTank.getCapacity() == tile.tier.getStorage() * 3 && FluidStack.matches(tile.fluidTank.getFluid(), lava),
                        "Every native tank installer must preserve actual fluid and Holding");
            }
            var nearlyFull = lava.copyWithAmount(700_000);
            test.assertTrue(tile.fluidTank.getCapacity() == 768_000
                            && tile.fluidTank.insert(lava.copyWithAmount(606_544), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(),
                    "Placed ultimate tank must accept its increased capacity through the native interface");
            var saved = tile.saveWithFullMetadata(level.registryAccess());
            var persisted = (TileEntityFluidTank) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(persisted);
            test.assertTrue(FluidStack.matches(persisted.fluidTank.getFluid(), nearlyFull) && persisted.fluidTank.getCapacity() == 768_000,
                    "The actual tank block entity codec must recover the exact fluid and attached enchantment");

            var dropped = dismantle(test, persisted);
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, dropped) == 4
                            && FluidStack.matches(dropped.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0), nearlyFull),
                    "An actual native loot drop must retain fluid identity, amount and the enchantment");
            test.setBlock(MENU, Blocks.GRINDSTONE);
            var plain = InnovationEquipmentTest.reload(test, HoldingTest.disenchant(test, player, dropped));
            var reduced = plain.getCapability(Capabilities.FluidHandler.ITEM);
            var storage = ((IMekanismFluidHandler) reduced).getFluidTank(0, null);
            test.assertTrue(reduced.getTankCapacity(0) == 256_000 && reduced.fill(lava, FluidAction.EXECUTE) == 0
                            && reduced.drain(768, FluidAction.SIMULATE).getAmount() == 768
                            && FluidStack.matches(reduced.getFluidInTank(0), nearlyFull)
                            && storage.shrinkStack(1_027, Action.EXECUTE) == 1_027
                            && FluidStack.matches(reduced.getFluidInTank(0), nearlyFull.copyWithAmount(698_973)),
                    "Disenchanted storage must reject refilling and retain all fluid except the executed transfer");
            var restored = (TileEntityFluidTank) place(test, player, pos, plain);
            var liquid = restored.fluidTank;
            test.assertTrue(liquid.getCapacity() == 256_000 && liquid.getFluidAmount() == 698_973 && restored.getRedstoneLevel() == 15
                            && liquid.insert(lava, Action.EXECUTE, AutomationType.EXTERNAL).getAmount() == 93_456
                            && liquid.shrinkStack(1_121, Action.EXECUTE) == 1_121 && liquid.getFluidAmount() == 697_852,
                    "Placed tank must preserve excess across a real placement and remain safely drainable");
            LogUtils.getLogger().info("MKE_NATIVE_HOLDING_QA: tank all tiers, fluid type and 697852 mB after exact discharge conserved");
            test.succeed();
        } finally {
            player.closeContainer();
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static ContainerLevelAccess access(GameTestHelper test) {
        return ContainerLevelAccess.create(test.getLevel(), test.absolutePos(MENU));
    }

    static ItemStack anvil(GameTestHelper test, ServerPlayer player, Holder<Enchantment> holding, ItemStack input) {
        test.setBlock(MENU, Blocks.ANVIL);
        var anvil = new AnvilMenu(42, player.getInventory(), access(test));
        player.containerMenu = anvil;
        anvil.getSlot(0).set(input);
        anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
        var result = anvil.getSlot(2).getItem().copy();
        test.assertTrue(!result.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4,
                "The real anvil must apply Holding IV to one native storage block");
        player.closeContainer();
        return result;
    }

    private static List<ItemStack> installers() {
        return List.of(MekanismItems.ADVANCED_TIER_INSTALLER.asStack(), MekanismItems.ELITE_TIER_INSTALLER.asStack(),
                MekanismItems.ULTIMATE_TIER_INSTALLER.asStack());
    }

    private static ItemStack stock(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }

    private static ItemStack craft(GameTestHelper test, ItemStack corner, ItemStack vertical, ItemStack horizontal, ItemStack center) {
        var input = CraftingInput.of(3, 3, List.of(corner, vertical, corner, horizontal, center, horizontal, corner, vertical, corner));
        var level = test.getLevel();
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    static BlockEntity upgrade(GameTestHelper test, Player player, BlockPos pos, ItemStack installer) {
        player.setItemInHand(InteractionHand.MAIN_HAND, installer);
        var before = test.getLevel().getBlockState(pos);
        var installerId = BuiltInRegistries.ITEM.getKey(installer.getItem());
        var result = installer.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
        test.assertTrue(result.consumesAction(), "Installer " + installerId + " on " + before + " returned " + result);
        return test.getLevel().getBlockEntity(pos);
    }

    static BlockEntity place(GameTestHelper test, Player player, BlockPos pos, ItemStack stack) {
        var ground = pos.below();
        test.getLevel().setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, .5, 0), Direction.UP, ground, false);
        var context = new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        test.assertTrue(((BlockItem) stack.getItem()).place(context).consumesAction(), "Use the actual native block item to place storage");
        return test.getLevel().getBlockEntity(pos);
    }

    static ItemStack dismantle(GameTestHelper test, TileEntityMekanism tile) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var state = tile.getBlockState();
        WorldUtils.dismantleBlock(state, level, pos, tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), item -> item.getItem().is(state.getBlock().asItem()));
        test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
                "The native dismantle must produce exactly one storage block");
        var result = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        return result;
    }
}
