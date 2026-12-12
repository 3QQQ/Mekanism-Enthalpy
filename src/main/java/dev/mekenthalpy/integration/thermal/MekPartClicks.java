package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class MekPartClicks {
    private static final String PROTOCOL = "5";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Enthalpy.MOD_ID, "machine_parts"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private MekPartClicks() {
    }

    public static void register() {
        CHANNEL.messageBuilder(SocketClick.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((click, buffer) -> {
                    buffer.writeVarInt(click.menuId());
                    buffer.writeByte(click.socket());
                })
                .decoder(buffer -> new SocketClick(buffer.readVarInt(), buffer.readUnsignedByte()))
                .consumerMainThread((click, context) -> handle(click, context.get().getSender()))
                .add();
    }

    public static void send(int menuId, int socket) {
        CHANNEL.sendToServer(new SocketClick(menuId, socket));
    }

    private static void handle(SocketClick click, ServerPlayer player) {
        int socket = click.socket();
        if (socket < 0 || player == null || !(player.containerMenu instanceof MekanismTileContainer<?> menu)
                || menu.containerId != click.menuId() || !menu.stillValid(player)
                || !SelectedWindowData.UNSPECIFIED.equals(menu.getSelectedWindow(player.getUUID()))) {
            return;
        }
        var parts = MachineParts.get(menu.getTileEntity());
        if (parts == null || parts.kind() != MachineParts.Kind.MEKANISM || socket >= parts.slots() || !parts.canEdit(player, menu.getTileEntity())) {
            return;
        }

        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) {
            if (parts.copyAt(socket).isEmpty()) {
                return;
            }
            ItemStack removed = parts.remove(socket);
            if (removed.isEmpty()) {
                player.displayClientMessage(parts.removalBlocked(socket), true);
            } else {
                menu.setCarried(removed);
                menu.broadcastChanges();
            }
        } else if (parts.install(socket, carried)) {
            menu.broadcastChanges();
        } else {
            var part = MekThermalPart.forStack(carried);
            String message;
            if (!parts.copyAt(socket).isEmpty()) {
                message = "part_slot_full";
            } else if (!parts.supports(part) || part.isComponent() != (socket == 0)) {
                message = "part_incompatible";
            } else if (!parts.allowedByPack(socket, part)) {
                message = "pack_restriction";
            } else if (part == MekThermalPart.FACTORY_BUFFER && parts.componentTier() < 2) {
                message = "reinforced_required";
            } else if (socket > parts.componentTier()) {
                message = "component_required";
            } else {
                message = part.isCoil() ? "coil_limit" : "augment_limit";
            }
            player.displayClientMessage(Component.translatable("message.mekenthalpy." + message), true);
        }
    }

    private record SocketClick(int menuId, int socket) {
    }
}
