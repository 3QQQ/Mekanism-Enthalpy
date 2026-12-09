package dev.mekenthalpy.tests;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.recipe.MetalReclaimingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.SecurityMode;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class InductionReclaimerIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final String WORK = "mekenthalpy_metal_reclaiming_work";
    private static final String FACTORY_WORK = "mekenthalpy_metal_reclaiming_lines";
    private static final int BATCH_ENERGY = 4_800;

    @GameTest(template = "phase2", timeoutTicks = 240)
    public static void damagedToolsPayFluxAndProduceTheirRecordedByproduct(GameTestHelper test) {
        assertData(test);
        var plain = place(test, MACHINE);
        var sorted = place(test, new BlockPos(1, 1, 0));
        var unsupportedPos = new BlockPos(0, 1, 1);
        test.setBlock(unsupportedPos, FluidTransposerBlocks.BLOCK.get());
        var probe = new ItemStack(EnthalpyItems.SLAG_SORTING_AUGMENT.get());
        test.assertTrue(MachineUpgrades.installAugment(test.getBlockEntity(unsupportedPos), 0, probe) == InstallResult.WRONG_MACHINE
                        && probe.getCount() == 1
                        && MachineUpgrades.installAugment(sorted, 0, probe) == InstallResult.COMPONENT_REQUIRED && probe.getCount() == 1,
                "Specialist fitting must preserve the item on unsupported machines or without its prerequisite");
        installSorting(test, sorted);

        putInputs(test, plain, damaged(new ItemStack(Items.IRON_PICKAXE)), new ItemStack(Items.SAND));
        putInputs(test, sorted, damaged(new ItemStack(Items.GOLDEN_PICKAXE)), new ItemStack(Items.RED_SAND));
        power(test, plain, 4_800);
        power(test, sorted, 4_800);
        slot(plain, 2).setStack(new ItemStack(Items.STONE, 64));
        test.runAfterDelay(9, () -> {
            test.assertTrue(plain.byproductChance() == 2_500 && plain.progressTicks() == 0 && plain.energy().getEnergy() == 4_800
                            && !savedWork(test, plain).contains("roll"),
                    "A full primary output must block all spending and must not generate a random sample");
            test.assertTrue(sorted.byproductChance() == 5_000 && sorted.progressTicks() > 0,
                    "Sorting must raise the live chance to 50 percent without blocking eligible scrap");
            int sortedRoll = readRoll(test, sorted);
            slot(plain, 2).setStack(ItemStack.EMPTY);
            test.runAfterDelay(11, () -> {
                int plainRoll = readRoll(test, plain);
                test.runAfterDelay(81, () -> {
                    assertHarvest(test, plain, new ItemStack(Items.IRON_INGOT),
                            plainRoll < 2_500 ? new ItemStack(Items.IRON_NUGGET) : ItemStack.EMPTY);
                    assertHarvest(test, sorted, new ItemStack(Items.GOLD_INGOT),
                            sortedRoll < 5_000 ? new ItemStack(Items.GOLD_NUGGET) : ItemStack.EMPTY);
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 260)
    public static void blockedAndUnpoweredBatchKeepsItsSampleAcrossRegionReadback(GameTestHelper test) {
        var tile = place(test, MACHINE);
        installSorting(test, tile);
        var chestplate = damaged(new ItemStack(Items.IRON_CHESTPLATE));
        putInputs(test, tile, chestplate.copy(), new ItemStack(Items.SAND));
        power(test, tile, 600);
        test.runAfterDelay(16, () -> {
            test.assertTrue(tile.progressTicks() == 10 && tile.energy().getEnergy() == 0,
                    "Exactly ten paid ticks should survive a power cut");
            int roll = readRoll(test, tile);
            slot(tile, 3).setStack(new ItemStack(Items.STONE, 64));
            var restored = loadRegion(test, tile);
            test.assertTrue(restored.progressTicks() == 10 && restored.energy().getEnergy() == 0
                            && readRoll(test, restored) == roll && ItemStack.matches(slot(restored, 0).getStack(), chestplate)
                            && slot(restored, 1).getCount() == 1 && slot(restored, 3).getCount() == 64
                            && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.SLAG_SORTING_AUGMENT.get()),
                    "Disk restore must preserve one sample, progress, materials, blocked output and specialist");
            test.getLevel().setBlockEntity(restored);
            power(test, restored, 4_200);
            test.runAfterDelay(8, () -> {
                test.assertTrue(restored.progressTicks() == 10 && restored.energy().getEnergy() == 4_200
                                && readRoll(test, restored) == roll && slot(restored, 2).isEmpty()
                                && ItemStack.matches(slot(restored, 0).getStack(), chestplate)
                                && slot(restored, 1).getCount() == 1
                                && slot(restored, 3).getStack().is(Items.STONE) && slot(restored, 3).getCount() == 64,
                        "A full byproduct slot must keep the same paid work and sample, without a debit");
                slot(restored, 3).setStack(ItemStack.EMPTY);
                test.runAfterDelay(75, () -> {
                    assertHarvest(test, restored, new ItemStack(Items.IRON_INGOT, 3),
                            roll < 5_000 ? new ItemStack(Items.IRON_NUGGET) : ItemStack.EMPTY);
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "metalReclaimingReload", timeoutTicks = 165)
    public static void datapackCapsSortingAndLetsOneRecipeOptOut(GameTestHelper test) throws IOException {
        var guaranteed = place(test, MACHINE);
        var optedOut = place(test, new BlockPos(1, 1, 0));
        installSorting(test, guaranteed);
        installSorting(test, optedOut);
        var server = test.getLevel().getServer();
        var original = List.copyOf(server.getPackRepository().getSelectedIds());
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("mke-slag-sorting-test");
        var path = pack.resolve("data/mekenthalpy/recipe/metal_reclaiming");
        Files.createDirectories(path);
        Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Slag sorting chances\"}}");
        Files.writeString(path.resolve("iron_pickaxe.json"), override("iron_pickaxe", "iron", 9_000, true));
        Files.writeString(path.resolve("golden_pickaxe.json"), override("golden_pickaxe", "gold", 0, false));
        server.getPackRepository().reload();
        var selected = new ArrayList<>(original);
        selected.add("file/mke-slag-sorting-test");
        server.reloadResources(selected).join();
        putInputs(test, guaranteed, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SAND));
        putInputs(test, optedOut, new ItemStack(Items.GOLDEN_PICKAXE), new ItemStack(Items.SAND));
        slot(optedOut, 3).setStack(new ItemStack(Items.STONE, 64));
        power(test, guaranteed, 600);
        power(test, optedOut, 600);
        test.runAfterDelay(5, () -> {
            test.assertTrue(guaranteed.byproductChance() == 10_000 && optedOut.byproductChance() == 0,
                    "Recipe-controlled sorting must clamp at certainty and respect an explicit opt-out");
            test.runAfterDelay(10, () -> {
                try {
                    assertHarvest(test, guaranteed, new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_NUGGET));
                    assertHarvest(test, optedOut, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.STONE, 64));
                } finally {
                    server.reloadResources(original).join();
                }
                test.succeed();
            });
        });
    }

    private static String override(String scrap, String metal, int chance, boolean sorting) {
        return """
                {"type":"mekenthalpy:metal_reclaiming","scrap":{"item":"minecraft:%s","count":1},"flux":{"item":"minecraft:sand","count":1},
                 "result":{"id":"minecraft:%s_ingot","count":1},"byproduct":{"stack":{"id":"minecraft:%s_nugget","count":1},
                 "chance_per_10000":%d,"allow_slag_sorting":%s},"ticks":10,"energy_per_tick":60}
                """.formatted(scrap, metal, metal, chance, sorting);
    }

    @GameTest(template = "phase2", timeoutTicks = 260)
    public static void nineFactoryLinesKeepIndependentSamplesAndIgnoreBlockedNeighbors(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.ULTIMATE.block());
        InductionReclaimerTile tile = test.getBlockEntity(MACHINE);
        installSorting(test, tile);
        test.assertTrue(tile.lineCount() == 9 && List.of(RelativeSide.LEFT, RelativeSide.BACK, RelativeSide.FRONT)
                        .stream().allMatch(side -> port(test, tile, side).getSlots() == 9)
                        && port(test, tile, RelativeSide.RIGHT).getSlots() == 10,
                "Process ports must expose nine stable line indices, followed by the right port's shared residue outlet");
        for (int i = 0; i < 9; i++) {
            putFactoryInputs(test, tile, i);
        }
        var blocker = new ItemStack(Items.STONE, 64);
        factorySlot(tile, 8, 2).setStack(blocker.copy());
        power(test, tile, 9L * BATCH_ENERGY);
        test.runAfterDelay(13, () -> {
            var rolls = new int[9];
            int paid = tile.progressTicks(0);
            test.assertTrue(paid > 0 && paid < 80 && tile.energy().getEnergy() == 9L * BATCH_ENERGY - 8L * 60 * paid,
                    "Eight eligible lines must debit independently while the ninth waits");
            for (int i = 0; i < 8; i++) {
                test.assertTrue(tile.progressTicks(i) == paid && tile.byproductChance(i) == 5_000,
                        "Every eligible line must have its own paid progress and the shared sorting bonus");
                rolls[i] = readRoll(test, factoryWork(test, tile, i));
            }
            test.assertTrue(Arrays.stream(rolls, 0, 8).distinct().count() > 1
                            && tile.progressTicks(8) == 0 && factoryWork(test, tile, 8).isEmpty(),
                    "Paid lines must draw separate samples and an unpaid blocked line must have no sample");
            factorySlot(tile, 0, 3).setStack(blocker.copy());
            test.runAfterDelay(83, () -> {
                for (int i = 1; i < 8; i++) {
                    assertFactoryHarvest(test, tile, i, rolls[i]);
                }
                test.assertTrue(tile.progressTicks(0) == paid && readRoll(test, factoryWork(test, tile, 0)) == rolls[0]
                                && ItemStack.matches(factorySlot(tile, 0, 3).getStack(), blocker) && factorySlot(tile, 0, 2).isEmpty()
                                && tile.progressTicks(8) == 0 && ItemStack.matches(factorySlot(tile, 8, 2).getStack(), blocker)
                                && factorySlot(tile, 8, 3).isEmpty() && factoryWork(test, tile, 8).isEmpty()
                                && tile.energy().getEnergy() == 2L * BATCH_ENERGY - 60L * paid,
                        "The two blockers must affect only their own lines and preserve previously paid work");
                factorySlot(tile, 0, 3).setStack(ItemStack.EMPTY);
                factorySlot(tile, 8, 2).setStack(ItemStack.EMPTY);
                test.runAfterDelay(8, () -> {
                    rolls[8] = readRoll(test, factoryWork(test, tile, 8));
                    test.assertTrue(readRoll(test, factoryWork(test, tile, 0)) == rolls[0], "Unblocking must keep the original sample");
                    test.runAfterDelay(81, () -> {
                        assertFactoryHarvest(test, tile, 0, rolls[0]);
                        assertFactoryHarvest(test, tile, 8, rolls[8]);
                        test.assertTrue(tile.energy().getEnergy() == 0 && tile.getInventorySlots(null).stream().allMatch(IInventorySlot::isEmpty),
                                "Every line must have consumed and produced exactly once using the full shared budget");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 260)
    public static void nativeInstallersKeepEveryLineSampleAndResumeAfterDiskLoad(GameTestHelper test) {
        var single = place(test, MACHINE);
        installSorting(test, single);
        single.getComponent().addUpgrades(Upgrade.MUFFLING, 1);
        slot(single, 4).setStack(new ItemStack(MekanismItems.ENERGY_TABLET.get()));
        single.getConfig().getConfig(TransmissionType.ITEM).setDataType(DataType.OUTPUT_2, RelativeSide.TOP);
        var pos = single.getBlockPos();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        single.setOwnerUUID(player.getUUID());
        single.getSecurity().setMode(SecurityMode.PRIVATE);

        putFactoryInputs(test, single, 0);
        power(test, single, 9L * BATCH_ENERGY);
        var steps = List.of(new UpgradeStep(Variant.BASIC, MekanismItems.BASIC_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ADVANCED, MekanismItems.ADVANCED_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ELITE, MekanismItems.ELITE_TIER_INSTALLER.asStack()),
                new UpgradeStep(Variant.ULTIMATE, MekanismItems.ULTIMATE_TIER_INSTALLER.asStack()));
        test.runAfterDelay(11, () -> {
            test.assertTrue(!savedWork(test, single).isEmpty()
                            && !single.saveWithoutMetadata(test.getLevel().registryAccess()).contains(FACTORY_WORK),
                    "The single reclaimer must write the original alpha.9 work format");
            upgradeAndResume(test, single, player, steps);
        });
    }

    private static void upgradeAndResume(GameTestHelper test, InductionReclaimerTile source, ServerPlayer owner, List<UpgradeStep> steps) {
        try {
            var snapshot = captureLines(test, source);
            long energy = source.energy().getEnergy();
            int paid = snapshot.stream().mapToInt(LineState::progress).sum();
            test.assertTrue(energy == 9L * BATCH_ENERGY - 60L * paid
                            && snapshot.stream().allMatch(line -> line.progress() > 0 && line.work().contains("roll", Tag.TAG_INT)),
                    "Every old line must have paid work and a sample, with the matching energy already deducted");
            if (steps.isEmpty()) {
                var restored = loadRegion(test, source);
                assertMigration(test, restored, owner, snapshot, energy);
                test.getLevel().setBlockEntity(restored);
                test.runAfterDelay(86, () -> {
                    for (int i = 0; i < restored.lineCount(); i++) {
                        assertFactoryHarvest(test, restored, i, snapshot.get(i).work().getInt("roll"));
                    }
                    test.assertTrue(restored.energy().getEnergy() == 0, "Only the unpaid portion of each batch may be charged after migration");
                    test.succeed();
                });
                test.getLevel().getServer().getPlayerList().remove(owner);
                return;
            }

            var step = steps.getFirst();
            var installer = step.installer().copy();
            owner.setItemInHand(InteractionHand.MAIN_HAND, installer);
            var pos = source.getBlockPos();
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
            test.assertTrue(installer.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction()
                            && source.isRemoved() && test.getLevel().getBlockState(pos).is(step.target().block()),
                    "The native installer must replace the machine with " + step.target());
            var upgraded = (InductionReclaimerTile) test.getLevel().getBlockEntity(pos);
            test.assertTrue(upgraded.lineCount() == step.target().lines(), "Wrong line count after upgrade to " + step.target());
            assertMigration(test, upgraded, owner, snapshot, energy);
            for (int i = source.lineCount(); i < upgraded.lineCount(); i++) {
                putFactoryInputs(test, upgraded, i);
            }
            test.runAfterDelay(9, () -> upgradeAndResume(test, upgraded, owner, steps.subList(1, steps.size())));
        } catch (RuntimeException | AssertionError error) {
            test.getLevel().getServer().getPlayerList().remove(owner);
            throw error;
        }
    }

    private static void assertMigration(GameTestHelper test, InductionReclaimerTile tile, ServerPlayer owner, List<LineState> expected,
                                        long energy) {
        test.assertTrue(tile.energy().getEnergy() == energy && slot(tile, 4).getStack().is(MekanismItems.ENERGY_TABLET.get())
                        && owner.getUUID().equals(tile.getOwnerUUID()) && tile.getSecurity().getMode() == SecurityMode.PRIVATE
                        && tile.getComponent().getUpgrades(Upgrade.MUFFLING) == 1
                        && tile.getConfig().getConfig(TransmissionType.ITEM).getDataType(RelativeSide.TOP) == DataType.OUTPUT_2
                        && MachineUpgrades.component(tile).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                        && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.SLAG_SORTING_AUGMENT.get())
                        && MachineUpgrades.stats(tile).byproductChance(2_500) == 5_000,
                "Power, charger, settings and the active specialization must be inherited");
        var actual = captureLines(test, tile);
        for (int i = 0; i < tile.lineCount(); i++) {
            var after = actual.get(i);
            var before = i < expected.size() ? expected.get(i) : LineState.EMPTY;
            test.assertTrue(after.progress() == before.progress() && after.work().equals(before.work())
                            && ItemStack.listMatches(after.slots(), before.slots()),
                    "Migration must preserve the full batch on line " + (i + 1) + " and initialize new lines empty");
        }
    }

    private static List<LineState> captureLines(GameTestHelper test, InductionReclaimerTile tile) {
        var saved = tile.saveWithoutMetadata(test.getLevel().registryAccess());
        var captured = new ArrayList<LineState>(tile.lineCount());
        for (int i = 0; i < tile.lineCount(); i++) {
            var slots = new ArrayList<ItemStack>(4);
            for (int port = 0; port < 4; port++) {
                slots.add(factorySlot(tile, i, port).getStack().copy());
            }
            var work = tile.lineCount() == 1 ? saved.getCompound(WORK) : saved.getList(FACTORY_WORK, Tag.TAG_COMPOUND).getCompound(i);
            captured.add(new LineState(slots, tile.progressTicks(i), work));
        }
        return captured;
    }

    private record UpgradeStep(Variant target, ItemStack installer) {
    }

    private record LineState(List<ItemStack> slots, int progress, CompoundTag work) {
        private static final LineState EMPTY = new LineState(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY),
                0, new CompoundTag());
    }

    private static void putFactoryInputs(GameTestHelper test, InductionReclaimerTile tile, int line) {
        var scrap = switch (line % 3) {
            case 0 -> Items.IRON_PICKAXE;
            case 1 -> Items.GOLDEN_PICKAXE;
            default -> Items.IRON_CHESTPLATE;
        };
        var worn = damaged(new ItemStack(scrap));
        worn.setDamageValue(worn.getDamageValue() - line);
        var flux = new ItemStack(line % 2 == 0 ? Items.SAND : Items.RED_SAND);
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(line, worn, false).isEmpty()
                        && port(test, tile, RelativeSide.BACK).insertItem(line, flux, false).isEmpty(),
                "Materials must be addressable by line through the MEK item ports");
    }

    private static void assertFactoryHarvest(GameTestHelper test, InductionReclaimerTile tile, int line, int roll) {
        boolean gold = line % 3 == 1;
        var ingots = new ItemStack(gold ? Items.GOLD_INGOT : Items.IRON_INGOT, line % 3 == 2 ? 3 : 1);
        var slag = roll < 5_000 ? new ItemStack(gold ? Items.GOLD_NUGGET : Items.IRON_NUGGET) : ItemStack.EMPTY;
        test.assertTrue(ItemStack.matches(port(test, tile, RelativeSide.FRONT).extractItem(line, 64, false), ingots)
                        && ItemStack.matches(port(test, tile, RelativeSide.RIGHT).extractItem(line, 64, false), slag)
                        && factorySlot(tile, line, 0).isEmpty() && factorySlot(tile, line, 1).isEmpty()
                        && tile.progressTicks(line) == 0 && factoryWork(test, tile, line).isEmpty(),
                "Line " + (line + 1) + " must commit using its own recipe and recorded sample");
    }

    private static IInventorySlot factorySlot(InductionReclaimerTile tile, int line, int port) {
        return slot(tile, line * 4 + port + (line == 0 ? 0 : 1));
    }

    private static CompoundTag factoryWork(GameTestHelper test, InductionReclaimerTile tile, int line) {
        return tile.saveWithoutMetadata(test.getLevel().registryAccess()).getList(FACTORY_WORK, Tag.TAG_COMPOUND).getCompound(line);
    }

    private static void assertData(GameTestHelper test) {
        for (String id : List.of("induction_reclaimer", "slag_sorting_augment", "metal_reclaiming/iron_pickaxe",
                "metal_reclaiming/iron_chestplate", "metal_reclaiming/golden_pickaxe")) {
            test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", id)).isPresent(),
                    "Missing registered recipe " + id);
        }
        var ops = test.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var outOfRange = JsonParser.parseString(override("iron_pickaxe", "iron", 10_001, true));
        test.assertTrue(MetalReclaimingRecipe.CODEC.codec().parse(ops, outOfRange).error().isPresent(),
                "A byproduct probability above certainty must fail recipe validation");
    }

    private static ItemStack damaged(ItemStack stack) {
        stack.setDamageValue(stack.getMaxDamage() - 1);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Worn test part"));
        return stack;
    }

    private static InductionReclaimerTile place(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, InductionReclaimerBlocks.BLOCK.get());
        return test.getBlockEntity(pos);
    }

    private static void installSorting(GameTestHelper test, InductionReclaimerTile tile) {
        test.assertTrue(MachineUpgrades.installComponent(tile, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, new ItemStack(EnthalpyItems.SLAG_SORTING_AUGMENT.get())) == InstallResult.INSTALLED,
                "The component and specialist must fit the reclaimer");
    }

    private static IItemHandler port(GameTestHelper test, InductionReclaimerTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "Missing configured item port " + side);
        return handler;
    }

    private static void putInputs(GameTestHelper test, InductionReclaimerTile tile, ItemStack scrap, ItemStack flux) {
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(0, scrap, false).isEmpty()
                        && port(test, tile, RelativeSide.BACK).insertItem(0, flux, false).isEmpty(),
                "Native item capabilities must accept damaged scrap and a separate flux");
    }

    private static void power(GameTestHelper test, InductionReclaimerTile tile, long joules) {
        var handler = test.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), Direction.UP);
        int fe = EnergyUnit.FORGE_ENERGY.convertToAsInt(joules);
        test.assertTrue(handler != null && handler.receiveEnergy(fe, false) == fe && tile.energy().getEnergy() == joules,
                "Top FE input must stage the exact power budget");
    }

    private static void assertHarvest(GameTestHelper test, InductionReclaimerTile tile, ItemStack result, ItemStack byproduct) {
        var primary = port(test, tile, RelativeSide.FRONT).extractItem(0, 64, false);
        var secondary = port(test, tile, RelativeSide.RIGHT).extractItem(0, 64, false);
        test.assertTrue(ItemStack.matches(primary, result) && ItemStack.matches(secondary, byproduct)
                        && slot(tile, 0).isEmpty() && slot(tile, 1).isEmpty() && slot(tile, 2).isEmpty() && slot(tile, 3).isEmpty()
                        && tile.energy().getEnergy() == 0 && tile.progressTicks() == 0 && savedWork(test, tile).isEmpty(),
                "Outputs, paid inputs and energy must settle exactly once");
    }

    private static IInventorySlot slot(InductionReclaimerTile tile, int index) {
        return tile.getInventorySlots(null).get(index);
    }

    private static CompoundTag savedWork(GameTestHelper test, InductionReclaimerTile tile) {
        return tile.saveWithoutMetadata(test.getLevel().registryAccess()).getCompound(WORK);
    }

    private static int readRoll(GameTestHelper test, InductionReclaimerTile tile) {
        return readRoll(test, savedWork(test, tile));
    }

    private static int readRoll(GameTestHelper test, CompoundTag work) {
        int roll = work.getInt("roll");
        test.assertTrue(work.contains("roll", Tag.TAG_INT) && roll >= 0 && roll < 10_000, "One hidden sample must exist for each paid batch");
        return roll;
    }

    private static InductionReclaimerTile loadRegion(GameTestHelper test, InductionReclaimerTile tile) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.getChunkSource().save(true);
        var chunk = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var restored = (InductionReclaimerTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
        restored.setLevel(level);
        return restored;
    }
}
