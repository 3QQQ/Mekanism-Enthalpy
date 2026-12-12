package dev.mekenthalpy.tests;

import static dev.mekenthalpy.tests.Ae2AddonHoldingTest.bytes;
import static dev.mekenthalpy.tests.Ae2AddonHoldingTest.cellStorage;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.Holding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class ApothicHoldingLevelTest {
    @GameTest(template = "phase2", batch = "apothicHolding")
    public static void theApothicBookAndHigherStoredLevelsIncreaseActualEcoCapacity(GameTestHelper test) throws ReflectiveOperationException {
        var level = test.getLevel();
        var holding = HoldingTest.enchantment(test);
        var apothic = Class.forName("dev.shadowsoffire.apothic_enchanting.ApothicEnchanting");
        var info = apothic.getMethod("getEnchInfo", Holder.class).invoke(null, holding);
        int configured = (int) info.getClass().getMethod("getMaxLevel").invoke(info);
        test.assertTrue(configured == 12 && holding.value().getMaxLevel() == 4,
                "The test must use Apothic Enchanting XII without altering the vanilla enchantment definition");

        var id = ResourceLocation.parse("neoecoae:eco_item_storage_cell_256m");
        var disk = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        var player = FakePlayerFactory.getMinecraft(level);
        player.giveExperienceLevels(50);
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.ANVIL);
        var anvil = new AnvilMenu(45, player.getInventory(), ContainerLevelAccess.create(level, test.absolutePos(pos)));
        player.containerMenu = anvil;
        anvil.getSlot(0).set(disk);
        anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, configured)));
        var enchanted = anvil.getSlot(2).getItem().copy();
        test.assertTrue(!enchanted.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, enchanted) == 12,
                "The Apothic-enabled anvil must transfer all twelve levels onto the disk");
        player.closeContainer();

        long originalBytes = 268_435_456L;
        var storage = cellStorage(enchanted);
        test.assertTrue(bytes(storage) == 7 * originalBytes, "Holding XII must give seven times the native ECO byte capacity");
        var stone = AEItemKey.of(Items.COBBLESTONE);
        long written = 10_000_000_000L;
        test.assertTrue(storage.insert(stone, written, Actionable.MODULATE, IActionSource.empty()) == written,
                "The seven-fold cell must really accept more than the old three-fold capacity");
        storage.persist();
        var restored = InnovationEquipmentTest.reload(test, enchanted);
        test.assertTrue(bytes(cellStorage(restored)) == 1_879_048_192L && cellStorage(restored).getAvailableStacks().get(stone) == written,
                "Saving and reading the actual ECO disk must preserve XII and every item");

        // Test a stored level supplied by another pack, independently of this server's enchanting table and anvil rules.
        var higher = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        var enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(holding, 32);
        higher.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
        long higherBytes = bytes(cellStorage(higher));
        test.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(holding, higher) == 32
                        && Holding.capacity(higher, 1000) == 17_000 && higherBytes == 17 * originalBytes,
                "A saved level of 32 must exceed the former sixteen-fold cap: bytes=" + higherBytes
                        + ", multiplier=" + Holding.capacityMultiplier(higher.getEnchantments()));
        LogUtils.getLogger().info("MKE_APOTHIC_HOLDING_OK nativeLevel=4 anvilLevel={} ECO bytes={} stored={} level32Bytes={}",
                configured, bytes(cellStorage(restored)), written, higherBytes);
        test.succeed();
    }
}
