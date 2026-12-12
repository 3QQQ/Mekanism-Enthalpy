package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryFluidStorage.TankContents;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class FactoryFluidSync {
    private static final String PROTOCOL = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Enthalpy.MOD_ID, "factory_fluids"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private FactoryFluidSync() {
    }

    public static void register() {
        CHANNEL.messageBuilder(Tanks.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((state, buffer) -> {
                    buffer.writeVarInt(state.menuId);
                    buffer.writeByte(state.contents.size());
                    for (var tank : state.contents) {
                        buffer.writeFluidStack(tank.fluid());
                        buffer.writeVarInt(tank.capacity());
                    }
                })
                .decoder(buffer -> {
                    int menuId = buffer.readVarInt();
                    int count = buffer.readUnsignedByte();
                    if (count < 1 || count > 3) {
                        throw new IllegalArgumentException("Invalid factory tank count: " + count);
                    }
                    var contents = new ArrayList<TankContents>(count);
                    for (int tank = 0; tank < count; tank++) {
                        contents.add(new TankContents(buffer.readFluidStack(), buffer.readVarInt()));
                    }
                    return new Tanks(menuId, List.copyOf(contents));
                })
                .consumerMainThread((state, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.update(state)))
                .add();
    }

    public static void send(ServerPlayer player, int menuId, List<TankContents> contents) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Tanks(menuId, contents));
    }

    private record Tanks(int menuId, List<TankContents> contents) {
    }

    private static final class Client {
        private static void update(Tanks state) {
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof RedstoneFactoryMenu menu
                    && menu.containerId == state.menuId && menu.variant().hasFluidTanks()) {
                menu.setTankContents(state.contents);
            }
        }
    }
}
