package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.LockData;
import mekanism.common.attachments.containers.ContainerType;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class AddonBinTest {
    private static final BlockPos BIN = new BlockPos(2, 2, 4);
    private static final BlockPos BENCH = new BlockPos(4, 1, 6);
    private static final List<Branch> BRANCHES = List.of(
            new Branch("mekanism", List.of("basic", "advanced", "elite", "ultimate")),
            new Branch("mekanism_extras", List.of("absolute", "supreme", "cosmic", "infinite")),
            new Branch("evolvedmekanism", List.of("overclocked", "quantum", "dense", "multiversal")));

    private record Branch(String mod, List<String> tiers) {
        String bin(String name) { return mod + ":" + name + "_bin"; }
    }

    private static ItemStack item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow().getDefaultInstance();
    }

    private static ItemStack stock(int count) {
        var stack = new ItemStack(Items.IRON_INGOT, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("MKE Bin QA"));
        return stack;
    }

    private static IInventorySlot carried(ItemStack bin) {
        return ContainerType.ITEM.createHandler(bin).getInventorySlots(null).getFirst();
    }

    private static NativeBinStorage.Slot placed(TileEntityMekanism tile) {
        return (NativeBinStorage.Slot) tile.getInventorySlots(null).getFirst();
    }

    private static int fitted(int base, int multiple) {
        return (int) Math.min(Integer.MAX_VALUE, (long) base * multiple);
    }

    private static void parts(GameTestHelper test, TileEntityMekanism tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED
                && MachineUpgrades.installAugment(tile, MachineUpgrades.EJECTION_SOCKET, EnthalpyItems.BULK_EJECTION_AUGMENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED, "Fit a component and bulk ejection on " + tile.getBlockState());
    }

    @GameTest(template = "power", batch = "binCapacity")
    public static void allFiniteBinTiersKeepExactPortableAndPlacedCounts(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var pos = test.absolutePos(BIN);
        try {
            for (var branch : BRANCHES) {
                if (!ModList.get().isLoaded(branch.mod)) continue;
                for (var tier : branch.tiers) {
                    String id = branch.bin(tier);
                    var handheld = item(id);
                    var tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, handheld.copy());
                    var slot = placed(tile);
                    int base = slot.getLimit(stock(1));
                    test.assertTrue(handheld.is(Holding.CONTAINERS) && base > 64 && carried(handheld).getLimit(stock(1)) == base, "Native handheld/placed capacity " + id);
                    parts(test, tile);
                    int capacity = fitted(base, 2);
                    test.assertTrue(slot.getLimit(stock(1)) == capacity && MachineAugmentPreview.capture(tile).mode() == MachineAugmentPreview.Mode.STORAGE_BIN, "Fitted capacity " + id + " expected=" + capacity + " actual=" + slot.getLimit(stock(1)));
                    var supply = stock(capacity - 3);
                    test.assertTrue(slot.insertItem(supply, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty() && slot.isEmpty()
                            && slot.insertItem(supply, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "Insert fitted stock " + id);
                    test.assertTrue(slot.growStack(128, Action.SIMULATE) == 3 && slot.growStack(128, Action.EXECUTE) == 3 && slot.getCount() == capacity, "Grow without signed overflow " + id);
                    lockOnFace(test, player, tile);
                    var restored = (TileEntityMekanism) BlockEntity.loadStatic(pos, tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                    level.setBlockEntity(restored);
                    slot = placed(restored);
                    test.assertTrue(slot.getCount() == capacity && ItemStack.isSameItemSameComponents(stock(1), slot.getLockStack()), "Read exact count and lock " + id);
                    MachineUpgrades.removeComponent(restored);
                    test.assertTrue(slot.getLimit(stock(1)) == base && slot.growStack(20, Action.EXECUTE) == 0
                            && slot.shrinkStack(7, Action.SIMULATE) == 7 && slot.getCount() == capacity && slot.shrinkStack(7, Action.EXECUTE) == 7
                            && slot.getCount() == capacity - 7, "Only debit the amount withdrawn after downgrade " + id);
                    var drop = NativeStorageHoldingTest.dismantle(test, restored);
                    var saved = ItemStack.parseOptional(level.registryAccess(), (net.minecraft.nbt.CompoundTag) drop.save(level.registryAccess()));
                    var portable = carried(saved);
                    test.assertTrue(portable.getCount() == capacity - 7 && portable.getLimit(stock(1)) == base
                            && ItemStack.isSameItemSameComponents(stock(1), saved.getOrDefault(MekanismDataComponents.LOCK, LockData.EMPTY).lock()), "Read dismantled stock and remembered type " + id);
                    if (capacity - 7 > base) test.assertTrue(!portable.insertItem(stock(1), Action.EXECUTE, AutomationType.MANUAL).isEmpty(), "Overfull portable insertion " + id);
                    test.assertTrue(portable.shrinkStack(11, Action.EXECUTE) == 11 && portable.getCount() == capacity - 18, "Portable overfull withdrawal " + id);
                    mobileRecipe(test, saved, capacity - 18);
                    LogUtils.getLogger().info("MKE_BIN_CAPACITY_OK {} base={} fitted={} retained={}", id, base, capacity, capacity - 18);
                }
            }
            var creative = item("mekanism:creative_bin");
            test.assertTrue(NativeStorageHolding.kind(creative.getItem()) == null && !creative.is(Holding.CONTAINERS)
                    && MachineUpgrades.installCarriedPart(level, creative, -1, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == MachineUpgrades.InstallResult.WRONG_MACHINE, "Creative bin admission");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static void mobileRecipe(GameTestHelper test, ItemStack bin, int count) {
        var level = test.getLevel();
        var take = CraftingInput.of(1, 1, List.of(bin));
        var extract = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, take, level).orElseThrow().value();
        var goods = extract.assemble(take, level.registryAccess());
        var remainder = extract.getRemainingItems(take).getFirst();
        test.assertTrue(ItemStack.matches(goods, stock(64)) && carried(remainder).getCount() == count - 64 && carried(bin).getCount() == count, "Portable extraction recipe " + bin);
        var fresh = bin.getItem().getDefaultInstance();
        var insert = CraftingInput.of(2, 1, List.of(fresh, stock(1)));
        var result = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, insert, level).orElseThrow().value().assemble(insert, level.registryAccess());
        test.assertTrue(result.is(fresh.getItem()) && ItemStack.matches(carried(result).getStack(), stock(1)), "Portable insertion recipe " + bin.getItem());
    }

    private static void lockOnFace(GameTestHelper test, Player player, TileEntityMekanism tile) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        useFront(test, player, tile);
        player.setShiftKeyDown(false);
        test.assertTrue(ItemStack.isSameItemSameComponents(placed(tile).getLockStack(), stock(1)), "Lock the item and its components from the front " + tile.getBlockState());
    }

    private static void useFront(GameTestHelper test, Player player, TileEntityMekanism tile) {
        var pos = tile.getBlockPos();
        var front = tile.getDirection();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(front.getNormal()).scale(.5)), front, pos, false);
        tile.getBlockState().useItemOn(player.getMainHandItem(), test.getLevel(), player, InteractionHand.MAIN_HAND, hit);
    }

    @GameTest(template = "power", batch = "binUpgrades")
    public static void workbenchInstallersCraftingAndEmptyLockSurvive(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var operator = test.makeMockPlayer(GameType.SURVIVAL);
            operator.setUUID(player.getUUID());
            test.setBlock(BENCH, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekenthalpy:tinker_bench")));
            WorkbenchTile bench = test.getBlockEntity(BENCH);
            bench.toggleMode();
            for (var branch : BRANCHES) {
                if (!ModList.get().isLoaded(branch.mod)) continue;
                for (boolean installers : List.of(true, false)) {
                    var initial = item(branch.mod.equals("mekanism") ? "mekanism:basic_bin" : "mekanism:ultimate_bin");
                    int initialCapacity = carried(initial).getLimit(stock(1));
                    var held = NativeStorageHoldingTest.anvil(test, player, HoldingTest.enchantment(test), initial);
                    var sockets = bench.getInventorySlots(null);
                    sockets.getFirst().setStack(held);
                    sockets.get(1).setStack(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
                    test.assertTrue(bench.attachPart(player, -1) == MachineUpgrades.InstallResult.INSTALLED, "Workbench must install the component");
                    sockets.get(1).setStack(EnthalpyItems.BULK_EJECTION_AUGMENT.toStack());
                    int socket = MachineUpgrades.EJECTION_SOCKET;
                    test.assertTrue(bench.attachPart(player, socket) == MachineUpgrades.InstallResult.INSTALLED && bench.detachPart(player, socket)
                            && bench.attachPart(player, socket) == MachineUpgrades.InstallResult.INSTALLED && bench.detachPart(player, -1)
                            && bench.attachPart(player, -1) == MachineUpgrades.InstallResult.INSTALLED, "Workbench must return and refit both parts");
                    held = sockets.getFirst().getStack().copy();
                    sockets.getFirst().setEmpty();
                    var pos = test.absolutePos(BIN);
                    var tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, held);
                    var sample = stock(23);
                    player.setItemInHand(InteractionHand.MAIN_HAND, sample.copy());
                    useFront(test, player, tile);
                    test.assertTrue(placed(tile).getCount() == 23, "Front deposit");
                    lockOnFace(test, player, tile);
                    var front = tile.getDirection();
                    player.setPos(Vec3.atBottomCenterOf(pos.relative(front, 2)));
                    player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
                    tile.getBlockState().attack(level, pos, player);
                    int count = 22;
                    test.assertTrue(placed(tile).getCount() == 22, "Front left-click removes one");
                    int extra = initialCapacity + 731;
                    test.assertTrue(placed(tile).insertItem(stock(extra), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "Store more than the original bin capacity");
                    count += extra;
                    for (var tier : branch.tiers) {
                        String target = branch.bin(tier);
                        if (tile.getBlockState().is(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(target)))) continue;
                        if (installers) {
                            tile = (TileEntityMekanism) NativeStorageHoldingTest.upgrade(test, operator, pos, item(branch.mod + ":" + tier + "_tier_installer"));
                            test.assertTrue(operator.getMainHandItem().isEmpty(), "Consume the survival installer for " + target);
                        } else {
                            var drop = NativeStorageHoldingTest.dismantle(test, tile);
                            var empty = drop.copy();
                            carried(empty).setEmpty();
                            MachineUpgrades.removeCarriedPart(level, empty, 0);
                            MachineUpgrades.removeCarriedPart(level, empty, -1);
                            var emptyResult = AddonTankTest.craft(test, branch.mod, "bin", tier, empty);
                            test.assertTrue(emptyResult.is(item(target).getItem()) && carried(emptyResult).isEmpty()
                                    && ItemStack.isSameItemSameComponents(sample, emptyResult.getOrDefault(MekanismDataComponents.LOCK, LockData.EMPTY).lock()), "Crafting an empty locked bin to " + target);
                            var recipe = AddonTankTest.craft(test, branch.mod, "bin", tier, drop);
                            test.assertTrue(recipe.is(item(target).getItem()), "Real upgrade recipe for " + target);
                            tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, recipe);
                        }
                        var restored = (TileEntityMekanism) BlockEntity.loadStatic(pos, tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                        level.setBlockEntity(restored);
                        tile = restored;
                        var slot = placed(tile);
                        int base = carried(item(target)).getLimit(sample);
                        test.assertTrue(tile.getBlockState().getBlock().asItem() == item(target).getItem() && slot.getCount() == count
                                && ItemStack.isSameItemSameComponents(slot.getLockStack(), sample) && slot.getLimit(sample) == fitted(base, 6)
                                && MachineUpgrades.augment(tile, MachineUpgrades.EJECTION_SOCKET).is(EnthalpyItems.BULK_EJECTION_AUGMENT.get()), "Tier, inventory, lock, Holding and parts on " + target);
                        test.assertTrue(!slot.insertItem(new ItemStack(Items.IRON_INGOT), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "Reject a different item component on " + target);
                    }
                    var last = NativeStorageHoldingTest.dismantle(test, tile);
                    if (branch.mod.equals("evolvedmekanism")) {
                        test.assertTrue(AddonTankTest.craft(test, branch.mod, "bin", "creative", last).isEmpty()
                                && !AddonTankTest.craft(test, branch.mod, "bin", "creative", last.getItem().getDefaultInstance()).isEmpty(), "Only an unfitted bin may enter the creative recipe");
                    }
                    LogUtils.getLogger().info("MKE_BIN_UPGRADE_OK {} path={} holding=4 locked=true count={}", branch.mod, installers ? "installer" : "crafting", count);
                }
            }
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "power", batch = "binEjection", timeoutTicks = 100)
    public static void realBinOutletBatchesStopsAndResumesExactly(GameTestHelper test) {
        var cases = new java.util.ArrayList<TileEntityMekanism>();
        for (int i = 0; i < BRANCHES.size(); i++) {
            var branch = BRANCHES.get(i);
            if (!ModList.get().isLoaded(branch.mod)) continue;
            for (int variant = 0; variant < 2; variant++) {
                BlockPos pos = new BlockPos(2 + variant * 2, 2, 2 + i * 4);
                test.setBlock(pos.below(), Blocks.CHEST);
                test.setBlock(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(branch.bin(branch.tiers.getFirst()))));
                TileEntityMekanism tile = test.getBlockEntity(pos);
                if (variant == 1) parts(test, tile);
                placed(tile).insertItem(stock(1_500), Action.EXECUTE, AutomationType.EXTERNAL);
                tile.setActive(true);
                cases.add(tile);
            }
        }
        test.startSequence().thenWaitUntil(() -> {
            for (var tile : cases) test.assertTrue(placed(tile).getCount() < 1_500, "Wait for the first native outlet pulse");
        }).thenExecute(() -> {
            for (int i = 0; i < cases.size(); i++) {
                var tile = cases.get(i);
                boolean bulk = i % 2 == 1;
                var chest = (ChestBlockEntity) test.getLevel().getBlockEntity(tile.getBlockPos().below());
                int moved = 1_500 - placed(tile).getCount();
                test.assertTrue(moved == (bulk ? 512 : 64) && chest.countItem(Items.IRON_INGOT) == moved, "First outlet pulse " + tile.getBlockState() + " bulk=" + bulk + " moved=" + moved + " received=" + chest.countItem(Items.IRON_INGOT));
                for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.DIRT, 64));
                chest.setItem(0, stock(59));
            }
        }).thenExecuteAfter(15, () -> {
            for (int i = 0; i < cases.size(); i++) {
                var tile = cases.get(i);
                var chest = (ChestBlockEntity) test.getLevel().getBlockEntity(tile.getBlockPos().below());
                int moved = i % 2 == 1 ? 512 : 64;
                test.assertTrue(placed(tile).getCount() == 1_500 - moved - 5 && chest.getItem(0).getCount() == 64, "A full outlet must only accept five");
                chest.setItem(1, ItemStack.EMPTY);
            }
        }).thenExecuteAfter(15, () -> {
            for (int i = 0; i < cases.size(); i++) {
                var tile = cases.get(i);
                var chest = (ChestBlockEntity) test.getLevel().getBlockEntity(tile.getBlockPos().below());
                int moved = i % 2 == 1 ? 512 : 64;
                test.assertTrue(ItemStack.matches(chest.getItem(1), stock(64)) && placed(tile).getCount() == 1_500 - moved - 69, "Resume only into newly freed space");
            }
            LogUtils.getLogger().info("MKE_BIN_EJECTION_OK compared={} vanilla=64 bulk=512 blocked_partial=5 resumed=64", cases.size());
        }).thenSucceed();
    }
}
