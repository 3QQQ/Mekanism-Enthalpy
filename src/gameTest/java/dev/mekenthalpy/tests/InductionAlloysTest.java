package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class InductionAlloysTest {
    private static final int SIGNALUM_COST = 30_000;
    private static final int LUMIUM_COST = 30_000;
    private static final int ALLOY_TICK_COST = 250;

    @GameTest(template = "phase2", batch = "inductionAlloys", timeoutTicks = 200)
    public static void smeltsEightAlloysThroughNativeItemPorts(GameTestHelper test) {
        var redstone = new ItemStack(Items.REDSTONE, 4);
        var alloys = List.of(
                new Alloy(stack("mekanism:dust_iron", 2), stack("mekenthalpy:nickel_ingot", 1), ItemStack.EMPTY,
                        stack("mekenthalpy:invar_ingot", 3), 4_800),
                new Alloy(new ItemStack(Items.GOLD_INGOT), stack("mekenthalpy:silver_dust", 1), ItemStack.EMPTY,
                        stack("mekenthalpy:electrum_ingot", 2), 4_800),
                new Alloy(stack("mekanism:dust_copper", 1), stack("mekenthalpy:nickel_dust", 1), ItemStack.EMPTY,
                        stack("mekenthalpy:constantan_ingot", 2), 4_800),
                new Alloy(new ItemStack(Items.COPPER_INGOT, 3), stack("mekanism:dust_tin", 1), ItemStack.EMPTY,
                        stack("mekanism:ingot_bronze", 4), 4_800),
                new Alloy(new ItemStack(Items.GOLD_INGOT, 4), new ItemStack(Items.NETHERITE_SCRAP, 4), ItemStack.EMPTY,
                        new ItemStack(Items.NETHERITE_INGOT), 2_000),
                new Alloy(new ItemStack(Items.COPPER_INGOT, 3), stack("mekenthalpy:silver_ingot", 1), redstone,
                        stack("mekenthalpy:signalum_ingot", 4), SIGNALUM_COST),
                new Alloy(stack("mekanism:ingot_tin", 3), stack("mekenthalpy:silver_ingot", 1), new ItemStack(Items.GLOWSTONE_DUST, 2),
                        stack("mekenthalpy:lumium_ingot", 4), LUMIUM_COST),
                new Alloy(stack("mekanism:ingot_lead", 3), stack("mekanism:dust_diamond", 1), new ItemStack(Items.ENDER_PEARL, 2),
                        stack("mekenthalpy:enderium_ingot", 2), 40_000));
        var origin = origin(test, 264);
        var tiles = new ArrayList<InductionReclaimerTile>();
        for (int i = 0; i < alloys.size(); i++) {
            var alloy = alloys.get(i);
            var tile = place(test, origin.above(3 * i), Variant.MACHINE);
            tiles.add(tile);
            putLine(test, tile, 0, alloy.primary(), alloy.secondary());
            if (!alloy.additive().isEmpty()) {
                putAdditive(test, tile, 0, alloy.additive());
            } else if (i == 0) {
                putAdditive(test, tile, 0, redstone);
            }
            tile.energy().setEnergy(alloy.energy());
        }
        test.runAfterDelay(166, () -> {
            for (int i = 0; i < alloys.size(); i++) {
                var tile = tiles.get(i);
                var alloy = alloys.get(i);
                var output = port(test, tile, RelativeSide.FRONT).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(output, alloy.result()) && tile.energy().getEnergy() == 0
                                && slot(tile, 0).isEmpty() && slot(tile, 1).isEmpty() && slot(tile, 3).isEmpty()
                                && tile.progressTicks() == 0 && ItemStack.matches(third(tile, 0).getStack(), i == 0 ? redstone : ItemStack.EMPTY),
                        "Alloy must produce exactly " + alloy.result() + " for the specified ingredients and energy");
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "inductionAlloyIsolation", timeoutTicks = 190)
    public static void eachLineKeepsItsOwnThirdInputAndPaidWork(GameTestHelper test) {
        var tile = place(test, origin(test, 293), Variant.BASIC);
        var copper = new ItemStack(Items.COPPER_INGOT, 3);
        var tin = stack("mekanism:ingot_tin", 3);
        var silver = stack("mekenthalpy:silver_ingot", 1);
        var redstone = new ItemStack(Items.REDSTONE, 4);
        var glowstone = new ItemStack(Items.GLOWSTONE_DUST, 3);
        var signalum = stack("mekenthalpy:signalum_ingot", 4);
        var lumium = stack("mekenthalpy:lumium_ingot", 4);
        putLine(test, tile, 0, copper, silver);
        putLine(test, tile, 1, tin, silver);
        putLine(test, tile, 2, copper, silver);
        putAdditive(test, tile, 0, redstone);
        putAdditive(test, tile, 1, glowstone);
        tile.energy().setEnergy(2L * (SIGNALUM_COST - ALLOY_TICK_COST));

        test.runAfterDelay(125, () -> {
            test.assertTrue(tile.progressTicks(0) == 119 && tile.progressTicks(1) == 119 && tile.progressTicks(2) == 0
                            && tile.energy().getEnergy() == 0 && third(tile, 2).isEmpty(),
                    "Only the two lines with their own additives can advance");
            var restored = loadRegion(test, tile);
            test.assertTrue(restored.progressTicks(0) == 119 && restored.progressTicks(1) == 119
                            && ItemStack.matches(third(restored, 0).getStack(), redstone)
                            && ItemStack.matches(third(restored, 1).getStack(), glowstone),
                    "The chunk must restore both paid batches and the corresponding additive slots");

            var blocked = slot(restored, lineBase(1) + 2);
            blocked.setStack(lumium.copyWithCount(64));
            restored.energy().setEnergy(2L * ALLOY_TICK_COST);
            test.runAfterDelay(10, () -> {
                var front = port(test, restored, RelativeSide.FRONT);
                test.assertTrue(ItemStack.matches(front.extractItem(0, 64, false), signalum)
                                && restored.progressTicks(0) == 0 && third(restored, 0).isEmpty()
                                && restored.progressTicks(1) == 119 && restored.energy().getEnergy() == ALLOY_TICK_COST
                                && ItemStack.matches(third(restored, 1).getStack(), glowstone) && blocked.getCount() == 64
                                && ItemStack.matches(slot(restored, lineBase(2)).getStack(), copper),
                        "The blocked and unfed lines must keep their own materials and fees");
                blocked.setEmpty();
                test.runAfterDelay(4, () -> {
                    test.assertTrue(ItemStack.matches(front.extractItem(1, 64, false), lumium)
                                    && front.extractItem(2, 64, false).isEmpty()
                                    && ItemStack.matches(third(restored, 1).getStack(), new ItemStack(Items.GLOWSTONE_DUST))
                                    && restored.energy().getEnergy() == 0 && restored.progressTicks(1) == 0,
                            "The unblocked line must settle once using exactly two glowstone");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "inductionAlloyIsolation")
    public static void sortingBalancesThreeMatchingIngredientsTogether(GameTestHelper test) {
        var tile = place(test, origin(test, 315), Variant.BASIC);
        putLine(test, tile, 0, new ItemStack(Items.COPPER_INGOT, 6), stack("mekenthalpy:silver_ingot", 2));
        putAdditive(test, tile, 0, new ItemStack(Items.REDSTONE, 8));
        tile.setSorting(true);
        test.runAfterDelay(4, () -> {
            for (int line = 0; line < 2; line++) {
                test.assertTrue(slot(tile, lineBase(line)).getCount() == 3 && slot(tile, lineBase(line) + 1).getCount() == 1
                                && third(tile, line).getCount() == 4 && tile.progressTicks(line) == 0,
                        "Sorting must place a complete three-material dose in each available line");
            }
            test.assertTrue(slot(tile, lineBase(2)).isEmpty() && third(tile, 2).isEmpty(),
                    "The idle line must remain empty when only two complete batches are present");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "inductionAlloyUpgrade", timeoutTicks = 170)
    public static void migratingFourTiersKeepsTheThirdInputsOnTheirLines(GameTestHelper test) {
        var pos = origin(test, 303);
        var source = place(test, pos, Variant.MACHINE);
        var tin = stack("mekanism:ingot_tin", 3);
        var silver = stack("mekenthalpy:silver_ingot", 1);
        var glowstone = new ItemStack(Items.GLOWSTONE_DUST, 3);
        putLine(test, source, 0, tin, silver);
        putAdditive(test, source, 0, glowstone);
        var component = new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get());
        var augment = new ItemStack(EnthalpyItems.SLAG_SORTING_AUGMENT.get());
        test.assertTrue(MachineUpgrades.installComponent(source, component) == MachineUpgrades.InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(source, 0, augment) == MachineUpgrades.InstallResult.INSTALLED,
                "The existing upgrade state must be exercised during migration");
        source.energy().setEnergy(12L * ALLOY_TICK_COST);
        var tiers = List.of(new Tier(Variant.BASIC, MekanismItems.BASIC_TIER_INSTALLER.asStack()),
                new Tier(Variant.ADVANCED, MekanismItems.ADVANCED_TIER_INSTALLER.asStack()),
                new Tier(Variant.ELITE, MekanismItems.ELITE_TIER_INSTALLER.asStack()),
                new Tier(Variant.ULTIMATE, MekanismItems.ULTIMATE_TIER_INSTALLER.asStack()));

        test.runAfterDelay(17, () -> {
            var player = InnovationEquipmentTest.player(test);
            player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 1.25);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            var tile = source;
            try {
                for (var tier : tiers) {
                    var installer = tier.installer();
                    player.setItemInHand(InteractionHand.MAIN_HAND, installer);
                    test.assertTrue(installer.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                                    && tile.isRemoved() && test.getLevel().getBlockState(pos).is(tier.variant().block()),
                            "Native installer must replace the machine at each tier");
                    tile = (InductionReclaimerTile) test.getLevel().getBlockEntity(pos);
                    test.assertTrue(tile.lineCount() == tier.variant().lines() && tile.progressTicks() == 12
                                    && tile.energy().getEnergy() == 0 && ItemStack.matches(third(tile, 0).getStack(), glowstone)
                                    && ItemStack.matches(slot(tile, 0).getStack(), tin) && ItemStack.matches(slot(tile, 1).getStack(), silver)
                                    && MachineUpgrades.component(tile).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                                    && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.SLAG_SORTING_AUGMENT.get()),
                            "Each tier must retain the exact paid work, ingredients, third input and installed improvements");
                    for (int line = 1; line < tile.lineCount(); line++) {
                        var expected = line == 1 && tier.variant() != Variant.BASIC ? new ItemStack(Items.REDSTONE, 5) : ItemStack.EMPTY;
                        test.assertTrue(slot(tile, lineBase(line)).isEmpty() && tile.progressTicks(line) == 0
                                        && ItemStack.matches(third(tile, line).getStack(), expected),
                                "Later third inputs must move with their own lines and stay clear of the primary inputs");
                    }
                    if (tier.variant() == Variant.BASIC) {
                        putAdditive(test, tile, 1, new ItemStack(Items.REDSTONE, 5));
                    }
                }
            } finally {
                test.getLevel().getServer().getPlayerList().remove(player);
            }
            var restored = loadRegion(test, tile);
            restored.energy().setEnergy(LUMIUM_COST - 12L * ALLOY_TICK_COST);
            test.runAfterDelay(112, () -> {
                test.assertTrue(ItemStack.matches(port(test, restored, RelativeSide.FRONT).extractItem(0, 64, false),
                                        stack("mekenthalpy:lumium_ingot", 4))
                                && ItemStack.matches(third(restored, 0).getStack(), new ItemStack(Items.GLOWSTONE_DUST))
                                && ItemStack.matches(third(restored, 1).getStack(), new ItemStack(Items.REDSTONE, 5))
                                && slot(restored, 0).isEmpty() && slot(restored, 1).isEmpty()
                                && restored.energy().getEnergy() == 0 && restored.progressTicks() == 0,
                        "The final tier must spend only the remaining work, consume exactly two glowstone and finish one batch");
                test.succeed();
            });
        });
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var at = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(at);
        return new BlockPos(chunk.getMinBlockX() + 7, at.getY() + height, chunk.getMinBlockZ() + 8);
    }

    private static InductionReclaimerTile place(GameTestHelper test, BlockPos pos, Variant variant) {
        test.getLevel().setBlockAndUpdate(pos, variant.block().defaultBlockState());
        return (InductionReclaimerTile) test.getLevel().getBlockEntity(pos);
    }

    private static int lineBase(int line) {
        return line == 0 ? 0 : line * 4 + 1;
    }

    private static IInventorySlot slot(InductionReclaimerTile tile, int slot) {
        return tile.getInventorySlots(null).get(slot);
    }

    private static IInventorySlot third(InductionReclaimerTile tile, int line) {
        int firstThird = 4 * tile.lineCount() + 1;
        return slot(tile, firstThird + (line == 0 ? 0 : line + 1));
    }

    private static IItemHandler port(GameTestHelper test, InductionReclaimerTile tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Missing native item port " + side);
        return port;
    }

    private static void putLine(GameTestHelper test, InductionReclaimerTile tile, int line, ItemStack primary, ItemStack secondary) {
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(line, primary.copy(), false).isEmpty()
                        && port(test, tile, RelativeSide.BACK).insertItem(line, secondary.copy(), false).isEmpty(),
                "The separate native input ports must accept the alloy ingredients");
    }

    private static void putAdditive(GameTestHelper test, InductionReclaimerTile tile, int line, ItemStack ingredient) {
        var top = port(test, tile, RelativeSide.TOP);
        test.assertTrue(top.getSlots() == tile.lineCount() && top.insertItem(line, ingredient.copy(), false).isEmpty(),
                "The native extra port must accept a third ingredient for the requested line");
    }

    private static InductionReclaimerTile loadRegion(GameTestHelper test, InductionReclaimerTile source) {
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var chunks = level.getChunkSource();
        chunks.save(true);
        var chunk = chunks.chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var restored = (InductionReclaimerTile) BlockEntity.loadStatic(pos, source.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(restored);
        return restored;
    }

    private record Alloy(ItemStack primary, ItemStack secondary, ItemStack additive, ItemStack result, int energy) {
    }

    private record Tier(Variant variant, ItemStack installer) {
    }
}
