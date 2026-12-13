package dev.mekenthalpy.tests;

import static dev.mekenthalpy.tests.Ae2AddonHoldingTest.bytes;
import static dev.mekenthalpy.tests.Ae2AddonHoldingTest.cellStorage;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.cells.CellState;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.Holding;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import mekanism.common.registries.MekanismChemicals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class EcoCellAnvilTest {
    private static final IActionSource ACTION = IActionSource.empty();

    @GameTest(template = "phase2", batch = "ae2AddonHolding")
    public static void survivalAnvilExpandsEverySupportedEcoMatrix(GameTestHelper test) throws ReflectiveOperationException {
        int count = verify(test.getLevel(), test.absolutePos(new BlockPos(1, 1, 1)));
        test.assertTrue(count >= 6, "The NeoEcoAE item and fluid tiers must be present");
        test.succeed();
    }

    // Build expectations from the providers, never from our own enchantable tag.
    public static int verify(ServerLevel level, BlockPos pos) throws ReflectiveOperationException {
        var mods = ModList.get();
        var holding = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(Holding.ID).orElseThrow();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "EcoAnvil"));
        player.getAbilities().instabuild = false;
        var item = AEItemKey.of(Items.COBBLESTONE);
        var water = AEFluidKey.of(Fluids.WATER);
        Map<String, AEKey> families = new LinkedHashMap<>();
        families.put("item", item);
        families.put("fluid", water);
        if (mods.isLoaded("appflux")) {
            families.put("fe", Ae2AddonHoldingTest.energyKey());
        }
        if (mods.isLoaded("appmek")) {
            families.put("chemical", Ae2AddonHoldingTest.chemicalKey(MekanismChemicals.OXYGEN.asStack(1)));
        }
        Map<String, AEKey> disks = new LinkedHashMap<>();
        var tiers = List.of("16m", "64m", "256m");
        families.forEach((type, key) -> {
            for (String tier : tiers) {
                disks.put("eco_" + type + "_storage_cell_" + tier, key);
            }
            if (mods.isLoaded("bigger_ae2")) {
                disks.put("eco_quantum_" + type + "_storage_cell", key);
            }
            if (mods.isLoaded("megacells")) {
                disks.put("eco_mega_" + (type.equals("fe") ? "energy" : type) + "_cell_4g", key);
            }
        });
        if (mods.isLoaded("megacells") && mods.isLoaded("appmek")) {
            var waste = Ae2AddonHoldingTest.chemicalKey(MekanismChemicals.NUCLEAR_WASTE.asStack(1));
            for (String tier : tiers) {
                disks.put("eco_radioactive_chemical_cell_" + tier, waste);
            }
        }
        if (mods.isLoaded("ae2omnicells")) {
            for (String family : List.of("omni", "complex_omni", "quantum_omni")) {
                for (String tier : tiers) disks.put("eco_" + family + "_cell_" + tier, item);
            }
        }
        for (var entry : disks.entrySet()) {
            var id = ResourceLocation.fromNamespaceAndPath("neoecoae", entry.getKey());
            var disk = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new AssertionError("Missing disk " + id)));
            verifyDisk(level, pos, player, holding, disk, entry.getValue(), id);
        }
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (id.getNamespace().equals("neoecoae") && (id.getPath().contains("bulk_") || id.getPath().contains("digital_singularity")
                    || id.getPath().startsWith("eco_infinite_") || !mods.isLoaded("appmek") && id.getPath().contains("chemical"))) {
                require(!holding.value().canEnchant(new ItemStack(BuiltInRegistries.ITEM.get(id))), id, "special or inactive cell accepted");
            }
        }
        LogUtils.getLogger().info("MKE_ECO_SURVIVAL_ANVIL_OK count={} apothic={}", disks.size(), mods.isLoaded("apothic_enchanting"));
        return disks.size();
    }

    private static void verifyDisk(ServerLevel level, BlockPos pos, FakePlayer player, Holder<Enchantment> holding,
                                   ItemStack disk, AEKey key, ResourceLocation id) {
        var plain = cellStorage(disk);
        long before = bytes(plain);
        long limit = plain.insert(key, Long.MAX_VALUE, Actionable.SIMULATE, ACTION);
        require(limit > 0 && limit < Long.MAX_VALUE && plain.insert(key, 17, Actionable.MODULATE, ACTION) == 17, id, "not writable");
        plain.persist();
        level.setBlockAndUpdate(pos, Blocks.ANVIL.defaultBlockState());
        var menu = new AnvilMenu(49, player.getInventory(), ContainerLevelAccess.create(level, pos));
        player.containerMenu = menu;
        try {
            player.giveExperienceLevels(-player.experienceLevel);
            player.experienceProgress = 0;
            menu.getSlot(0).set(disk);
            menu.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holding, 4)));
            var output = menu.getSlot(2);
            int cost = menu.getCost();
            require(cost > 0 && !output.mayPickup(player) && !output.getItem().isEmpty(), id, "preview or XP guard failed");
            // Apothic charges the points needed to reach the displayed level from zero.
            // At exactly that level its cost and the vanilla level deduction both leave zero.
            int startingLevels = ModList.get().isLoaded("apothic_enchanting") ? cost : 50;
            player.giveExperienceLevels(startingLevels);
            var result = output.safeTake(1, 1, player);
            require(result.is(disk.getItem()) && result.getCount() == 1 && player.experienceLevel == startingLevels - cost
                    && player.experienceProgress == 0
                    && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem() && !output.hasItem(), id, "incorrect payment or take");
            require(EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4, id, "wrong enchantment");
            var expanded = cellStorage(result);
            require(bytes(expanded) == 3 * before && expanded.getAvailableStacks().get(key) == 17, id, "bytes or contents lost");
            require(expanded.insert(key, limit, Actionable.MODULATE, ACTION) == limit, id, "expanded space not writable");
            boolean omni = id.getPath().contains("omni_cell_");
            var water = AEFluidKey.of(Fluids.WATER);
            if (omni) {
                require(expanded.insert(water, 1000, Actionable.MODULATE, ACTION) == 1000, id, "mixed media rejected above original limit");
            }
            expanded.persist();
            var serialized = result.save(level.registryAccess());
            var restored = ItemStack.parse(level.registryAccess(), serialized).orElseThrow();
            var reopened = cellStorage(restored);
            if (omni) {
                require(reopened.getStatus() != CellState.FULL && reopened.extract(water, 1000, Actionable.MODULATE, ACTION) == 1000,
                        id, "incorrect full state or lost mixed fluid");
            }
            require(bytes(reopened) == 3 * before, id, "saved byte limit");
            long available = reopened.getAvailableStacks().get(key);
            require(available == limit + 17, id, "saved amount " + available + " != " + (limit + 17));
            require(reopened.extract(key, limit + 17, Actionable.MODULATE, ACTION) == limit + 17
                    && reopened.getAvailableStacks().get(key) == 0, id, "extraction mismatch");
            // An OmniCells stack stores the UUID of a shared external inventory. Refill the very same
            // disk for the downgrade test instead of treating two copies of the UUID as separate stores.
            require(reopened.insert(key, limit + 17, Actionable.MODULATE, ACTION) == limit + 17, id, "refill after extraction");
            reopened.persist();
            var stripped = ItemStack.parse(level.registryAccess(), restored.save(level.registryAccess())).orElseThrow();
            stripped.remove(DataComponents.ENCHANTMENTS);
            var reduced = cellStorage(stripped);
            require(bytes(reduced) == before && reduced.getAvailableStacks().get(key) == limit + 17, id, "capacity or stock after removal");
            require(reduced.insert(key, 1, Actionable.SIMULATE, ACTION) == 0
                    && reduced.insert(key, 1, Actionable.MODULATE, ACTION) == 0, id, "partial-byte write after removal");
            require(reduced.extract(key, limit + 17, Actionable.MODULATE, ACTION) == limit + 17
                    && reduced.insert(key, 1, Actionable.MODULATE, ACTION) == 1, id, "drain and resume after removal");
            require(reduced.extract(key, 1, Actionable.MODULATE, ACTION) == 1, id, "final drain");
            reduced.persist();
            LogUtils.getLogger().info("MKE_ECO_ANVIL_DISK_OK {} cost={} bytes={}->{} stored={}", id, cost, before, 3 * before, limit + 17);
        } finally {
            player.closeContainer();
        }
    }

    private static void require(boolean passed, ResourceLocation id, String problem) {
        if (!passed) {
            throw new AssertionError(id + ": " + problem);
        }
    }
}
