package dev.mekenthalpy.tests;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import java.util.List;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityLogisticalTransporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlock;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.TankBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.TankItemStorageWrapper;
import net.p3pp3rf1y.sophisticatedstorage.item.StackStorageWrapper;
import net.p3pp3rf1y.sophisticatedstorage.item.StorageTierUpgradeItem;
import net.p3pp3rf1y.sophisticatedstorage.item.WoodStorageBlockItem;

@GameTestHolder("mekenthalpyaddonqa")
@PrefixGameTestTemplate(false)
public final class SophisticatedHoldingTest {
    @GameTest(template = "phase2", batch = "sophisticatedHolding")
    public static void theRealAnvilAcceptsAllItemStorageTiersAndCapacityFollowsTheBlock(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.enchantAllTiers(test);
        }
    }

    @GameTest(template = "phase2", batch = "sophisticatedHolding", timeoutTicks = 230)
    public static void theNativeStackUpgradeAndMekanismTransporterShareTheExpandedLimit(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.stackUpgradeAndPipe(test);
        }
    }

    @GameTest(template = "phase2", batch = "sophisticatedHolding")
    public static void packedWoodAndShulkerKeepOverflowAfterSaveBreakAndGrindstone(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.packedOverflow(test);
        }
    }

    @GameTest(template = "phase2", batch = "sophisticatedHolding")
    public static void mixedHoldingLevelsStaySeparateAndTierUpgradesKeepMatchingDoubleChests(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.doubleChestUpgrade(test);
        }
    }

    @GameTest(template = "phase2", batch = "sophisticatedHolding")
    public static void enchantedTanksKeepWaterThroughItemPlacementAndDisenchanting(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.tankItemAndOverflow(test);
        }
    }

    @GameTest(template = "phase2", batch = "sophisticatedHolding")
    public static void matchingTankSectionsKeepHoldingAndFluidWhenUpgradedAndSplit(GameTestHelper test) {
        if (installed(test)) {
            SophisticatedHoldingScenarios.tankGroupUpgradeAndSplit(test);
        }
    }

    private static boolean installed(GameTestHelper test) {
        if (ModList.get().isLoaded("sophisticatedstorage")) {
            return true;
        }
        test.succeed();
        return false;
    }
}

// NeoForge loads GameTest holders even when their namespace is disabled.
final class SophisticatedHoldingScenarios {
    private static final String MOD = "sophisticatedstorage";
    private static final BlockPos TARGET = new BlockPos(4, 1, 2);
    private static final BlockPos MENU = new BlockPos(1, 1, 1);

    static void enchantAllTiers(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperienceLevels(40);
        test.setBlock(MENU, Blocks.ANVIL);
        var anvil = new AnvilMenu(41, player.getInventory(), ContainerLevelAccess.create(test.getLevel(), test.absolutePos(MENU)));
        var holding = HoldingTest.enchantment(test);
        int enchanted = 0;
        for (var holder : BuiltInRegistries.ITEM.getTag(SophisticatedHolding.CONTAINERS).orElseThrow()) {
            var stack = new ItemStack(holder.value());
            test.assertTrue(stack.isEnchantable() && stack.isPrimaryItemFor(holding) && stack.getEnchantmentValue() > 0,
                    "The enchanting table must include " + holder.value());
            anvil.getSlot(0).set(stack);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
            assertHolding(test, anvil.getSlot(2).getItem());
            enchanted++;
        }
        test.assertTrue(enchanted == 42, "All six tiers of all seven item storage families must accept the enchanted book");
        for (String name : List.of("chest", "barrel", "shulker_box", "limited_barrel_4")) {
            var plain = place(test, player, TARGET, item(name));
            int nativeLimit = plain.getStorageWrapper().getInventoryHandler().getBaseSlotLimit();
            test.getLevel().removeBlock(plain.getBlockPos(), false);
            var storage = place(test, player, TARGET, enchanted(test, name));
            test.assertTrue(storage.getStorageWrapper().getInventoryHandler().getBaseSlotLimit() == 3 * nativeLimit,
                    "The placed storage must triple its actual native slot limit: " + name);
            test.getLevel().removeBlock(storage.getBlockPos(), false);
        }
        test.succeed();
    }

    static void stackUpgradeAndPipe(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var chest = place(test, player, TARGET, enchanted(test, "netherite_chest"));
        var wrapper = chest.getStorageWrapper();
        var upgrade = item("stack_upgrade_tier_4");
        test.assertTrue(wrapper.getInventoryHandler().getBaseSlotLimit() == 192
                        && wrapper.getUpgradeHandler().insertItem(0, upgrade, false).isEmpty(),
                "A regular chest slot expands from 64 to 192 and accepts a native stack upgrade");
        var level = test.getLevel();
        var pos = chest.getBlockPos();
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        var stackUpgrade = (StackUpgradeItem) upgrade.getItem();
        test.assertTrue(input != null && input.getSlotLimit(0) == 3_072
                        && input.insertItem(0, new ItemStack(Items.IRON_INGOT, 192), false).isEmpty(),
                "The real sided item capability must accept 3,072 ingots per upgraded slot");
        test.assertTrue(stackUpgrade.canRemoveUpgradeFrom(wrapper, false).successful(),
                "The native upgrade may be removed when the 192 ingots fit under Holding alone");
        test.assertTrue(input.insertItem(0, new ItemStack(Items.IRON_INGOT, 2_868), false).isEmpty(),
                "The active native upgrade must allow the remaining stock");
        test.assertTrue(!stackUpgrade.canRemoveUpgradeFrom(wrapper, false).successful(),
                "A stack upgrade may not be removed while the stack exceeds the capacity that would remain");

        var sourcePos = pos.west(2);
        level.setBlockAndUpdate(sourcePos, Blocks.BARREL.defaultBlockState());
        var source = (BarrelBlockEntity) level.getBlockEntity(sourcePos);
        source.setItem(0, new ItemStack(Items.IRON_INGOT, 12));
        level.setBlockAndUpdate(pos.west(), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
        var pipe = (TileEntityLogisticalTransporter) level.getBlockEntity(pos.west());
        pipe.getTransmitter().setConnectionTypeRaw(Direction.WEST, ConnectionType.PULL);
        pipe.getTransmitter().refreshConnections();

        test.succeedWhen(() -> {
            test.assertTrue(source.getItem(0).isEmpty() && input.getStackInSlot(0).is(Items.IRON_INGOT)
                            && input.getStackInSlot(0).getCount() == 3_072 && input.getStackInSlot(1).isEmpty(),
                    "A real MEK pipe must deliver precisely the twelve ingots into the expanded stack");
            test.assertTrue(input.insertItem(0, new ItemStack(Items.IRON_INGOT), true).getCount() == 1,
                    "No further ingots fit in the full enchanted slot");
        });
    }

    static void packedOverflow(GameTestHelper test) {
        var level = test.getLevel();
        var registries = level.registryAccess();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        test.setBlock(MENU, Blocks.GRINDSTONE);
        for (String name : List.of("barrel", "shulker_box")) {
            // Use separate positions so the native loose drops from an unpacked barrel cannot enter the shulker check.
            var at = name.equals("barrel") ? TARGET : TARGET.south(3);
            var storage = place(test, player, at, enchanted(test, name));
            var pos = storage.getBlockPos();
            var original = new ItemStack(Items.GOLD_INGOT, 180);
            test.assertTrue(storage.getStorageWrapper().getInventoryHandler().insertItem(0, original, false).isEmpty(),
                    "The expanded slot must admit the full initial stack");
            var restored = (StorageBlockEntity) BlockEntity.loadStatic(pos, storage.getBlockState(), storage.saveWithFullMetadata(registries), registries);
            level.setBlockEntity(restored);
            test.assertTrue(restored.getStorageWrapper().getInventoryHandler().getBaseSlotLimit() == 192
                            && ItemStack.matches(restored.getStorageWrapper().getInventoryHandler().getStackInSlot(0), original),
                    "Region-data readback must restore the same capacity and quantity");

            if (name.equals("barrel")) {
                player.setItemInHand(InteractionHand.MAIN_HAND, item("packing_tape"));
                test.assertTrue(restored.getBlockState().useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND,
                                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)).consumesAction(),
                        "Use Sophisticated Storage's actual packing tape");
            }
            test.assertTrue(level.destroyBlock(pos, true, player), "The original block must actually be removed with drops");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
            test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(item(name).getItem()),
                    name + " must drop exactly one container. Found " + drops.stream().map(ItemEntity::getItem).toList());
            var packed = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            assertHolding(test, packed);
            if (name.equals("barrel")) {
                test.assertTrue(WoodStorageBlockItem.isPacked(packed), "The dropped barrel must be packed");
            }
            test.assertTrue(StackStorageWrapper.fromStack(registries, packed).getInventoryHandler().getBaseSlotLimit() == 192,
                    "The native portable wrapper must read the enchantment on the container item");

            var grindstone = new GrindstoneMenu(43, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(MENU)));
            grindstone.getSlot(0).set(packed);
            var reduced = grindstone.getSlot(2).getItem().copy();
            test.assertTrue(!reduced.isEmpty() && !reduced.isEnchanted(), "Use the actual vanilla grindstone result");
            var target = place(test, player, at, reduced);
            var inventory = target.getStorageWrapper().getInventoryHandler();
            test.assertTrue(inventory.getBaseSlotLimit() == 64 && ItemStack.matches(inventory.getStackInSlot(0), original),
                    name + " must read back 180 ingots at its reduced limit of 64. Found "
                            + inventory.getStackInSlot(0) + " with limit " + inventory.getBaseSlotLimit());
            test.assertTrue(inventory.insertItemOnlyToSlot(0, new ItemStack(Items.GOLD_INGOT), false).getCount() == 1
                            && inventory.getStackInSlot(0).getCount() == 180,
                    name + " must preserve the full stack when rejecting input above its limit");
            int recovered = inventory.extractItem(0, 64, false).getCount() + inventory.extractItem(0, 53, false).getCount();
            test.assertTrue(recovered == 117 && inventory.getStackInSlot(0).getCount() == 63,
                    name + " must yield precisely 117 ingots in ordinary stacks and leave 63");
            test.assertTrue(inventory.insertItemOnlyToSlot(0, new ItemStack(Items.GOLD_INGOT, 2), false).getCount() == 1
                            && inventory.getStackInSlot(0).getCount() == 64,
                    name + " must accept exactly one more ingot after the overflow has been drained");
        }
        test.succeed();
    }

    static void doubleChestUpgrade(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var left = place(test, player, TARGET, enchanted(test, "chest"));
        var right = place(test, player, TARGET.east(), item("chest"));
        test.assertTrue(level.getBlockState(left.getBlockPos()).getValue(ChestBlock.TYPE) == ChestType.SINGLE
                        && level.getBlockState(right.getBlockPos()).getValue(ChestBlock.TYPE) == ChestType.SINGLE,
                "Neighboring storage with different Holding levels must keep separate limits");
        level.removeBlock(right.getBlockPos(), false);
        var matched = (ChestBlockEntity) place(test, player, TARGET.east(), enchanted(test, "chest"));
        test.assertTrue(level.getBlockState(matched.getBlockPos()).getValue(ChestBlock.TYPE) != ChestType.SINGLE,
                "Identical Holding levels must still allow ordinary double-chest placement");
        var main = matched.getMainChestBlockEntity();
        test.assertTrue(main.getStorageWrapper().getInventoryHandler().insertItem(0, new ItemStack(Items.IRON_INGOT, 180), false).isEmpty(),
                "The merged storage must accept a stack above the vanilla limit");

        var upgrades = item("basic_to_iron_tier_upgrade").copyWithCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, upgrades);
        var pos = matched.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        test.assertTrue(((StorageTierUpgradeItem) upgrades.getItem()).onItemUseFirst(upgrades,
                        new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Use the real storage tier upgrade item on the combined chest");
        int count = 0;
        for (var old : List.of(left.getBlockPos(), right.getBlockPos())) {
            var upgraded = (ChestBlockEntity) level.getBlockEntity(old);
            test.assertTrue(upgraded.getBlockState().getBlock().asItem() == item("iron_chest").getItem()
                            && SophisticatedHolding.sameHoldingLevel(enchanted(test, "iron_chest"), upgraded),
                    "Each upgraded half must keep Holding IV");
            if (upgraded == upgraded.getMainChestBlockEntity()) {
                count += upgraded.getStorageWrapper().getInventoryHandler().getStackInSlot(0).getCount();
            }
        }
        test.assertTrue(count == 180, "Upgrading a double chest must preserve the actual large stack exactly once");
        test.succeed();
    }

    static void tankItemAndOverflow(GameTestHelper test) {
        var level = test.getLevel();
        var access = level.registryAccess();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        for (var entry : BuiltInRegistries.ITEM.getTag(SophisticatedHolding.TANKS).orElseThrow()) {
            var plain = new ItemStack(entry.value());
            int base = plain.getCapability(Capabilities.FluidHandler.ITEM).getTankCapacity(0);
            test.assertTrue(plain.isEnchantable() && plain.isPrimaryItemFor(HoldingTest.enchantment(test)),
                    "The enchanting table must admit Holding on each real tank tier");
            plain.enchant(HoldingTest.enchantment(test), 4);
            test.assertTrue(plain.getCapability(Capabilities.FluidHandler.ITEM).getTankCapacity(0) == 3 * base,
                    "An empty enchanted tank item must report three times its real capacity: " + plain);
        }
        var tank = enchanted(test, "tank");
        int base = item("tank").getCapability(Capabilities.FluidHandler.ITEM).getTankCapacity(0);
        int volume = base * 2 + 19;
        var portable = new TankItemStorageWrapper(tank).getTankFluidHandler();
        test.assertTrue(portable.fill(new FluidStack(Fluids.WATER, volume), FluidAction.EXECUTE, true) == volume,
                "The native tank item must accept water beyond its unenchanted limit");
        var placed = (TankBlockEntity) place(test, player, TARGET, tank);
        var pos = placed.getBlockPos();
        var exposed = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
        test.assertTrue(exposed != null && exposed.getTankCapacity(0) == 3 * base && exposed.getFluidInTank(0).getAmount() == volume,
                "Real placed fluid capability must keep the entire carried volume and capacity");
        var restored = (TankBlockEntity) BlockEntity.loadStatic(pos, placed.getBlockState(), placed.saveWithFullMetadata(access), access);
        level.setBlockEntity(restored);
        var packed = restored.createPackedStack();
        assertHolding(test, packed);
        test.assertTrue(packed.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount() == volume,
                "The native packed stack must recover precisely the water from the loaded chunk state");

        test.setBlock(MENU, Blocks.GRINDSTONE);
        var grindstone = new GrindstoneMenu(43, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(MENU)));
        grindstone.getSlot(0).set(packed);
        var reducedItem = grindstone.getSlot(2).getItem().copy();
        test.assertTrue(!reducedItem.isEmpty() && !reducedItem.isEnchanted()
                        && reducedItem.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount() == volume,
                "The real grindstone must lower capacity while keeping every stored millibucket");
        var reduced = (TankBlockEntity) place(test, player, TARGET.south(3), reducedItem);
        var tankHandler = reduced.getStorageWrapper().getTankFluidHandler();
        test.assertTrue(tankHandler.getTankCapacity(0) == base && tankHandler.getFluidInTank(0).getAmount() == volume
                        && tankHandler.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE, true) == 0,
                "An overfilled plain tank must retain existing water and refuse extra water");
        int drained = volume - base + 1;
        test.assertTrue(tankHandler.drain(drained, FluidAction.EXECUTE, true).getAmount() == drained
                        && tankHandler.getFluidInTank(0).getAmount() == base - 1
                        && tankHandler.fill(new FluidStack(Fluids.WATER, 2), FluidAction.EXECUTE, true) == 1,
                "After draining its excess, the reduced tank must accept only the available space");
        test.succeed();
    }

    static void tankGroupUpgradeAndSplit(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var base = (TankBlockEntity) place(test, player, TARGET, enchanted(test, "tank"));
        var pos = base.getBlockPos();
        var upper = (TankBlockEntity) placeOn(test, player, pos, enchanted(test, "tank"));
        test.assertTrue(upper.getPrimary().orElseThrow() == base && base.getHeight() == 2
                        && SophisticatedHolding.sameHoldingLevel(enchanted(test, "tank"), upper),
                "An equally enchanted upper section must join the primary tank and inherit its components");
        var different = (TankBlockEntity) placeOn(test, player, pos.above(), item("tank"));
        test.assertTrue(base.getHeight() == 2 && different.getHeight() == 1,
                "A plain upper section must remain an independent fluid inventory");

        var upgrade = item("basic_to_iron_tier_upgrade").copyWithCount(2);
        player.setItemInHand(InteractionHand.MAIN_HAND, upgrade);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        test.assertTrue(((StorageTierUpgradeItem) upgrade.getItem()).onItemUseFirst(upgrade,
                        new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Use the real two-item tier upgrade to replace the group");
        var upgraded = (TankBlockEntity) level.getBlockEntity(pos);
        var upgradedUpper = (TankBlockEntity) level.getBlockEntity(pos.above());
        var probe = enchanted(test, "iron_tank");
        test.assertTrue(upgraded.getHeight() == 2 && upgraded.getBlockState().getBlock().asItem() == probe.getItem()
                        && upgradedUpper.getBlockState().getBlock().asItem() == probe.getItem()
                        && SophisticatedHolding.sameHoldingLevel(probe, upgraded) && SophisticatedHolding.sameHoldingLevel(probe, upgradedUpper),
                "Each iron section must retain the original Holding levels after upgrading");

        int singleCapacity = probe.getCapability(Capabilities.FluidHandler.ITEM).getTankCapacity(0);
        var bank = upgraded.getStorageWrapper().getTankFluidHandler();
        int volume = 2 * singleCapacity - 87;
        test.assertTrue(bank.getTankCapacity(0) == 2 * singleCapacity
                        && bank.fill(new FluidStack(Fluids.WATER, volume), FluidAction.EXECUTE, true) == volume,
                "The upgraded group must accept water near its combined enchanted capacity");
        test.assertTrue(level.destroyBlock(pos.above(), true, player), "Break the upper enchanted section with its regular drops");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos.above()).inflate(1), entity -> entity.getItem().is(probe.getItem()));
        test.assertTrue(drops.size() == 1, "The upper section must drop one actual iron tank");
        var removed = drops.getFirst().getItem();
        assertHolding(test, removed);
        var lower = (TankBlockEntity) level.getBlockEntity(pos);
        var lowerFluid = lower.getStorageWrapper().getTankFluidHandler();
        int upperWater = removed.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount();
        test.assertTrue(lower.getHeight() == 1 && lowerFluid.getTankCapacity(0) == singleCapacity
                        && lowerFluid.getFluidInTank(0).getAmount() + upperWater == volume,
                "Splitting the enlarged group must conserve all fluid across the lower tank and the dropped section");
        test.succeed();
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(MOD, name)).orElseThrow());
    }

    private static ItemStack enchanted(GameTestHelper test, String name) {
        var stack = item(name);
        stack.enchant(HoldingTest.enchantment(test), 4);
        return stack;
    }

    private static void assertHolding(GameTestHelper test, ItemStack stack) {
        test.assertTrue(!stack.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(HoldingTest.enchantment(test), stack) == 4,
                "The actual container stack must carry Holding IV");
    }

    private static StorageBlockEntity place(GameTestHelper test, Player player, BlockPos at, ItemStack stack) {
        var level = test.getLevel();
        var pos = test.absolutePos(at);
        var ground = pos.below();
        level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        return placeOn(test, player, ground, stack);
    }

    private static StorageBlockEntity placeOn(GameTestHelper test, Player player, BlockPos ground, ItemStack stack) {
        player.setYRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, .5, 0), Direction.UP, ground, false);
        test.assertTrue(((BlockItem) stack.getItem()).place(new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit))).consumesAction(),
                "Place the actual Sophisticated Storage item above " + ground);
        return (StorageBlockEntity) test.getLevel().getBlockEntity(ground.above());
    }
}
