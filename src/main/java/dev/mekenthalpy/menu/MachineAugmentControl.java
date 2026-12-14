package dev.mekenthalpy.menu;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import dev.mekenthalpy.integration.mekanism.NativeProcessingExperience;
import dev.mekenthalpy.machine.EnthalpyConfigurableTile;
import dev.mekenthalpy.machine.ExperienceSource;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.VeinResonatorItem;
import dev.mekenthalpy.miner.VirtualMining;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.CompatibleAugment;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import dev.mekenthalpy.upgrade.UpgradeTooltips;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.Mekanism;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.sync.SyncableByteArray;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

public final class MachineAugmentControl {
    public static final int EJECTION_PART = MachineUpgrades.EJECTION_SOCKET + 1;
    public static final int PARTS = MachineUpgrades.AUGMENT_SLOT_COUNT + 1;

    private MachineAugmentControl() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(MachineAugmentControl::registerPackets);
    }

    private static void registerPackets(RegisterPayloadHandlersEvent event) {
        event.registrar("2")
                .playToServer(PartClick.TYPE, PartClick.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        handle(player, packet);
                    }
                })
                .playToServer(SortToggle.TYPE, SortToggle.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        toggleSorting(player, packet.menuId());
                    }
                })
                .playToServer(ExperienceClaim.TYPE, ExperienceClaim.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        claimExperience(player, packet.menuId());
                    }
                })
                .playToServer(CompatibilityPage.TYPE, CompatibilityPage.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        var menu = usableMenu(player, packet.menuId());
                        if (menu != null && ((MenuView) menu).mekenthalpy$parts() instanceof View view) {
                            view.trackCompatibility = packet.open();
                            menu.broadcastChanges();
                        }
                    }
                });
    }

    public static void toggleSorting(ServerPlayer player, int menuId) {
        var menu = usableMenu(player, menuId);
        if (menu != null && menu.getTileEntity() instanceof EnthalpyConfigurableTile tile) {
            tile.setSorting(!tile.isSorting());
        }
    }

    public static void handle(ServerPlayer player, PartClick packet) {
        var menu = usableMenu(player, packet.menuId());
        if (menu == null || packet.slot() < 0 || packet.slot() >= PARTS) {
            return;
        }
        var machine = menu.getTileEntity();
        if (!MekanismMachineSupport.supports(machine)) {
            return;
        }
        if (!packet.filter()) {
            changePart(menu, machine, packet.slot(), player);
            menu.broadcastChanges();
        } else if (packet.slot() > 0 && packet.slot() < EJECTION_PART && menu.getCarried().isEmpty()) {
            IngressFilterMenu.openInstalled(player, machine, packet.slot() - 1);
        }
    }

    public static boolean claimExperience(ServerPlayer player, int menuId) {
        var menu = usableMenu(player, menuId);
        if (menu == null || !MekanismMachineSupport.supports(menu.getTileEntity())) {
            return false;
        }
        var source = experienceSource(menu.getTileEntity());
        return source != null && source.claimStoredExperience(player);
    }

    @Nullable
    public static MekanismTileContainer<?> usableMenu(ServerPlayer player, int menuId) {
        return player.containerMenu instanceof MekanismTileContainer<?> menu && menu.containerId == menuId
                && canUse(player, menu) ? menu : null;
    }

    @Nullable
    static ExperienceSource experienceSource(TileEntityMekanism machine) {
        return machine instanceof ExperienceSource source ? source : NativeProcessingExperience.find(machine);
    }

    private static boolean canUse(Player player, MekanismTileContainer<?> menu) {
        var machine = menu.getTileEntity();
        var level = machine.getLevel();
        var pos = machine.getBlockPos();
        if (level == null || player.isSpectator() || machine.isRemoved() || player.level() != level
                || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != machine
                || MultiblockGeneratorSupport.isPart(machine) && !MultiblockGeneratorSupport.ready(machine)
                || !IBlockSecurityUtils.INSTANCE.canAccess(player, level, pos, machine)) return false;
        var view = ((MenuView) menu).mekenthalpy$parts();
        if (view == null || view.accessPort == null) return player.canInteractWithBlock(pos, 0);
        var portPos = view.accessPort;
        if (!player.canInteractWithBlock(portPos, 0) || !level.hasChunkAt(portPos)) return false;
        var port = level.getBlockEntity(portPos);
        return MultiblockGeneratorSupport.connectsToController(port, machine)
                && IBlockSecurityUtils.INSTANCE.canAccess(player, level, portPos, port);
    }

    static boolean canEquip(TileEntityMekanism machine) {
        return MekanismMachineSupport.supports(machine) && MachineUpgrades.canInstall(machine);
    }

    private static void changePart(AbstractContainerMenu menu, TileEntityMekanism machine, int slot, ServerPlayer player) {
        var carried = menu.getCarried();
        if (carried.isEmpty()) {
            var removed = slot == 0 ? MachineUpgrades.removeComponent(machine) : MachineUpgrades.removeAugment(machine, slot - 1);
            if (removed.isEmpty() && MultiblockGeneratorSupport.isPart(machine)
                    && !(slot == 0 ? MachineUpgrades.component(machine) : MachineUpgrades.augment(machine, slot - 1)).isEmpty()) {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.multiblock_drain_before_removal"), true);
            }
            menu.setCarried(removed);
        } else if (canEquip(machine)) {
            boolean local = carried.getItem() instanceof VeinResonatorItem card && !card.remote();
            var result = MachineUpgrades.installMachinePart(machine, carried, slot - 1);
            if (result == MachineUpgrades.InstallResult.INSTALLED) {
                // Give menu synchronization a fresh cursor value after the one-item install.
                menu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried.copy());
                if (local) warnAboutRange(player, machine);
            } else {
                player.displayClientMessage(UpgradeTooltips.installationFailure(player.serverLevel(), carried, result), true);
            }
        } else {
            player.displayClientMessage(Component.translatable("message.mekenthalpy.recovery_only"), true);
        }
    }

    private static boolean warnAboutRange(ServerPlayer player, TileEntityMekanism tile) {
        if (!(tile instanceof MinerBridge miner)) return false;
        var view = miner.mekenthalpy$miner().snapshot();
        if (!view.outsideRange()) return false;
        player.displayClientMessage(VirtualMining.text("local_distance").append(" · ").append(view.rangeDetails())
                .withStyle(net.minecraft.ChatFormatting.RED), true);
        return true;
    }

    /** Route native upgrade-slot pickup and shift-click from the player's inventory through the same installation rules. */
    public static boolean handleNativePartClick(MekanismTileContainer<?> menu, int slotId, int button, ClickType action, Player player) {
        if (slotId < 0 || slotId >= menu.slots.size() || button < 0 || button > 1) return false;
        var tile = menu.getTileEntity();
        if (tile.getBlockState().getBlockHolder().unwrapKey().filter(key -> key.location().getNamespace().equals(Mekanism.MODID)).isEmpty()) return false;
        var window = player instanceof ServerPlayer ? menu.getSelectedWindow(player.getUUID()) : menu.getSelectedWindow();
        Slot slot = menu.getSlot(slotId);
        boolean fromInventory = action == ClickType.QUICK_MOVE && slot.container == player.getInventory()
                && slot.getContainerSlot() < 36 && slot.mayPickup(player);
        if (fromInventory) {
            if (window != null && window.type != SelectedWindowData.WindowType.UPGRADE && window.type != SelectedWindowData.WindowType.UNSPECIFIED) return false;
        } else if (action != ClickType.PICKUP || slot != menu.getUpgradeSlot() || window == null
                || window.type != SelectedWindowData.WindowType.UPGRADE) {
            return false;
        }
        var source = fromInventory ? slot.getItem() : menu.getCarried();
        if (source.isEmpty()) return false;
        // The server sends the exact remainder through normal menu synchronization.
        if (!(player instanceof ServerPlayer serverPlayer)) return UpgradeTooltips.isClientMachinePart(source);
        if (!MachineUpgrades.isMachinePart(serverPlayer.serverLevel(), source)) return false;
        if (serverPlayer.containerMenu != menu || !canUse(player, menu)) return true;
        var remainder = source.copy();
        var result = MachineUpgrades.installMachinePart(tile, remainder, -1);
        if (result == MachineUpgrades.InstallResult.INSTALLED) {
            var left = remainder.isEmpty() ? ItemStack.EMPTY : remainder;
            if (fromInventory) slot.setByPlayer(left);
            else menu.setCarried(left);
            if (!(source.getItem() instanceof VeinResonatorItem card && !card.remote() && warnAboutRange(serverPlayer, tile))) {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.part_installed", source.getHoverName()), true);
            }
        } else {
            player.displayClientMessage(UpgradeTooltips.installationFailure(serverPlayer.serverLevel(), source, result), true);
        }
        return true;
    }

    public interface MenuView {
        View mekenthalpy$parts();
    }

    public static final class View {
        private static final byte[] NOT_TRACKING = new byte[0];
        private static final StreamCodec<ByteBuf, InstallResult> AVAILABILITY_CODEC =
                ByteBufCodecs.VAR_INT.map(index -> InstallResult.values()[index], InstallResult::ordinal);
        private static final StreamCodec<ByteBuf, List<CompatibleAugment>> COMPATIBILITY_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, CompatibleAugment::item,
                ResourceLocation.STREAM_CODEC, CompatibleAugment::requiredComponent,
                ByteBufCodecs.VAR_INT, CompatibleAugment::installed,
                ByteBufCodecs.VAR_INT, CompatibleAugment::limit,
                AVAILABILITY_CODEC, CompatibleAugment::availability,
                CompatibleAugment::new
        ).apply(ByteBufCodecs.list());

        private final ItemStack[] parts = new ItemStack[PARTS];
        private MachineAugmentPreview preview = MachineAugmentPreview.EMPTY;
        private boolean trackCompatibility;
        @Nullable private BlockPos accessPort;
        private final MachineUpgrades.AugmentCatalogue catalogue;
        @Nullable private List<CompatibleAugment> lastSent;
        private byte[] encodedCompatibility = NOT_TRACKING;
        @Nullable private List<CompatibleAugment> compatibleAugments;

        public View(MekanismTileContainer<?> menu) {
            Arrays.fill(parts, ItemStack.EMPTY);
            var machine = menu.getTileEntity();
            catalogue = new MachineUpgrades.AugmentCatalogue(machine);
            for (int slot = 0; slot < parts.length; slot++) {
                int index = slot;
                menu.track(SyncableItemStack.create(
                        () -> index == 0 ? MachineUpgrades.component(machine) : MachineUpgrades.augment(machine, index - 1),
                        stack -> parts[index] = stack));
            }
            menu.track(SyncableByteArray.create(() -> MachineAugmentPreview.capture(machine).pack(),
                    data -> preview = MachineAugmentPreview.unpack(data)));
            menu.track(SyncableByteArray.create(() -> trackCompatibility && !machine.isRemoved() ? packCompatibility() : NOT_TRACKING,
                    data -> compatibleAugments = unpackCompatibility(data)));
        }

        public ItemStack part(int slot) {
            return parts[slot];
        }

        public void openedFromPort(BlockPos position) {
            accessPort = position.immutable();
        }

        public boolean showTab() {
            return !preview.recoveryOnly() || preview.experience() > 0 || Arrays.stream(parts).anyMatch(stack -> !stack.isEmpty());
        }

        public boolean usable(int slot) {
            return !preview.recoveryOnly() && (slot == EJECTION_PART ? preview.ejectionSocket() : preview.sockets() >= slot);
        }

        public boolean active(int slot) {
            return slot == 0 ? usable(0) : usable(slot) && (preview.activeMask() & 1 << (slot - 1)) != 0;
        }

        public MachineAugmentPreview preview() {
            return preview;
        }

        @Nullable
        public List<CompatibleAugment> compatibleAugments() {
            return compatibleAugments;
        }

        public void clearCompatibility() {
            compatibleAugments = null;
        }

        private byte[] packCompatibility() {
            var entries = catalogue.entries();
            if (entries != lastSent) {
                var buffer = Unpooled.buffer();
                try {
                    COMPATIBILITY_CODEC.encode(buffer, entries);
                    encodedCompatibility = ByteBufUtil.getBytes(buffer);
                    lastSent = entries;
                } finally {
                    buffer.release();
                }
            }
            return encodedCompatibility;
        }

        @Nullable
        private static List<CompatibleAugment> unpackCompatibility(byte[] data) {
            if (data.length == 0) {
                return null;
            }
            var buffer = Unpooled.wrappedBuffer(data);
            try {
                return List.copyOf(COMPATIBILITY_CODEC.decode(buffer));
            } finally {
                buffer.release();
            }
        }
    }

    public record CompatibilityPage(int menuId, boolean open) implements CustomPacketPayload {
        public static final Type<CompatibilityPage> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "machine_augment_compatibility"));
        private static final StreamCodec<ByteBuf, CompatibilityPage> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, CompatibilityPage::menuId,
                ByteBufCodecs.BOOL, CompatibilityPage::open,
                CompatibilityPage::new
        );

        @Override
        public Type<CompatibilityPage> type() {
            return TYPE;
        }
    }

    public record PartClick(int menuId, int slot, boolean filter) implements CustomPacketPayload {
        public static final Type<PartClick> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "machine_part_click"));
        private static final StreamCodec<ByteBuf, PartClick> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PartClick::menuId,
                ByteBufCodecs.VAR_INT, PartClick::slot,
                ByteBufCodecs.BOOL, PartClick::filter,
                PartClick::new);

        @Override
        public Type<PartClick> type() {
            return TYPE;
        }
    }

    public record SortToggle(int menuId) implements CustomPacketPayload {
        public static final Type<SortToggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "factory_sort_toggle"));
        private static final StreamCodec<ByteBuf, SortToggle> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, SortToggle::menuId, SortToggle::new);

        @Override
        public Type<SortToggle> type() {
            return TYPE;
        }
    }

    public record ExperienceClaim(int menuId) implements CustomPacketPayload {
        public static final Type<ExperienceClaim> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "machine_experience_claim"));
        private static final StreamCodec<ByteBuf, ExperienceClaim> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, ExperienceClaim::menuId, ExperienceClaim::new);

        @Override
        public Type<ExperienceClaim> type() {
            return TYPE;
        }
    }
}
