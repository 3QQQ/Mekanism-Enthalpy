package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class FactoryRecipeTransferPackets {
    private static final String VERSION = "1";
    private static final int FINGERPRINT_LENGTH = 64;
    private static final SimpleChannel CHANNEL = channel("factory_recipe_transfer");
    private static final SimpleChannel SHARED_CHANNEL = channel("factory_recipe_shared_transfer");

    private static SimpleChannel channel(String path) {
        return NetworkRegistry.newSimpleChannel(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path), () -> VERSION,
                NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    }

    private FactoryRecipeTransferPackets() {
    }

    public static void register() {
        register(CHANNEL, false);
        register(SHARED_CHANNEL, true);
    }

    private static void register(SimpleChannel channel, boolean allowSharedMove) {
        channel.messageBuilder(LoadRecipe.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((request, buffer) -> {
                    buffer.writeVarInt(request.menuId());
                    buffer.writeResourceLocation(request.recipe());
                    buffer.writeUtf(request.fingerprint(), FINGERPRINT_LENGTH);
                    buffer.writeBoolean(request.allLanes());
                })
                .decoder(buffer -> new LoadRecipe(buffer.readVarInt(), buffer.readResourceLocation(),
                        buffer.readUtf(FINGERPRINT_LENGTH), buffer.readBoolean()))
                .consumerMainThread((request, context) -> handle(request, context.get().getSender(), allowSharedMove))
                .add();
    }

    public static boolean available(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    public static boolean supportsSharedMove(Connection connection) {
        return SHARED_CHANNEL.isRemotePresent(connection);
    }

    public static void send(int menuId, ResourceLocation recipe, String fingerprint, boolean allLanes, boolean allowSharedMove) {
        var channel = allowSharedMove ? SHARED_CHANNEL : CHANNEL;
        channel.sendToServer(new LoadRecipe(menuId, recipe, fingerprint, allLanes));
    }

    private static void handle(LoadRecipe request, ServerPlayer player, boolean allowSharedMove) {
        if (player == null || player.isSpectator() || !(player.containerMenu instanceof RedstoneFactoryMenu menu)
                || menu.containerId != request.menuId() || !menu.stillValid(player)
                || request.fingerprint().length() != FINGERPRINT_LENGTH || !ThermalEndpoints.available()) {
            return;
        }
        var result = FactoryRecipeTransfer.load(menu, player, request.recipe(), request.fingerprint(), request.allLanes(), allowSharedMove);
        if (result != FactoryRecipeTransfer.Result.OK) {
            player.displayClientMessage(result.message(), true);
        }
    }

    private record LoadRecipe(int menuId, ResourceLocation recipe, String fingerprint, boolean allLanes) {}
}

