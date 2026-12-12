package dev.mekenthalpy.tests;

import cofh.lib.api.control.ISecurable.AccessMode;
import cofh.lib.util.helpers.SecurityHelper;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mekanism.api.Upgrade;
import mekanism.common.config.MekanismConfig;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RedstoneFactoryGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty")
    public static void thermalLaneReusesWorkBudgetButRechecksOutputAndEnergy(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var parts = MachineParts.get(tile);
        test.assertTrue(parts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), Upgrade.SPEED.getMax())), "Install stock speed upgrades");
        var in = new ItemStack(Items.CRACKED_POLISHED_BLACKSTONE_BRICKS, 12);
        int cost = RedstoneFactoryThermal.find(in).energy();
        var slots = inventory(tile);
        var power = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new);
        int result = Variant.BASIC.outputStart(0);
        int groups = Math.min(5, RedstoneFactoryThermal.basePower(Variant.BASIC) * 10 / cost);
        test.assertTrue(groups > 1 && power.receiveEnergy(cost * groups, false) == cost * groups, "Supply an exact multi-batch budget. Cost " + cost);
        slots.setStackInSlot(0, in);
        RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
        test.assertTrue(tile.energy() == 0 && tile.currentUse() == groups * cost && slots.getStackInSlot(0).getCount() == 12 - groups
                        && slots.getStackInSlot(result).getCount() == groups && slots.getStackInSlot(result).is(Items.NETHER_BRICK),
                "One Thermal lane completes every fully funded micro recipe in one tick");
        slots.setStackInSlot(result, new ItemStack(Items.NETHER_BRICK, 63));
        power.receiveEnergy(cost * 2, false);
        RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
        test.assertTrue(tile.energy() == cost && slots.getStackInSlot(result).getCount() == 64 && tile.currentUse() == cost,
                "Stop without charging for a blocked output");
        System.out.println("MKE_THERMAL_SUBTICK batches=" + groups + " cost=" + cost);
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void unclaimedThermalOwnershipFollowsOnlySuccessfulInstallers(GameTestHelper test) {
        var level = test.getLevel();
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.REDSTONE_FURNACE);
        var pos = source.getBlockPos();
        var installer = nearby(test);
        var visitor = nearby(test);
        test.assertTrue(SecurityHelper.isDefaultProfile(source.securityControl().getOwner()), "Start with the actual CoFH placeholder");
        installer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(installer, pos).consumesAction(), "Convert the unclaimed furnace");
        var basic = (RedstoneFactoryTile) level.getBlockEntity(pos);
        int privateButton = FactoryControls.SECURITY_BUTTON + AccessMode.PRIVATE.ordinal();
        test.assertTrue(installer.getGameProfile().equals(basic.owner()) && !basic.changeControls(visitor, privateButton)
                        && basic.changeControls(installer, privateButton) && !basic.canAccess(visitor)
                        && basic.changeControls(installer, FactoryControls.SECURITY_BUTTON),
                "The converting player controls security, a visitor does not");
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(visitor, pos).consumesAction(), "Upgrade a public machine as a visitor");
        var advanced = (RedstoneFactoryTile) level.getBlockEntity(pos);
        test.assertTrue(installer.getGameProfile().equals(advanced.owner()), "Keep the existing owner when another player upgrades");

        var legacy = advanced.saveWithoutMetadata();
        var profile = SecurityHelper.DEFAULT_GAME_PROFILE;
        legacy.getCompound("owner").putUUID("uuid", profile.getId());
        legacy.getCompound("owner").putString("name", profile.getName());
        advanced.load(legacy);
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ULTIMATE_TIER_INSTALLER.get()));
        test.assertTrue(advanced.canAccess(visitor) && useInstaller(visitor, pos) == InteractionResult.FAIL
                        && SecurityHelper.isDefaultProfile(advanced.owner()) && visitor.getMainHandItem().getCount() == 1,
                "Visiting or using the wrong installer must not claim a legacy machine");
        installer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ELITE_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(installer, pos).consumesAction(), "Upgrade a legacy unclaimed factory");
        var elite = (RedstoneFactoryTile) level.getBlockEntity(pos);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, elite);
        test.assertTrue(installer.getGameProfile().equals(restored.owner()) && restored.changeControls(installer, privateButton)
                        && !restored.canAccess(visitor), "Claim only the placeholder and persist the real owner");
        test.setBlock(FACTORY, Variant.ULTIMATE.block());
        var ultimate = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var saved = ultimate.saveWithoutMetadata();
        saved.put("owner", legacy.getCompound("owner").copy());
        ultimate.load(saved);
        var placed = placePortable(test, ultimate, installer);
        test.assertTrue(installer.getGameProfile().equals(placed.owner()), "Reclaim a legacy ultimate factory on placement");
        var moved = placePortable(test, placed, visitor);
        test.assertTrue(installer.getGameProfile().equals(moved.owner()), "Moving another player's public machine keeps its real owner");
        System.out.println("MKE_FACTORY_OWNER_OK unclaimed conversion, visitor upgrade, legacy upgrade and placement, private access");
        test.succeed();
    }

    private static RedstoneFactoryTile placePortable(GameTestHelper test, RedstoneFactoryTile tile, Player placer) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var drops = Block.getDrops(tile.getBlockState(), level, pos, tile, placer, new ItemStack(Items.DIAMOND_PICKAXE));
        test.assertTrue(drops.size() == 1, "Only one portable factory");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        placer.setItemInHand(InteractionHand.MAIN_HAND, drops.get(0));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, .5, 0), Direction.UP, pos.below(), false);
        var use = new UseOnContext(placer, InteractionHand.MAIN_HAND, hit);
        test.assertTrue(drops.get(0).getItem().useOn(use).consumesAction() && placer.getMainHandItem().isEmpty(),
                "Place the carried factory with its own block item");
        return (RedstoneFactoryTile) level.getBlockEntity(pos);
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void nativeUpgradesKeepThePaidBudgetAndStoredEnergy(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC.block());
        var original = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var parts = MachineParts.get(original);
        int multiplier = MekanismConfig.general.maxUpgradeMultiplier.get();
        int recipeCost = RedstoneFactoryThermal.find(new ItemStack(Items.RAW_IRON)).energy();
        int expectedCost = (int) Math.ceil(recipeCost / (double) multiplier);
        int stored = original.variant().capacity() + 7;
        var speed = new ItemStack(MekanismItems.SPEED_UPGRADE.get(), Upgrade.SPEED.getMax() + 1);
        var energy = new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), Upgrade.ENERGY.getMax() + 1);
        var muffling = new ItemStack(MekanismItems.MUFFLING_UPGRADE.get(), Upgrade.MUFFLING.getMax() + 1);
        test.assertTrue(parts.install(0, speed) && speed.getCount() == 1 && parts.install(1, energy) && energy.getCount() == 1
                && parts.install(2, muffling) && muffling.getCount() == 1 && !parts.install(1, speed), "Match the native upgrade types and maximum item counts");
        var power = original.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        test.assertTrue(power.getMaxEnergyStored() == original.variant().capacity() * multiplier
                && power.receiveEnergy(stored, true) == stored && original.energy() == 0
                && power.receiveEnergy(stored, false) == stored && parts.remove(1).isEmpty(), "Simulate charging and protect the excess FE before removing energy upgrades");
        inventory(original).setStackInSlot(0, new ItemStack(Items.RAW_IRON));

        test.runAfterDelay(2, () -> {
            int paid = original.paid(0);
            test.assertTrue(paid > 0 && paid < expectedCost && original.getBlockState().getValue(BlockStateProperties.LIT)
                    && original.getBlockState().getValue(RedstoneFactoryBlock.MUFFLED), "A running factory must keep its work state while muffled");
            var installer = nearby(test);
            installer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
            test.assertTrue(useInstaller(installer, original.getBlockPos()).consumesAction(), "Use the native installer on the upgraded factory");
            var upgraded = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, upgraded);
            test.getLevel().setBlockEntity(restored);
            var installed = MachineParts.get(restored);
            test.assertTrue(restored.paid(0) == paid && restored.energy() == stored - paid
                            && installed.copyAt(0).getCount() == Upgrade.SPEED.getMax()
                            && installed.copyAt(1).getCount() == Upgrade.ENERGY.getMax() && installed.isMuffled(),
                    "Keep all native upgrades, the discounted invoice and the buffer through conversion and region readback");
            test.assertTrue(installed.remove(1).getCount() == Upgrade.ENERGY.getMax()
                    && installed.remove(2).getCount() == Upgrade.MUFFLING.getMax(), "Remove parts once the upgraded capacity can hold the buffer");
            test.succeedWhen(() -> {
                test.assertTrue(inventory(restored).getStackInSlot(Variant.ADVANCED.outputStart(0)).is(Items.IRON_INGOT)
                                && restored.energy() == stored - expectedCost && !restored.getBlockState().getValue(RedstoneFactoryBlock.MUFFLED),
                        "The existing batch keeps its original discounted cost after an upgrade is removed");
                System.out.println("MKE_FACTORY_NATIVE_UPGRADE_CHECK base=" + recipeCost + " paid=" + expectedCost);
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void simultaneousRecipesUseThermalEnergyAndIgnoreBlockedLine(GameTestHelper test) {
        test.setBlock(FACTORY, RedstoneFactoryBlock.BLOCK.get());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var iron = new ItemStack(Items.RAW_IRON);
        var fish = new ItemStack(Items.COD);
        var gold = new ItemStack(Items.RAW_GOLD);
        int ironCost = RedstoneFactoryThermal.find(iron).energy();
        int fishCost = RedstoneFactoryThermal.find(fish).energy();
        int goldCost = RedstoneFactoryThermal.find(gold).energy();
        test.assertTrue(ironCost == 2_000 && fishCost == 1_000 && goldCost == 2_000, "Read actual Thermal ore and food costs");

        var ports = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var front = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        test.assertTrue(ports.getSlots() == 3 && front.getSlots() == 3 && !front.insertItem(0, iron, true).isEmpty(),
                "Input and output sides must expose three independent routes");
        test.assertTrue(ports.insertItem(0, iron, false).isEmpty() && ports.insertItem(1, fish, false).isEmpty()
                        && ports.insertItem(2, gold, false).isEmpty(), "Each lane must accept a different official Thermal recipe");
        var local = inventory(tile);
        local.setStackInSlot(3, new ItemStack(Items.STONE, 64));
        var power = tile.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        test.assertTrue(power.receiveEnergy(ironCost + fishCost + goldCost, false) == ironCost + fishCost + goldCost
                        && power.extractEnergy(100, false) == 0, "The shared FE buffer must accept the exact three-batch budget");

        test.runAfterDelay(12, () -> {
            test.assertTrue(tile.paid(0) == 0 && tile.paid(1) > 0 && tile.paid(2) > 0
                            && tile.energy() == ironCost + fishCost + goldCost - tile.paid(1) - tile.paid(2), "Only the unblocked lanes can debit FE");
            test.runAfterDelay(100, () -> {
                test.assertTrue(local.getStackInSlot(3).is(Items.STONE) && local.getStackInSlot(0).is(Items.RAW_IRON)
                                && local.getStackInSlot(4).is(Items.COOKED_COD) && local.getStackInSlot(5).is(Items.GOLD_INGOT)
                                && tile.energy() == ironCost, "Other lines must finish while the blocked iron is untouched");
                test.assertTrue(front.extractItem(0, 64, false).getCount() == 64, "Removing the blocker through the output capability must work");
                test.runAfterDelay(106, () -> {
                    test.assertTrue(ItemStack.matches(front.extractItem(0, 64, false), new ItemStack(Items.IRON_INGOT))
                                    && tile.energy() == 0 && local.getStackInSlot(0).isEmpty()
                                    && local.getStackInSlot(4).getCount() == 1 && local.getStackInSlot(5).getCount() == 1,
                            "Unblocking must commit the last line once and spend the last 2,000 FE");
                    System.out.println("MKE_REDSTONE_FACTORY three_recipes_fe=" + (ironCost + fishCost + goldCost));
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void installerMigratesLiveNativeWorkAndSecurityWithoutSpills(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.REDSTONE_FURNACE);
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var owner = nearby(test);
        var visitor = nearby(test);
        source.securityControl().setOwner(owner.getGameProfile());
        source.securityControl().setAccess(AccessMode.PRIVATE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(visitor, pos) == InteractionResult.FAIL && level.getBlockEntity(pos) == source,
                "A visitor cannot convert a private furnace");
        source.getSlot(2).setItemStack(new ItemStack(Items.STONE));
        test.assertTrue(useInstaller(owner, pos) == InteractionResult.FAIL && owner.getMainHandItem().getCount() == 1
                        && source.getSlot(2).getItemStack().is(Items.STONE), "A configured source with a charge item must stay untouched");
        source.getSlot(2).setItemStack(ItemStack.EMPTY);

        source.getSlot(1).setItemStack(new ItemStack(Items.IRON_INGOT, 2));
        source.getSlot(0).setItemStack(new ItemStack(Items.RAW_IRON));
        source.getXpStorage().setXpStored(9);
        source.getEnergyStorage().setEnergyStored(2_000);
        test.assertTrue(MachineParts.get(source).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8)), "Source must accept the MEK speed upgrades");

        boolean[] converted = {false};
        test.onEachTick(() -> {
            if (converted[0]) {
                return;
            }
            int remaining = source.saveWithoutMetadata().getInt("Proc");
            if (remaining <= 0 || remaining >= 2_000) {
                return;
            }
            converted[0] = true;
            int paid = 2_000 - remaining;
            var facing = source.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty(), "The real Forge event must consume one Basic installer");
            test.assertTrue(level.getBlockEntity(pos) instanceof RedstoneFactoryTile, "The native furnace must be replaced by the factory");
            var factory = (RedstoneFactoryTile) level.getBlockEntity(pos);
            assertTransfer(test, factory, owner, visitor, paid, remaining);
            test.assertTrue(factory.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == facing
                            && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
                    "Conversion must keep direction and must not spill a copy of the transferred inventory");
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            assertTransfer(test, restored, owner, visitor, paid, remaining);
            level.setBlockEntity(restored);
            test.runAfterDelay(24, () -> {
                test.assertTrue(restored.energy() == 0 && restored.paid(0) == 0 && inventory(restored).getStackInSlot(0).isEmpty()
                                && inventory(restored).getStackInSlot(3).is(Items.IRON_INGOT) && inventory(restored).getStackInSlot(3).getCount() == 3,
                        "Only the remaining FE must be charged on readback and the imported batch must finish once");
                test.assertTrue(restored.xp() >= 9 && !restored.claimXp(visitor) && restored.claimXp(owner) && restored.xp() == 0,
                        "Imported XP must be claimable exclusively by a permitted player");
                System.out.println("MKE_REDSTONE_FACTORY inherited_paid_fe=" + paid + " finishing_fe=" + remaining);
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void portableFactoryDropKeepsWorkAndPartsAsASingleItem(GameTestHelper test) {
        var destination = new BlockPos(2, 1, 0);
        test.setBlock(FACTORY, RedstoneFactoryBlock.BLOCK.get());
        test.setBlock(destination, RedstoneFactoryBlock.BLOCK.get());
        var source = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var target = (RedstoneFactoryTile) test.getBlockEntity(destination);
        var feed = new ItemStack(Items.RAW_IRON);
        source.acceptTransfer(feed, ItemStack.EMPTY, List.of(new ItemStack(Items.IRON_INGOT)), 150, 8, null, 0, RedstoneFactoryThermal.find(feed), 200, null);
        MachineParts.get(source).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 4));
        var legacy = source.saveWithoutMetadata();
        var work = legacy.getList("paid_work", Tag.TAG_COMPOUND).getCompound(0);
        var plan = work.getCompound("plan");
        plan.put("output", new ItemStack(Items.IRON_INGOT).save(new CompoundTag()));
        plan.remove("products");
        work.remove("outputs");
        source.load(legacy);
        test.assertTrue(source.paid(0) == 200, "A redstone factory must load its old deterministic work format");
        var drops = Block.getDrops(source.getBlockState(), test.getLevel(), source.getBlockPos(), source, null, new ItemStack(Items.DIAMOND_PICKAXE));
        test.assertTrue(drops.size() == 1 && drops.get(0).is(RedstoneFactoryBlock.ITEM.get()), "The factory must drop one block with all state");
        var item = drops.get(0);
        test.assertTrue(BlockItem.updateCustomBlockEntityTag(test.getLevel(), nearby(test), target.getBlockPos(), item),
                "The actual placement path must read the carried state");
        test.assertTrue(MachineParts.get(target).copyAt(0).getCount() == 4 && target.paid(0) == 200 && target.energy() == 150 && target.xp() == 8
                        && inventory(target).getStackInSlot(0).is(Items.RAW_IRON) && inventory(target).getStackInSlot(3).is(Items.IRON_INGOT),
                "Parts, power, experience, paid work and item slots must travel together");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void nativeInstallersCarryEveryOldLaneThroughHigherTiers(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        var basic = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var owner = nearby(test);
        var visitor = nearby(test);
        int budget = fullBudget();
        basic.acceptTransfer(ItemStack.EMPTY, ItemStack.EMPTY, List.of(), budget, 40, owner.getGameProfile(),
                AccessMode.PRIVATE.ordinal(), null, 0, null);
        test.assertTrue(MachineParts.get(basic).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 2)), "The basic factory must accept speed upgrades");
        fillNewLanes(basic, 0);
        test.assertTrue(basic.saveWithoutMetadata().getCompound("items").getInt("Size") == 6, "The basic tier must retain its existing inventory format");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ELITE_TIER_INSTALLER.get()));
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.ADVANCED_TIER_INSTALLER.get()));
        test.assertTrue(useInstaller(owner, basic.getBlockPos()) == InteractionResult.FAIL && owner.getMainHandItem().getCount() == 1
                        && useInstaller(visitor, basic.getBlockPos()) == InteractionResult.FAIL && visitor.getMainHandItem().getCount() == 1,
                "Skipped tiers and unauthorized installers must leave the source and both installers intact");
        var installers = List.of(MekanismItems.ADVANCED_TIER_INSTALLER.get(), MekanismItems.ELITE_TIER_INSTALLER.get(),
                MekanismItems.ULTIMATE_TIER_INSTALLER.get());
        test.runAfterDelay(5, () -> advanceAndResume(test, basic, owner, visitor, installers, budget));
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void nineLinesCanFinishTheirOwnRecipesAroundBlockedOutputs(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.ULTIMATE.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 4));
        int lines = tile.variant().lines();
        var inputs = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(IllegalStateException::new);
        var outputs = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        var buffer = tile.getCapability(ForgeCapabilities.ENERGY, Direction.UP).orElseThrow(IllegalStateException::new);
        var battery = fullBudget();
        test.assertTrue(inputs.getSlots() == 9 && outputs.getSlots() == 9 && buffer.getMaxEnergyStored() == Variant.ULTIMATE.capacity()
                        && buffer.receiveEnergy(battery, false) == battery, "Ultimate must expose nine aligned ports and the enlarged FE buffer");
        var stock = inventory(tile);
        for (int lane = 0; lane < lines; lane++) {
            test.assertTrue(inputs.insertItem(lane, feed(lane), false).isEmpty(), "This lane must accept its Thermal recipe");
        }
        stock.setStackInSlot(lines + 8, new ItemStack(Items.STONE, 64));
        test.runAfterDelay(7, () -> {
            int paid = tile.paid(0);
            test.assertTrue(paid > 0 && tile.paid(8) == 0 && tile.energy() == battery - 8 * paid,
                    "Only eight unblocked lanes may begin to charge");
            stock.setStackInSlot(lines, new ItemStack(Items.STONE, 64));
            test.runAfterDelay(42, () -> {
                for (int lane = 1; lane < 8; lane++) {
                    test.assertTrue(ItemStack.matches(outputs.getStackInSlot(lane), product(lane)) && inputs.getStackInSlot(lane).isEmpty(),
                            "The unblocked lane must commit its own untouched recipe result");
                }
                int owed = cost(0) - paid + cost(8);
                test.assertTrue(tile.paid(0) == paid && tile.paid(8) == 0 && tile.energy() == owed
                                && ItemStack.matches(inputs.getStackInSlot(0), feed(0)) && ItemStack.matches(inputs.getStackInSlot(8), feed(8)),
                        "The blocked lanes must keep raw materials and any paid FE without holding up other lanes");
                test.assertTrue(outputs.extractItem(0, 64, false).getCount() == 64 && outputs.extractItem(8, 64, false).getCount() == 64,
                        "Both blockages must be removable through the original output port");
                test.runAfterDelay(39, () -> {
                    for (int lane = 0; lane < lines; lane++) {
                        test.assertTrue(ItemStack.matches(outputs.getStackInSlot(lane), product(lane)) && inputs.getStackInSlot(lane).isEmpty()
                                        && tile.paid(lane) == 0, "Each line must produce once, including both recovered lines");
                    }
                    test.assertTrue(tile.energy() == 0, "Nine mixed batches must debit the exact thermal budget");
                    System.out.println("MKE_REDSTONE_FACTORY_ULTIMATE total_fe=" + battery + " products=9 blocked_lines=2");
                    test.succeed();
                });
            });
        });
    }

    private static void advanceAndResume(GameTestHelper test, RedstoneFactoryTile source, Player owner, Player visitor,
                                         List<? extends Item> remainingSteps, int budget) {
        var level = test.getLevel();
        var pos = source.getBlockPos();
        var before = recordLanes(source);
        int stored = source.energy();
        test.assertTrue(before.stream().allMatch(lane -> lane.paid() > 0) && stored == budget - before.stream().mapToInt(Lane::paid).sum(),
                "Every inherited line must have a partially paid recipe and actual FE debited before the transition");
        if (remainingSteps.isEmpty()) {
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, source);
            assertTierMigration(test, restored, owner, visitor, before, stored);
            level.setBlockEntity(restored);
            test.runAfterDelay(72, () -> {
                var stock = inventory(restored);
                for (int lane = 0; lane < restored.variant().lines(); lane++) {
                    test.assertTrue(stock.getStackInSlot(lane).isEmpty() && restored.paid(lane) == 0
                                    && ItemStack.matches(stock.getStackInSlot(9 + lane), product(lane).copyWithCount(lane + 2)),
                            "Each migrated recipe must add precisely one item to its original output slot");
                }
                test.assertTrue(restored.energy() == 0 && restored.xp() >= 40, "Finishing the transferred work may only debit unpaid FE");
                System.out.println("MKE_REDSTONE_FACTORY_TIERS remaining_fe=" + stored + " inherited_fe=" + (budget - stored));
                test.succeed();
            });
            return;
        }

        var next = source.variant().next();
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(remainingSteps.get(0)));
        test.assertTrue(useInstaller(owner, pos).consumesAction() && owner.getMainHandItem().isEmpty() && source.isRemoved()
                        && level.getBlockState(pos).is(next.block()), "The native installer must convert exactly once into " + next);
        var upgraded = (RedstoneFactoryTile) level.getBlockEntity(pos);
        assertTierMigration(test, upgraded, owner, visitor, before, stored);
        fillNewLanes(upgraded, before.size());
        test.runAfterDelay(4, () -> advanceAndResume(test, upgraded, owner, visitor, remainingSteps.subList(1, remainingSteps.size()), budget));
    }

    private static void assertTierMigration(GameTestHelper test, RedstoneFactoryTile tile, Player owner, Player visitor, List<Lane> before, int stored) {
        var buffer = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        test.assertTrue(tile.energy() == stored && buffer.getMaxEnergyStored() == tile.variant().capacity() && tile.xp() == 40
                        && MachineParts.get(tile).copyAt(0).getCount() == 2 && tile.canAccess(owner) && !tile.canAccess(visitor)
                        && tile.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST,
                "Capacity, actual energy, speed part, experience, security and direction must remain consistent across tiers and disk readback");
        var after = recordLanes(tile);
        for (int lane = 0; lane < after.size(); lane++) {
            var saved = lane < before.size() ? before.get(lane) : Lane.EMPTY;
            var observed = after.get(lane);
            test.assertTrue(ItemStack.matches(saved.input(), observed.input()) && ItemStack.matches(saved.output(), observed.output())
                            && saved.paid() == observed.paid(), "Migrated slots and paid work must keep line " + (lane + 1) + " and new lines must be empty");
        }
    }

    private static List<Lane> recordLanes(RedstoneFactoryTile tile) {
        int lines = tile.variant().lines();
        var list = new ArrayList<Lane>(lines);
        var stock = inventory(tile);
        for (int lane = 0; lane < lines; lane++) {
            list.add(new Lane(stock.getStackInSlot(lane).copy(), stock.getStackInSlot(lines + lane).copy(), tile.paid(lane)));
        }
        return list;
    }

    private static void fillNewLanes(RedstoneFactoryTile tile, int first) {
        var stock = inventory(tile);
        int lines = tile.variant().lines();
        for (int lane = first; lane < lines; lane++) {
            stock.setStackInSlot(lane, feed(lane));
            stock.setStackInSlot(lines + lane, product(lane).copyWithCount(lane + 1));
        }
    }

    private static int fullBudget() {
        int energy = 0;
        for (int lane = 0; lane < Variant.ULTIMATE.lines(); lane++) {
            energy += cost(lane);
        }
        return energy;
    }

    private static int cost(int lane) { return RedstoneFactoryThermal.find(feed(lane)).energy(); }

    private static ItemStack feed(int lane) {
        return new ItemStack(switch (lane % 3) {
            case 0 -> Items.RAW_IRON;
            case 1 -> Items.COD;
            default -> Items.RAW_GOLD;
        });
    }

    private static ItemStack product(int lane) {
        return new ItemStack(switch (lane % 3) {
            case 0 -> Items.IRON_INGOT;
            case 1 -> Items.COOKED_COD;
            default -> Items.GOLD_INGOT;
        });
    }

    private record Lane(ItemStack input, ItemStack output, int paid) {
        private static final Lane EMPTY = new Lane(ItemStack.EMPTY, ItemStack.EMPTY, 0);
    }

    private static void assertTransfer(GameTestHelper test, RedstoneFactoryTile tile, Player owner, Player visitor, int paid, int stored) {
        var items = inventory(tile);
        test.assertTrue(tile.paid(0) == paid && tile.energy() == stored && tile.xp() == 9 && MachineParts.get(tile).copyAt(0).getCount() == 8
                        && tile.canAccess(owner) && !tile.canAccess(visitor) && items.getStackInSlot(0).is(Items.RAW_IRON)
                        && ItemStack.matches(items.getStackInSlot(3), new ItemStack(Items.IRON_INGOT, 2)),
                "Line one must retain the native feed, output, paid work, FE, security, XP and installed speeds");
        test.assertTrue(items.getStackInSlot(1).isEmpty() && items.getStackInSlot(2).isEmpty() && tile.paid(1) == 0 && tile.paid(2) == 0,
                "New lanes must start empty and unpaid");
    }

    static IItemHandlerModifiable inventory(RedstoneFactoryTile tile) {
        return (IItemHandlerModifiable) tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
    }

    static Player nearby(GameTestHelper test) {
        var player = FakePlayerFactory.get(test.getLevel(), new GameProfile(UUID.randomUUID(), "redstone-test"));
        BlockPos pos = test.absolutePos(FACTORY);
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 2);
        return player;
    }

    static InteractionResult useInstaller(Player player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        MinecraftForge.EVENT_BUS.post(event);
        return event.isCanceled() ? event.getCancellationResult() : InteractionResult.PASS;
    }
}
