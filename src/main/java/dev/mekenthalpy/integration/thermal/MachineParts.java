package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.api.security.ISecurityUtils;
import mekanism.common.config.MekanismConfig;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.registries.ForgeRegistries;

public final class MachineParts implements ICapabilitySerializable<CompoundTag> {
    private static final Capability<MachineParts> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});
    static final ResourceLocation KEY = new ResourceLocation(Enthalpy.MOD_ID, "cross_machine_parts");
    private static final List<Upgrade> THERMAL_UPGRADES = List.of(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING);
    public static final int FACTORY_UPGRADES = THERMAL_UPGRADES.size();
    private final LazyOptional<MachineParts> exposed = LazyOptional.of(() -> this);
    private final BlockEntity tile;
    private final Kind kind;
    private final MekComponentHost mekHost;
    private final MekStructureParts structure;
    private final MekProcessing processing;
    private ThermalUpgradeHost upgrades;
    // Preserve both 1.0.x fields. The Thermal upgrade inventory has its own "muffling" key.
    public static final List<String> SOCKET_KEYS = List.of("first", "second", "augment_2", "augment_3", "augment_4", "augment_5");
    private final ItemStack[] additional = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    private double transferMultiplier = 1;
    private double energyUsage = 1;
    private boolean bulkEjection;
    private boolean sawdustRecovery;
    private MekGeneration generation = MekGeneration.NONE;
    private java.util.function.Predicate<ItemStack> itemRules;
    private java.util.function.Predicate<net.minecraftforge.fluids.FluidStack> fluidRules;
    private ItemStack first = ItemStack.EMPTY;
    private ItemStack second = ItemStack.EMPTY;
    private ItemStack muffling = ItemStack.EMPTY;
    private double storageMultiplier = 1;
    private double contentCapacityMultiplier = 1;
    private double fluidCapacityMultiplier = 1;
    private double chemicalCapacityMultiplier = 1;

    private MachineParts(BlockEntity tile, Kind kind, MekComponentHost mekHost, MekStructureParts structure) {
        this.tile = tile;
        this.kind = kind;
        this.mekHost = mekHost;
        this.structure = structure;
        processing = mekHost == MekComponentHost.PROCESSOR && MekProcessing.supports(tile)
                ? new MekProcessing((TileEntityMekanism) tile) : null;
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.register(MachineParts.class);
    }

    public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        var tile = event.getObject();
        if (tile instanceof ThermalUpgradeHost) {
            return;
        }
        var id = ForgeRegistries.BLOCKS.getKey(tile.getBlockState().getBlock());
        boolean ownFactory = tile instanceof RedstoneFactoryTile;
        if (!ownFactory && !ThermalEndpoints.available()) {
            return;
        }
        boolean thermalMachine = id != null && id.getNamespace().equals("thermal") && CofhParts.isProcessingMachine(tile);
        var mekHost = MekComponentHost.find(tile, id);
        Kind kind = ownFactory || thermalMachine ? Kind.THERMAL : mekHost != null ? Kind.MEKANISM : null;
        if (kind != null) {
            var parts = new MachineParts(tile, kind, mekHost, null);
            event.addCapability(KEY, parts);
            event.addListener(parts.exposed::invalidate);
        }
    }

    static MachineParts forStructure(BlockEntity tile, MekComponentHost host, MekStructureParts structure) {
        return new MachineParts(tile, Kind.MEKANISM, host, structure);
    }

    boolean carriesParts() {
        if (structure != null || mekHost == null) {
            return false;
        }
        // Ordinary processors drop loose parts unless doing so would leave the device over capacity.
        return mekHost != MekComponentHost.PROCESSOR
                || !mekHost.fitsWhenReduced((TileEntityMekanism) tile, storageMultiplier, 1);
    }

    boolean belongsToStructure() {
        return structure != null;
    }

    public void readUpgradeSnapshot(CompoundTag snapshot) {
        deserializeNBT(snapshot);
        tile.setChanged();
    }

    public static MachineParts get(BlockEntity tile) {
        if (tile == null) {
            return null;
        }
        var attached = tile.getCapability(CAPABILITY).orElse(null);
        return attached == null ? MekStructureParts.find(tile) : attached;
    }

    public Kind kind() {
        return kind;
    }

    public boolean canAccess(Player player) {
        if (tile instanceof RedstoneFactoryTile factory) {
            return factory.canAccess(player);
        }
        return kind == Kind.THERMAL ? CofhParts.canAccess(tile, player) : ISecurityUtils.INSTANCE.canAccess(player, tile);
    }

    public boolean canEdit(Player player) {
        return canEdit(player, tile);
    }

    public boolean canEdit(Player player, BlockEntity accessedTile) {
        if (structure != null && MekStructureParts.find(accessedTile) != this || structure == null && accessedTile != tile) {
            return false;
        }
        var pos = accessedTile.getBlockPos();
        var level = player.level();
        return !player.isSpectator() && !accessedTile.isRemoved() && level == accessedTile.getLevel()
                && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64
                && level.hasChunkAt(pos) && level.getBlockEntity(pos) == accessedTile
                && (structure == null ? canAccess(player) : ISecurityUtils.INSTANCE.canAccess(player, accessedTile));
    }

    public static Upgrade thermalUpgrade(int index) {
        return THERMAL_UPGRADES.get(index);
    }

    public static boolean isThermalUpgrade(int index, ItemStack stack) {
        return stack.is(switch (index) {
            case 0 -> MekanismItems.SPEED_UPGRADE.get();
            case 1 -> MekanismItems.ENERGY_UPGRADE.get();
            case 2 -> MekanismItems.MUFFLING_UPGRADE.get();
            default -> throw new IndexOutOfBoundsException(index);
        });
    }

    public int supportedThermalUpgrades() {
        return kind == Kind.THERMAL ? slots() : 0;
    }

    public ThermalUpgradeHost upgradeHost() {
        if (kind != Kind.THERMAL) {
            throw new IllegalStateException("Only Thermal equipment hosts MEK upgrades");
        }
        if (upgrades == null) {
            upgrades = new ThermalUpgradeHost(slots(), this, tile);
            syncUpgradeCounts();
        }
        return upgrades;
    }

    private void syncUpgradeCounts() {
        for (int index = 0; index < slots(); index++) {
            upgrades.syncCount(index, stackAt(index).getCount());
        }
    }

    void nativeUpgradeChanged(Upgrade type) {
        int index = THERMAL_UPGRADES.indexOf(type);
        if (index < 0 || index >= slots()) {
            return;
        }
        var component = upgrades.getComponent();
        var installed = stackAt(index);
        var source = installed.isEmpty() ? component.getUpgradeSlot().getStack() : installed;
        set(index, source.copyWithCount(component.getUpgrades(type)));
    }

    public static int thermalUpgradeIndex(ItemStack stack, int supported) {
        for (int slot = 0; slot < supported; slot++) {
            if (isThermalUpgrade(slot, stack)) {
                return slot;
            }
        }
        return -1;
    }

    public void tickThermalUpgrades() {
        if (upgrades == null) {
            return;
        }
        var component = upgrades.getComponent();
        ItemStack input = component.getUpgradeSlot().getStack();
        if (input.isEmpty() && upgrades.progress() == 0) {
            return;
        }
        int slot = thermalUpgradeIndex(input, supportedThermalUpgrades());
        if (slot < 0 || !canInstall(slot, input)) {
            upgrades.syncProgress(0);
            return;
        }
        component.tickServer();
    }

    public boolean uninstallThermalUpgrade(int slot, boolean all) {
        if (slot < 0 || slot >= supportedThermalUpgrades()) {
            return false;
        }
        ItemStack installed = stackAt(slot);
        if (installed.isEmpty()) {
            return false;
        }
        var component = upgradeHost().getComponent();
        var output = component.getUpgradeOutputSlot();
        var requested = installed.copyWithCount(all ? installed.getCount() : 1);
        int count = requested.getCount() - output.insertItem(requested, Action.SIMULATE, AutomationType.INTERNAL).getCount();
        if (count == 0 || !canRemove(slot, count)) {
            return false;
        }
        if (installed.hasTag()) {
            // MEK creates fresh items on removal. Preserve custom names and tags from older saves.
            output.insertItem(requested, Action.EXECUTE, AutomationType.INTERNAL);
            set(slot, installed.copyWithCount(installed.getCount() - count));
        } else {
            component.removeUpgrade(thermalUpgrade(slot), all);
        }
        return stackAt(slot).getCount() == installed.getCount() - count;
    }

    public double storageMultiplier() {
        return storageMultiplier;
    }

    public double contentCapacityMultiplier() {
        return contentCapacityMultiplier;
    }

    public double fluidCapacityMultiplier() {
        return fluidCapacityMultiplier;
    }

    public double chemicalCapacityMultiplier() {
        return chemicalCapacityMultiplier;
    }

    public void syncStorageMultiplier(double multiplier) {
        if (tile.getLevel() != null && tile.getLevel().isClientSide() && Double.isFinite(multiplier) && multiplier >= 1 && multiplier <= 256) {
            storageMultiplier = multiplier;
        }
    }

    public void syncSocket(int slot, ItemStack part) {
        if (kind == Kind.MEKANISM && slot >= 0 && slot < trackedSockets() && tile.getLevel() != null && tile.getLevel().isClientSide()) {
            assign(slot, part.copy());
            refresh();
        }
    }

    public double transferMultiplier() {
        return transferMultiplier;
    }

    public MekProcessing processing() {
        return processing;
    }

    public double energyPerTickMultiplier() {
        return processing == null ? energyUsage : energyUsage * processing.power();
    }

    public double energyUsage() {
        return energyUsage;
    }

    public double speedMultiplier() {
        return kind == Kind.THERMAL ? mekMultiplier(first, Upgrade.SPEED) : 1;
    }

    public double factoryEnergyMultiplier() {
        return tile instanceof RedstoneFactoryTile ? mekMultiplier(second, Upgrade.ENERGY) : 1;
    }

    public boolean isMuffled() {
        return muffling.getCount() >= Upgrade.MUFFLING.getMax();
    }

    private static double mekMultiplier(ItemStack stack, Upgrade upgrade) {
        return mekMultiplier(stack.getCount(), upgrade);
    }

    private static double mekMultiplier(int count, Upgrade upgrade) {
        return count == 0 ? 1 : Math.pow(MekanismConfig.general.maxUpgradeMultiplier.get(),
                (double) count / upgrade.getMax());
    }

    /** Track a constant number of fields even when a component is installed while the menu is open. */
    public int trackedSockets() {
        if (kind == Kind.THERMAL) {
            return tile instanceof RedstoneFactoryTile ? FACTORY_UPGRADES : kind.slots();
        }
        return switch (mekHost) {
            case PROCESSOR, GENERATOR -> SOCKET_KEYS.size();
            case BIN -> tile instanceof mekanism.common.tile.TileEntityBin ? 3 : 2;
            case FLUID_TANK, COMPACT_COOLANT, STRUCTURE_COOLANT, COMPACT_TURBINE -> 3;
            case CHEMICAL_TANK -> 2;
            case COMPACT_FUSION -> 4;
            default -> mekHost.supportsCoil() ? 2 : 1;
        };
    }

    public int slots() {
        if (kind == Kind.THERMAL) {
            return trackedSockets();
        }
        // Keep the first locked augment position visible as a hint when no component is installed.
        return Math.min(trackedSockets(), 1 + Math.max(mekHost.supportsCoil() ? 1 : 0, componentTier()));
    }

    public int visibleSockets() {
        int count = slots();
        int maximum = ComponentPolicy.limits().maxSlots() + 1;
        // A pack may lower the limit after players have installed parts. Keep those positions accessible.
        while (count > maximum && stackAt(count - 1).isEmpty()) {
            count--;
        }
        return count;
    }

    public boolean listed(MekThermalPart part) {
        var policy = ComponentPolicy.limits();
        return supports(part) && policy.allows(tile, part) && (!part.isComponent()
                || CofhParts.storageMultiplier(part.stack(), ItemStack.EMPTY) <= policy.capacityLimit());
    }

    boolean allowedByPack(int slot, MekThermalPart part) {
        var policy = ComponentPolicy.limits();
        if (!policy.allows(tile, part) || slot > policy.maxSlots() || slot > 0 && policy.limit(part) < part.limit() && count(part) >= policy.limit(part)) {
            return false;
        }
        if (part == MekThermalPart.EFFICIENCY && energyUsage * CofhParts.energyUsage(part.stack()) + 1E-10 < policy.minimumEnergy()) {
            return false;
        }
        double proposed = switch (part) {
            case STORAGE_COIL, TRANSFER_COIL, BALANCED_COIL -> CofhParts.storageMultiplier(first, part.stack())
                    * (count(MekThermalPart.FACTORY_BUFFER) == 0 ? 1 : 1.5);
            case FLUID_BUFFER -> contentCapacityMultiplier * CofhParts.tankMultiplier();
            case CHEMICAL_BUFFER -> contentCapacityMultiplier * 1.5;
            case FACTORY_BUFFER -> storageMultiplier * 1.5;
            default -> part.isComponent() ? CofhParts.storageMultiplier(part.stack(), ItemStack.EMPTY) : 1;
        };
        return proposed <= policy.capacityLimit();
    }

    public int componentTier() {
        var component = MekThermalPart.forStack(first);
        return component == null ? 0 : component.tier();
    }

    public ItemStack copyAt(int slot) {
        return stackAt(slot).copy();
    }

    public boolean supports(MekThermalPart part) {
        if (kind != Kind.MEKANISM || part == null) {
            return false;
        }
        if (part.isComponent() || mekHost == MekComponentHost.GENERATOR && MekGeneration.supports(tile, part)) {
            return true;
        }
        if (part == MekThermalPart.FLUID_BUFFER || part == MekThermalPart.CHEMICAL_BUFFER) {
            return mekHost.supportsBuffer(tile, part == MekThermalPart.FLUID_BUFFER);
        }
        if (part == MekThermalPart.SAWDUST) {
            return tile instanceof mekanism.common.tile.machine.TileEntityPrecisionSawmill
                    || tile instanceof mekanism.common.tile.factory.TileEntitySawingFactory;
        }
        if (part == MekThermalPart.FACTORY_BUFFER) {
            var id = ForgeRegistries.BLOCKS.getKey(tile.getBlockState().getBlock());
            return mekHost == MekComponentHost.PROCESSOR && (tile instanceof mekanism.common.tile.factory.TileEntityFactory<?>
                    || id != null && id.getPath().endsWith("_factory"));
        }
        if (part == MekThermalPart.BULK) {
            return mekHost == MekComponentHost.BIN && tile instanceof mekanism.common.tile.TileEntityBin
                    || mekHost == MekComponentHost.PROCESSOR && tile instanceof mekanism.common.tile.prefab.TileEntityConfigurableMachine;
        }
        if (part == MekThermalPart.ITEM_FILTER) {
            return mekHost == MekComponentHost.BIN || mekHost == MekComponentHost.PROCESSOR
                    || mekHost == MekComponentHost.GENERATOR && !((TileEntityMekanism) tile).getInventorySlots(null).isEmpty();
        }
        if (part == MekThermalPart.FLUID_FILTER) {
            return mekHost == MekComponentHost.FLUID_TANK || (mekHost == MekComponentHost.PROCESSOR || mekHost == MekComponentHost.GENERATOR)
                    && !((TileEntityMekanism) tile).getFluidTanks(null).isEmpty();
        }
        if (part.isCoil()) {
            return mekHost.supportsCoil();
        }
        return (part == MekThermalPart.EFFICIENCY && mekHost == MekComponentHost.PROCESSOR
                || part == MekThermalPart.SPEED && processing != null)
                && ((TileEntityMekanism) tile).getEnergyContainers(null).stream()
                .anyMatch(c -> c instanceof mekanism.common.capabilities.energy.MachineEnergyContainer<?>);
    }

    public Component describe(MekThermalPart part) {
        var item = part.stack();
        if (part.isComponent()) {
            double multiplier = CofhParts.storageMultiplier(item, ItemStack.EMPTY);
            String key = !mekHost.supportsCoil() ? "content" : mekHost.expandsWorkingTanks(tile) ? "buffer" : "energy";
            var description = Component.translatable("menu.mekenthalpy.component_" + key, multiplier, Math.min(ComponentPolicy.limits().maxSlots(), Math.min(part.tier(), trackedSockets() - 1)));
            if (processing != null) {
                description.append(Component.translatable("menu.mekenthalpy.component_rate", part.tier() + 1));
            }
            return description;
        }
        if (part.isCoil()) {
            double storage = CofhParts.storageMultiplier(MekThermalPart.HARDENED.stack(), item)
                    / CofhParts.storageMultiplier(MekThermalPart.HARDENED.stack(), ItemStack.EMPTY);
            return Component.translatable(mekHost == MekComponentHost.ENERGY_CUBE
                    ? "menu.mekenthalpy.cube_coil" : "menu.mekenthalpy.machine_coil", storage, CofhParts.transferMultiplier(item));
        }
        if (part == MekThermalPart.FLUID_BUFFER) {
            return Component.translatable("menu.mekenthalpy.fluid_capacity_augment", CofhParts.tankMultiplier());
        }
        if (part == MekThermalPart.CHEMICAL_BUFFER || part == MekThermalPart.FACTORY_BUFFER) {
            return Component.translatable(part == MekThermalPart.CHEMICAL_BUFFER
                    ? "menu.mekenthalpy.chemical_capacity_augment" : "menu.mekenthalpy.factory_capacity_augment");
        }
        if (part == MekThermalPart.SAWDUST) {
            return Component.translatable("menu.mekenthalpy.sawdust_recovery");
        }
        if (MekGeneration.supports(tile, part)) {
            return Component.translatable("menu.mekenthalpy.generation." + part.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (part == MekThermalPart.BULK) {
            return Component.translatable("menu.mekenthalpy.bulk_ejection");
        }
        if (part == MekThermalPart.ITEM_FILTER || part == MekThermalPart.FLUID_FILTER) {
            return Component.translatable("menu.mekenthalpy.filter_setup");
        }
        if (part == MekThermalPart.SPEED) {
            return Component.translatable("menu.mekenthalpy.processing_speed");
        }
        return Component.translatable("menu.mekenthalpy.efficiency", Math.round(100 * CofhParts.energyUsage(item)));
    }

    private int count(MekThermalPart type) {
        int count = 0;
        for (int s = 1; s < trackedSockets(); s++) {
            if (MekThermalPart.forStack(stackAt(s)) == type) {
                count++;
            }
        }
        return count;
    }

    private ItemStack coil() {
        for (int slot = 1; slot < trackedSockets(); slot++) {
            var item = stackAt(slot);
            var part = MekThermalPart.forStack(item);
            if (part != null && part.isCoil()) {
                return item;
            }
        }
        return ItemStack.EMPTY;
    }

    public boolean acceptsItem(ItemStack stack) {
        return itemRules == null || itemRules.test(stack);
    }

    public boolean acceptsFluid(net.minecraftforge.fluids.FluidStack stack) {
        return fluidRules == null || fluidRules.test(stack);
    }

    public MekGeneration generation() {
        return generation;
    }

    public boolean sawdustRecovery() {
        return sawdustRecovery;
    }

    public boolean bulkEjection() {
        return bulkEjection;
    }

    public boolean hasAugments() {
        for (int slot = 1; slot < trackedSockets(); slot++) {
            if (!stackAt(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    static double savedCapacity(CompoundTag tag, boolean supportsCoil) {
        ItemStack main = ItemStack.of(tag.getCompound(SOCKET_KEYS.get(0)));
        var component = MekThermalPart.forStack(main);
        if (component == null || !component.isComponent()) {
            return 1;
        }
        if (supportsCoil) {
            for (int slot = 1; slot <= component.tier(); slot++) {
                var stack = ItemStack.of(tag.getCompound(SOCKET_KEYS.get(slot)));
                var part = MekThermalPart.forStack(stack);
                if (part != null && part.isCoil()) {
                    return CofhParts.storageMultiplier(main, stack);
                }
            }
        }
        return CofhParts.storageMultiplier(main, ItemStack.EMPTY);
    }

    static double savedBuffer(CompoundTag tag, boolean fluid) {
        var component = MekThermalPart.forStack(ItemStack.of(tag.getCompound("first")));
        if (component == null) {
            return 1;
        }
        var target = fluid ? MekThermalPart.FLUID_BUFFER : MekThermalPart.CHEMICAL_BUFFER;
        for (int slot = 1; slot <= component.tier(); slot++) {
            if (MekThermalPart.forStack(ItemStack.of(tag.getCompound(SOCKET_KEYS.get(slot)))) == target) {
                return fluid ? CofhParts.tankMultiplier() : 1.5;
            }
        }
        return 1;
    }

    Component removalBlocked(int slot) {
        var part = MekThermalPart.forStack(stackAt(slot));
        if (part == MekThermalPart.FLUID_BUFFER || part == MekThermalPart.CHEMICAL_BUFFER) {
            return Component.translatable("message.mekenthalpy.content_remove_blocked");
        }
        if (slot == 0 && hasAugments()) {
            return Component.translatable("message.mekenthalpy.remove_coil_first");
        }
        if (slot == 0 && mekHost != null && (!mekHost.supportsCoil() || mekHost.expandsWorkingTanks(tile))) {
            return Component.translatable("message.mekenthalpy.content_remove_blocked");
        }
        return Component.translatable("message.mekenthalpy.cross_remove_blocked");
    }

    public boolean hasUpgradeData() {
        return hasParts() || processing != null && processing.hasPendingWork();
    }

    public boolean hasParts() {
        return !first.isEmpty() || hasAugments()
                || upgrades != null && (!upgrades.getComponent().getUpgradeSlot().isEmpty()
                || !upgrades.getComponent().getUpgradeOutputSlot().isEmpty());
    }

    public List<ItemStack> copies() {
        var result = new ArrayList<ItemStack>();
        for (int slot = 0; slot < trackedSockets(); slot++) {
            result.add(copyAt(slot));
        }
        if (upgrades != null) {
            result.add(upgrades.getComponent().getUpgradeSlot().getStack().copy());
            result.add(upgrades.getComponent().getUpgradeOutputSlot().getStack().copy());
        }
        return result;
    }

    public boolean install(int slot, ItemStack cursor) {
        if (!canInstall(slot, cursor)) {
            return false;
        }
        ItemStack existing = stackAt(slot);
        int moved = Math.min(cursor.getCount(), limit(slot) - existing.getCount());
        ItemStack installed = cursor.copy();
        installed.setCount(existing.getCount() + moved);
        set(slot, installed);
        cursor.shrink(moved);
        return true;
    }

    public boolean canInstall(int slot, ItemStack stack) {
        if (!valid(slot, stack) || kind == Kind.MEKANISM && !allowedByPack(slot, MekThermalPart.forStack(stack))) {
            return false;
        }
        ItemStack installed = stackAt(slot);
        return installed.isEmpty() || installed.getCount() < limit(slot) && ItemStack.isSameItemSameTags(installed, stack);
    }

    public ItemStack remove(int slot) {
        if (!canRemove(slot, stackAt(slot).getCount())) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = stackAt(slot);
        set(slot, ItemStack.EMPTY);
        return existing;
    }

    private boolean canRemove(int slot, int count) {
        if (slot < 0 || slot >= slots() || count <= 0 || stackAt(slot).isEmpty()) {
            return false;
        }
        if (kind == Kind.MEKANISM && tile instanceof TileEntityMekanism machine) {
            if (slot == 0 && hasAugments()) {
                return false;
            }
            if (slot > 0) {
                var removed = MekThermalPart.forStack(stackAt(slot));
                if (removed == MekThermalPart.FLUID_BUFFER || removed == MekThermalPart.CHEMICAL_BUFFER) {
                    boolean fluid = removed == MekThermalPart.FLUID_BUFFER;
                    double current = fluid ? fluidCapacityMultiplier : chemicalCapacityMultiplier;
                    return structure == null ? mekHost.fitsBuffer(machine, fluid, current, contentCapacityMultiplier)
                            : structure.fitsBuffer(fluid, current, contentCapacityMultiplier);
                }
                if (removed == MekThermalPart.FACTORY_BUFFER || removed != null && removed.isCoil()) {
                    double reduced = removed == MekThermalPart.FACTORY_BUFFER ? CofhParts.storageMultiplier(first, coil())
                            : contentCapacityMultiplier * (count(MekThermalPart.FACTORY_BUFFER) > 0 ? 1.5 : 1);
                    return structure == null ? MekComponentHost.energyFitsWhenReduced(machine.getEnergyContainers(null), storageMultiplier, reduced)
                            : structure.fitsWhenReduced(storageMultiplier, reduced);
                }
                return true;
            }
            double next = 1;
            return structure == null ? mekHost.fitsWhenReduced(machine, storageMultiplier, next)
                    : structure.fitsWhenReduced(storageMultiplier, next);
        }
        if (slot == 1 && tile instanceof RedstoneFactoryTile factory) {
            double remainingMultiplier = mekMultiplier(second.getCount() - count, Upgrade.ENERGY);
            return factory.energy() <= factory.energyCapacityWithMekMultiplier(remainingMultiplier);
        }
        return true;
    }

    private ItemStack stackAt(int slot) {
        if (slot == 0) {
            return first;
        }
        if (slot == 1) {
            return second;
        }
        if (kind == Kind.THERMAL) {
            return slot == 2 ? muffling : ItemStack.EMPTY;
        }
        return slot >= 2 && slot < SOCKET_KEYS.size() ? additional[slot - 2] : ItemStack.EMPTY;
    }

    private void assign(int slot, ItemStack value) {
        if (slot == 0) {
            first = value;
        } else if (slot == 1) {
            second = value;
        } else if (kind == Kind.THERMAL) {
            muffling = value;
        } else {
            additional[slot - 2] = value;
        }
    }

    private void set(int slot, ItemStack value) {
        assign(slot, value);
        if (upgrades != null) {
            upgrades.syncCount(slot, value.getCount());
        }
        refresh();
        if (structure == null) {
            tile.setChanged();
        } else {
            structure.changed();
        }
    }

    private void refresh() {
        if (kind == Kind.MEKANISM) {
            var coil = coil();
            storageMultiplier = CofhParts.storageMultiplier(first, coil) * (count(MekThermalPart.FACTORY_BUFFER) > 0 ? 1.5 : 1);
            contentCapacityMultiplier = CofhParts.storageMultiplier(first, ItemStack.EMPTY);
            fluidCapacityMultiplier = contentCapacityMultiplier * (count(MekThermalPart.FLUID_BUFFER) > 0 ? CofhParts.tankMultiplier() : 1);
            chemicalCapacityMultiplier = contentCapacityMultiplier * (count(MekThermalPart.CHEMICAL_BUFFER) > 0 ? 1.5 : 1);
            transferMultiplier = CofhParts.transferMultiplier(coil);
            if (processing != null) {
                processing.configure(componentTier(), count(MekThermalPart.SPEED));
            }
            if (mekHost == MekComponentHost.GENERATOR) {
                generation = new MekGeneration(count(MekThermalPart.EXPORT) > 0, count(MekThermalPart.FUEL_RECOVERY),
                        count(MekThermalPart.GENERATION_EFFICIENCY) > 0, count(MekThermalPart.GAS_BURN) > 0,
                        count(MekThermalPart.RENEWABLE) > 0, count(MekThermalPart.THROTTLE) > 0, count(MekThermalPart.MOONLIGHT) > 0);
            }
            bulkEjection = count(MekThermalPart.BULK) != 0;
            sawdustRecovery = count(MekThermalPart.SAWDUST) > 0;
            itemRules = null;
            fluidRules = null;
            for (int s = 1; s < trackedSockets(); s++) {
                var stack = stackAt(s);
                var augment = MekThermalPart.forStack(stack);
                if (augment == MekThermalPart.ITEM_FILTER) {
                    itemRules = CofhParts.itemRules(stack);
                } else if (augment == MekThermalPart.FLUID_FILTER) {
                    fluidRules = CofhParts.fluidRules(stack);
                }
            }
            int efficiency = count(MekThermalPart.EFFICIENCY);
            energyUsage = efficiency == 0 ? 1 : Math.pow(CofhParts.energyUsage(MekThermalPart.EFFICIENCY.stack()), efficiency);
        }
    }

    private boolean valid(int slot, ItemStack stack) {
        if (slot < 0 || slot >= slots() || stack.isEmpty()) {
            return false;
        }
        if (kind == Kind.THERMAL) {
            return isThermalUpgrade(slot, stack);
        }
        var part = MekThermalPart.forStack(stack);
        if (!supports(part) || part.isComponent() != (slot == 0)) {
            return false;
        }
        if (slot == 0) {
            return true;
        }
        return slot <= componentTier() && (part != MekThermalPart.FACTORY_BUFFER || componentTier() >= 2)
                && (part.isCoil() ? coil().isEmpty() : count(part) < part.limit());
    }

    private int limit(int slot) {
        return kind == Kind.MEKANISM ? 1 : thermalUpgrade(slot).getMax();
    }

    private ItemStack readSlot(int slot, CompoundTag tag, String key) {
        ItemStack loaded = ItemStack.of(tag.getCompound(key));
        if (!valid(slot, loaded)) {
            return ItemStack.EMPTY;
        }
        loaded.setCount(Math.min(loaded.getCount(), limit(slot)));
        return loaded;
    }

    @Override
    public CompoundTag serializeNBT() {
        var tag = new CompoundTag();
        for (int slot = 0; slot < trackedSockets(); slot++) {
            if (!stackAt(slot).isEmpty()) {
                tag.put(socketKey(slot), stackAt(slot).save(new CompoundTag()));
            }
        }
        if (upgrades != null) {
            var component = upgrades.getComponent();
            if (!component.getUpgradeSlot().isEmpty()) {
                tag.put("upgrade_input", component.getUpgradeSlot().getStack().save(new CompoundTag()));
            }
            if (!component.getUpgradeOutputSlot().isEmpty()) {
                tag.put("upgrade_output", component.getUpgradeOutputSlot().getStack().save(new CompoundTag()));
            }
            if (upgrades.progress() > 0) {
                tag.putInt("upgrade_progress", upgrades.progress());
            }
        }
        if (processing != null) {
            processing.write(tag);
        }
        return tag;
    }

    private String socketKey(int slot) {
        return kind == Kind.THERMAL && slot == 2 ? "muffling" : SOCKET_KEYS.get(slot);
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        // Clear before checking mutually exclusive groups or reloading the same snapshot rejects itself.
        for (int slot = 0; slot < trackedSockets(); slot++) {
            assign(slot, ItemStack.EMPTY);
        }
        for (int slot = 0; slot < trackedSockets(); slot++) {
            assign(slot, readSlot(slot, tag, socketKey(slot)));
        }
        if (kind == Kind.THERMAL && (upgrades != null || tag.contains("upgrade_input") || tag.contains("upgrade_output"))) {
            var component = upgradeHost().getComponent();
            syncUpgradeCounts();
            component.getUpgradeSlot().createContainerSlot().set(ItemStack.of(tag.getCompound("upgrade_input")));
            component.getUpgradeOutputSlot().createContainerSlot().set(ItemStack.of(tag.getCompound("upgrade_output")));
            upgrades.syncProgress(component.getUpgradeSlot().isEmpty() ? 0 : Math.max(0, Math.min(1_000, tag.getInt("upgrade_progress"))));
        }
        refresh();
        if (processing != null) {
            processing.read(tag);
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        return capability == CAPABILITY ? exposed.cast() : LazyOptional.empty();
    }

    public enum Kind {
        THERMAL(1), MEKANISM(2);

        private final int slots;

        Kind(int slots) {
            this.slots = slots;
        }

        public int slots() {
            return slots;
        }
    }
}
