package dev.mekenthalpy.tests;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlockEntity;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class SophisticatedBackpackHoldingTest {
    private static final BlockPos MENU = new BlockPos(1, 1, 1);
    private static final BlockPos BAG = new BlockPos(4, 1, 2);

    @GameTest(template = "phase2", batch = "sophisticatedBackpackHolding")
    public static void backpackAutomationSeesEnchantmentChangesBeforeOpeningTheMenu(GameTestHelper test) {
        var holding = HoldingTest.enchantment(test);
        int tested = 0;
        for (var item : BuiltInRegistries.ITEM.getTag(SophisticatedHolding.BACKPACKS).orElseThrow()) {
            var bag = new ItemStack(item);
            test.assertTrue(bag.isEnchantable() && bag.isPrimaryItemFor(holding), "Missing backpack enchantment: " + item);
            BackpackWrapper.fromStack(bag).getInventoryHandler();
            var original = bag.getCapability(Capabilities.ItemHandler.ITEM);
            test.assertTrue(original != null && original.getSlotLimit(0) == 64
                            && original.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(),
                    "Prime an ordinary full slot through the backpack item capability");
            bag.enchant(holding, 4);
            var expanded = bag.getCapability(Capabilities.ItemHandler.ITEM);
            test.assertTrue(expanded != null && expanded.getSlotLimit(0) == 192
                            && expanded.insertItem(0, new ItemStack(Items.STONE, 128), false).isEmpty()
                            && expanded.getStackInSlot(0).getCount() == 192 && expanded.getStackInSlot(1).isEmpty(),
                    "The existing stack must accept 128 more items after enchanting " + item);
            bag.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
            var reduced = bag.getCapability(Capabilities.ItemHandler.ITEM);
            test.assertTrue(reduced != null && reduced.getSlotLimit(0) == 64 && reduced.getStackInSlot(0).getCount() == 192
                            && reduced.extractItem(0, 64, false).getCount() == 64,
                    "Removing the enchantment must refresh automation and retain the overflow");
            tested++;
        }
        test.assertTrue(tested == 6, "Check all six native backpack tiers");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "sophisticatedBackpackHolding")
    public static void allSixTiersAcceptHoldingAtTheAnvil(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.giveExperienceLevels(40);
        test.setBlock(MENU, Blocks.ANVIL);
        var anvil = new AnvilMenu(41, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(MENU)));
        var holding = HoldingTest.enchantment(test);
        for (String id : List.of("backpack", "copper_backpack", "iron_backpack", "gold_backpack", "diamond_backpack", "netherite_backpack")) {
            var blank = item(id);
            var nativeInventory = BackpackWrapper.fromStack(blank).getInventoryHandler();
            test.assertTrue(blank.isEnchantable() && blank.isPrimaryItemFor(holding) && blank.getEnchantmentValue() > 0,
                    id + " must be eligible at the enchanting table");
            anvil.getSlot(0).set(blank);
            anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
            var result = anvil.getSlot(2).getItem();
            test.assertTrue(result.is(blank.getItem()) && EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4,
                    id + " must merge with a Holding IV book in the real anvil menu");
            var inventory = BackpackWrapper.fromStack(result).getInventoryHandler();
            test.assertTrue(nativeInventory.getSlotLimit(0) == 64 && inventory.getSlotLimit(0) == 192
                            && inventory.getSlots() == nativeInventory.getSlots(),
                    id + " must have 192 items per slot at the same backpack tier");
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "sophisticatedBackpackHolding")
    public static void enchantingTableRefreshesTheCachedInventoryAndHigherLevelsApply(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var level = test.getLevel();
        player.giveExperienceLevels(40);
        test.setBlock(MENU, Blocks.ENCHANTING_TABLE);
        var table = new EnchantmentMenu(42, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(MENU)));
        var backpack = item("backpack");
        var wrapper = BackpackWrapper.fromStack(backpack);
        var inventory = wrapper.getInventoryHandler();
        test.assertTrue(inventory.getSlotLimit(0) == 64, "Open the inventory first to populate the native cache");
        table.getSlot(0).set(backpack);
        table.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
        test.assertTrue(table.clickMenuButton(player, 2), "The enchanting table must offer and apply a real enchantment");
        var holding = HoldingTest.enchantment(test);
        int enchantedLevel = EnchantmentHelper.getItemEnchantmentLevel(holding, backpack);
        test.assertTrue(enchantedLevel > 0 && table.getSlot(0).getItem() == backpack,
                "Holding must be applied to the original backpack stack");
        test.assertTrue(wrapper.getInventoryHandler().getSlotLimit(0) == 64 + 32 * enchantedLevel,
                "Reopening a cached inventory must pick up the applied enchantment");
        backpack.enchant(holding, 12);
        test.assertTrue(wrapper.getInventoryHandler() == inventory && inventory.getSlotLimit(0) == 448,
                "A saved level XII must give 448 items per slot without changing the inventory object");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "sophisticatedBackpackHolding")
    public static void placedBackpackUsesTheStackUpgradeAndKeepsItsContentsThroughSaveAndDrop(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BAG);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var backpack = enchanted(test, "netherite_backpack");
        var wrapper = BackpackWrapper.fromStack(backpack);
        test.assertTrue(wrapper.getInventoryHandler().getSlotLimit(0) == 192, "Open the backpack before installing native upgrades");
        var stackUpgrade = item("stack_upgrade_tier_4");
        test.assertTrue(wrapper.getUpgradeHandler().insertItem(0, stackUpgrade, false).isEmpty(),
                "The real backpack must accept its native tier IV stack upgrade");
        test.assertTrue(wrapper.getInventoryHandler().getSlotLimit(0) == 3_072, "Holding IV and stack upgrade IV must multiply");
        test.setBlock(BAG.below(), Blocks.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, backpack);
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, -.5, 0), Direction.UP, pos.below(), false);
        test.assertTrue(backpack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Sneak-place the native backpack item");
        var placed = (BackpackBlockEntity) level.getBlockEntity(pos);
        test.assertTrue(placed != null, "A backpack block entity must have been placed");
        var inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        test.assertTrue(inventory != null && inventory.getSlotLimit(0) == 3_072,
                "The actual placed automation capability must expose 3,072 items per slot");
        test.assertTrue(inventory.insertItem(0, new ItemStack(Items.STONE, 192), false).isEmpty()
                        && ((StackUpgradeItem) stackUpgrade.getItem()).canRemoveUpgradeFrom(placed.getBackpackWrapper(), false).successful(),
                "The native stack upgrade can come out while all items fit under Holding alone");
        test.assertTrue(inventory.insertItem(0, new ItemStack(Items.STONE, 2_880), false).isEmpty()
                        && inventory.insertItem(0, new ItemStack(Items.STONE), true).getCount() == 1
                        && !((StackUpgradeItem) stackUpgrade.getItem()).canRemoveUpgradeFrom(placed.getBackpackWrapper(), false).successful(),
                "The expanded slot must take the full stack, stop at capacity and prevent an unsafe upgrade removal");
        var registries = level.registryAccess();
        var restored = (BackpackBlockEntity) BlockEntity.loadStatic(pos, placed.getBlockState(), placed.saveWithFullMetadata(registries), registries);
        test.assertTrue(restored != null, "Read the native backpack block entity from its saved data");
        level.setBlockEntity(restored);
        // The backpack resolves its saved item into a wrapper in the native block entity onLoad callback.
        test.runAfterDelay(2, () -> {
            var saved = restored.getBackpackWrapper().getInventoryHandler();
            test.assertTrue(saved.getSlotLimit(0) == 3_072 && saved.getStackInSlot(0).getCount() == 3_072,
                    "Reloaded backpack must find all native contents and restore stacking capacity");
            test.assertTrue(level.destroyBlock(pos, true, player), "Break the real block and collect its drop");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
            test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(item("netherite_backpack").getItem()),
                    "Exactly one enchanted backpack must drop");
            var drop = InnovationEquipmentTest.reload(test, drops.getFirst().getItem());
            var dropped = BackpackWrapper.fromStack(drop).getInventoryHandler();
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(HoldingTest.enchantment(test), drop) == 4
                            && dropped.getSlotLimit(0) == 3_072 && dropped.getStackInSlot(0).getCount() == 3_072,
                    "The dropped item must retain Holding, stack upgrade and contents");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "sophisticatedBackpackHolding")
    public static void nativeTierRecipesAndGrindstoneKeepAllItems(GameTestHelper test) {
        var level = test.getLevel();
        var plain = enchanted(test, "backpack");
        var diamond = enchanted(test, "diamond_backpack");
        var registries = level.registryAccess();
        var holding = HoldingTest.enchantment(test);
        for (var backpack : List.of(plain, diamond)) {
            test.assertTrue(BackpackWrapper.fromStack(backpack).getInventoryHandler()
                            .insertItem(0, new ItemStack(Items.COBBLESTONE, 192), false).isEmpty(),
                    "Load a full Holding IV stack before native upgrade");
        }
        var ironRecipe = (CraftingRecipe) level.getRecipeManager().byKey(id("iron_backpack")).orElseThrow().value();
        var ingredients = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++) {
            ingredients.add(i == 4 ? plain : new ItemStack(Items.IRON_INGOT));
        }
        var crafting = CraftingInput.of(3, 3, ingredients);
        test.assertTrue(ironRecipe.matches(crafting, level), "Native crafting must match an enchanted input backpack");
        var iron = ironRecipe.assemble(crafting, registries);
        var smithingRecipe = (SmithingRecipe) level.getRecipeManager().byKey(id("netherite_backpack")).orElseThrow().value();
        var smithing = new SmithingRecipeInput(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), diamond,
                new ItemStack(Items.NETHERITE_INGOT));
        test.assertTrue(smithingRecipe.matches(smithing, level), "Native smithing must match an enchanted input backpack");
        var netherite = smithingRecipe.assemble(smithing, registries);
        test.assertTrue(iron.is(item("iron_backpack").getItem()) && netherite.is(item("netherite_backpack").getItem()),
                "The original recipe outputs must be preserved");
        for (var result : List.of(iron, netherite)) {
            var upgraded = BackpackWrapper.fromStack(InnovationEquipmentTest.reload(test, result)).getInventoryHandler();
            test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4 && upgraded.getSlotLimit(0) == 192
                            && upgraded.getStackInSlot(0).getCount() == 192,
                    "Both native tier recipes must inherit Holding IV and the full contents");
        }
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        test.setBlock(MENU, Blocks.GRINDSTONE);
        var grindstone = new GrindstoneMenu(43, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(MENU)));
        grindstone.getSlot(0).set(netherite);
        var disenchanted = grindstone.getSlot(2).getItem();
        test.assertTrue(disenchanted.is(netherite.getItem()) && !disenchanted.isEnchanted(), "Use the real grindstone result");
        var ground = BackpackWrapper.fromStack(disenchanted).getInventoryHandler();
        test.assertTrue(ground.getSlotLimit(0) == 64 && ground.getStackInSlot(0).getCount() == 192,
                "Removing Holding must preserve every item and restore the original capacity");
        test.assertTrue(ground.insertItem(0, new ItemStack(Items.COBBLESTONE), true).getCount() == 1,
                "An overfilled slot must reject further inserts");
        for (int i = 0; i < 3; i++) {
            test.assertTrue(ground.extractItem(0, 64, false).getCount() == 64, "All three stacks must remain extractable");
        }
        test.assertTrue(ground.getStackInSlot(0).isEmpty(), "The extracted overflow must leave no duplicate items");
        test.assertTrue(ground.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false).isEmpty()
                        && ground.getStackInSlot(0).getCount() == 64,
                "After draining overfill, a normal stack must fit again");
        test.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("sophisticatedbackpacks", path);
    }

    private static ItemStack item(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(id(path)));
    }

    private static ItemStack enchanted(GameTestHelper test, String path) {
        var stack = item(path);
        stack.enchant(HoldingTest.enchantment(test), 4);
        return stack;
    }
}
