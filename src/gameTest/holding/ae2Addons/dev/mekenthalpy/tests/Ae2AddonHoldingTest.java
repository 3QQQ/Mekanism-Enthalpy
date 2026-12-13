package dev.mekenthalpy.tests;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.StorageCell;
import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.Holding;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.registries.MekanismChemicals;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class Ae2AddonHoldingTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final IActionSource ACTION = IActionSource.empty();
    private static final long QUERY = Long.MAX_VALUE / 1024;

    @GameTest(template = "phase2", batch = "ae2AddonHolding")
    public static void everyEligibleDiskGainsNativeBytes(GameTestHelper test) {
        var holding = HoldingTest.enchantment(test);
        Map<String, Integer> families = new HashMap<>();
        for (var holder : BuiltInRegistries.ITEM.getTag(Holding.AE2_CELLS).orElseThrow()) {
            var name = holder.getKey().location();
            var cell = new ItemStack(holder.value());
            var plain = cellStorage(cell);
            test.assertTrue(plain != null && holding.value().canEnchant(cell) && cell.isEnchantable(),
                    "Every tagged disk must be actual functional storage and accept Holding: " + name);
            long base = bytes(plain);
            cell.enchant(holding, 4);
            long expanded = bytes(cellStorage(cell));
            test.assertTrue(base > 0 && expanded == base * 3,
                    "Wrong Holding IV byte capacity for " + name + ": " + base + " -> " + expanded);
            families.merge(name.getNamespace(), 1, Integer::sum);
        }
        test.assertTrue(families.getOrDefault("megacells", 0) >= 10 && families.getOrDefault("appflux", 0) >= 5
                        && families.getOrDefault("neoecoae", 0) >= 6 && families.getOrDefault("bigger_ae2", 0) >= 2
                        && families.getOrDefault("ae2additions", 0) >= 10,
                "The checked environment must contain every representative addon: " + families);
        LOG.info("MKE_AE2_ADDON_HOLDING_BYTES_OK {}", families);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "ae2AddonHolding")
    public static void higherCapacityDisksRetainContentsWhenTheEnchantmentIsRemoved(GameTestHelper test) throws ReflectiveOperationException {
        var stone = AEItemKey.of(Items.COBBLESTONE);
        var water = AEFluidKey.of(Fluids.WATER);
        var fe = energyKey();
        Map<String, AEKey> disks = new LinkedHashMap<>();
        disks.put("megacells:item_storage_cell_256m", stone);
        disks.put("megacells:fluid_storage_cell_256m", water);
        disks.put("appflux:fe_256m_cell", fe);
        disks.put("neoecoae:eco_item_storage_cell_256m", stone);
        disks.put("neoecoae:eco_fe_storage_cell_256m", fe);
        disks.put("bigger_ae2:quantum_item_storage_cell", stone);
        disks.put("bigger_ae2:quantum_flux_storage_cell", fe);
        disks.put("neoecoae:eco_quantum_item_storage_cell", stone);
        disks.put("ae2additions:item_storage_cell_65536", stone);
        disks.put("ae2additions:super_cell_65m", water);
        if (ModList.get().isLoaded("ae2things")) {
            disks.put("ae2things:disk_drive_256k", stone);
            if (ModList.get().isLoaded("ae2_mega_things")) {
                disks.put("ae2_mega_things:item_disk_drive_256m", stone);
                disks.put("ae2_mega_things:fluid_disk_drive_256m", water);
            }
            disks.put("ae2additions:disk_item_65536k", stone);
        }
        if (ModList.get().isLoaded("appmek")) {
            var oxygen = chemicalKey();
            disks.put("appmek:chemical_storage_cell_256k", oxygen);
            disks.put("megacells:chemical_storage_cell_256m", oxygen);
            disks.put("neoecoae:eco_chemical_storage_cell_256m", oxygen);
            disks.put("bigger_ae2:quantum_chemical_storage_cell", oxygen);
            if (ModList.get().isLoaded("ae2_mega_things")) {
                disks.put("ae2_mega_things:chemical_disk_drive_256m", oxygen);
            }
        }
        var failures = new ArrayList<String>();
        for (var entry : disks.entrySet()) {
            try {
                checkDisk(test, entry.getKey(), entry.getValue());
            } catch (RuntimeException | AssertionError problem) {
                LOG.error("MKE_AE2_ADDON_DISK_FAILED {}", entry.getKey(), problem);
                failures.add(entry.getKey() + ": " + problem.getMessage());
            }
        }
        test.assertTrue(failures.isEmpty(), "Storage integrity failures " + failures);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "ae2AddonHolding")
    public static void unboundedAndInactiveItemsStayOutsideTheHoldingTag(GameTestHelper test) {
        verifyExcluded(test, "extendedae:infinity_cobblestone_cell");
        verifyExcluded(test, "extendedae:void_cell");
        verifyExcluded(test, "extendedae_plus:infinity_biginteger_cell");
        verifyExcluded(test, "neoecoae:eco_digital_singularity_item_storage_cell");
        verifyExcluded(test, "bigger_ae2:digital_singularity_item_storage_cell");
        if (!ModList.get().isLoaded("appmek")) {
            verifyExcluded(test, "megacells:chemical_storage_cell_256m");
            verifyExcluded(test, "ae2additions:chemical_storage_cell_16384");
        }
        if (!ModList.get().isLoaded("ae2things")) {
            verifyExcluded(test, "ae2additions:disk_item_65536k");
        }
        test.succeed();
    }

    private static void checkDisk(GameTestHelper test, String id, AEKey key) {
        var cell = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
        var normal = cellStorage(cell);
        test.assertTrue(normal != null, "The selected disk must resolve its native storage: " + id);
        boolean bulkFluid = id.startsWith("ae2_mega_things:fluid_") || id.startsWith("ae2_mega_things:chemical_");
        long unitsPerByte = bulkFluid ? key.getType().getAmountPerUnit() : 1;
        long normalLimit = bulkFluid ? bytes(normal) * unitsPerByte : normal.insert(key, QUERY, Actionable.SIMULATE, ACTION);
        cell.enchant(HoldingTest.enchantment(test), 4);
        var expanded = cellStorage(cell);
        long limit = bulkFluid ? bytes(expanded) * unitsPerByte : expanded.insert(key, QUERY, Actionable.SIMULATE, ACTION);
        test.assertTrue(normalLimit > 0 && limit > normalLimit && limit < QUERY,
                "Holding must increase the actual finite insertion limit for " + id + ": " + normalLimit + " -> " + limit);
        // MEGA Things accepts these media in smaller transfers than their underlying total capacity.
        long stored = bulkFluid ? normalLimit + unitsPerByte : limit;
        for (long remaining = stored; remaining > 0;) {
            long accepted = expanded.insert(key, remaining, Actionable.MODULATE, ACTION);
            test.assertTrue(accepted > 0 && accepted <= remaining, "The expanded disk must accept the expected quantity: " + id);
            remaining -= accepted;
        }
        expanded.persist();
        var restored = InnovationEquipmentTest.reload(test, cell);
        restored.remove(net.minecraft.core.component.DataComponents.ENCHANTMENTS);
        var shrunk = cellStorage(restored);
        test.assertTrue(shrunk.getAvailableStacks().get(key) == stored,
                "Reserializing the disk and removing Holding must preserve all contents: " + id);
        test.assertTrue(shrunk.insert(key, 1, Actionable.MODULATE, ACTION) == 0,
                "A default over-capacity disk must decline additional contents: " + id);
        if (id.startsWith("appflux:")) {
            var energy = restored.getCapability(Capabilities.EnergyStorage.ITEM);
            test.assertTrue(energy != null && energy.receiveEnergy(1, false) == 0
                            && cellStorage(restored).getAvailableStacks().get(key) == stored,
                    "The direct FE capability must also refuse charging without draining the disk: " + id);
        }
        for (long remaining = stored; remaining > 0;) {
            long drained = shrunk.extract(key, remaining, Actionable.MODULATE, ACTION);
            test.assertTrue(drained > 0 && drained <= remaining, "The complete excess must remain extractable: " + id);
            remaining -= drained;
        }
        test.assertTrue(shrunk.getAvailableStacks().get(key) == 0, "The emptied cell must account for every unit: " + id);
        shrunk.persist();
        LOG.info("MKE_AE2_ADDON_HOLDING_DISK_OK {} {} -> {} units, stored, read back and extracted {}", id, normalLimit, limit, stored);
    }

    private static void verifyExcluded(GameTestHelper test, String id) {
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).ifPresent(item -> test.assertTrue(
                !HoldingTest.enchantment(test).value().canEnchant(new ItemStack(item)), "An inactive or special disk must not advertise Holding: " + id));
    }

    static StorageCell cellStorage(ItemStack stack) {
        if (stack.getItem().builtInRegistryHolder().key().location().getNamespace().equals("neoecoae")) {
            try {
                if (stack.getItem().builtInRegistryHolder().key().location().getPath().contains("omni_cell_")) {
                    var handler = Class.forName("cn.dancingsnow.neoecoae.integration.ae2omnicells.ECOUniversalCellHandler");
                    return (StorageCell) handler.getMethod("getCellInventory", ItemStack.class, appeng.api.storage.cells.ISaveProvider.class)
                            .invoke(handler.getField("INSTANCE").get(null), stack, null);
                }
                return (StorageCell) Class.forName("cn.dancingsnow.neoecoae.items.ECOStorageCellItem")
                        .getMethod("getCellInventory", ItemStack.class).invoke(null, stack);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not open the original ECO cell inventory", error);
            }
        }
        return StorageCells.getCellInventory(stack, null);
    }

    static long bytes(StorageCell storage) {
        try {
            Method getter = storage.getClass().getMethod("getTotalBytes");
            return ((Number) getter.invoke(storage)).longValue();
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("Native byte computation failed", error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("No public byte computation on " + storage.getClass().getName(), error);
        }
    }

    static AEKey energyKey() throws ReflectiveOperationException {
        var type = Class.forName("com.glodblock.github.appflux.common.me.key.type.EnergyType");
        var key = Class.forName("com.glodblock.github.appflux.common.me.key.FluxKey");
        return (AEKey) key.getMethod("of", type).invoke(null, type.getField("FE").get(null));
    }

    private static AEKey chemicalKey() throws ReflectiveOperationException {
        return chemicalKey(MekanismChemicals.OXYGEN.asStack(1));
    }

    static AEKey chemicalKey(ChemicalStack stack) throws ReflectiveOperationException {
        var key = Class.forName("me.ramidzkh.mekae2.ae2.MekanismKey");
        return (AEKey) key.getMethod("of", ChemicalStack.class).invoke(null, stack);
    }
}
