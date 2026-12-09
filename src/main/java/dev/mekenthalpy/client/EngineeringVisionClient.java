package dev.mekenthalpy.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.mekanism.EngineeringVision;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class EngineeringVisionClient {
    private static final KeyMapping TOGGLE = new KeyMapping("key.mekenthalpy.engineering_vision", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "itemGroup.mekenthalpy.main");
    private static ClientLevel currentLevel;
    private static boolean enabled;
    private static long nextRefresh;

    private EngineeringVisionClient() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (currentLevel != client.level) {
            currentLevel = client.level;
            enabled = false;
            EngineeringVision.clearSnapshot();
            nextRefresh = 0;
        }
        var player = client.player;
        var connection = client.getConnection();
        boolean holding = player != null && client.screen == null && EngineeringVision.canInspect(player);
        boolean available = connection != null && connection.hasChannel(EngineeringVision.Request.TYPE);
        while (TOGGLE.consumeClick()) {
            if (holding) {
                if (available) {
                    enabled = !enabled;
                    nextRefresh = 0;
                }
                String message = available ? enabled ? "enabled" : "disabled" : "unavailable";
                player.displayClientMessage(Component.translatable("message.mekenthalpy.engineering_vision." + message), true);
            }
        }
        if (!holding || !enabled || !available || currentLevel == null) {
            EngineeringVision.clearSnapshot();
            return;
        }
        long now = currentLevel.getGameTime();
        if (now >= nextRefresh) {
            PacketDistributor.sendToServer(EngineeringVision.Request.INSTANCE);
            nextRefresh = now + EngineeringVision.REFRESH_INTERVAL;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !enabled) {
            return;
        }
        var client = Minecraft.getInstance();
        var player = client.player;
        var level = client.level;
        var received = EngineeringVision.lastSnapshot();
        if (player == null || level != currentLevel || level == null || client.screen != null || client.options.hideGui
                || !EngineeringVision.canInspect(player) || received == null || !received.snapshot().dimension().equals(level.dimension().location())
                || level.getGameTime() - received.receivedAt() > 3 * EngineeringVision.REFRESH_INTERVAL) {
            return;
        }
        var camera = event.getCamera().getPosition();
        var buffers = client.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        var selected = client.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : null;
        var poses = event.getPoseStack();
        for (var device : received.snapshot().devices()) {
            if (!level.isLoaded(device.device()) || player.blockPosition().distSqr(device.device()) > EngineeringVision.RANGE * EngineeringVision.RANGE
                    || !(level.getBlockEntity(device.device()) instanceof MachineUpgrades.RadialHost)) {
                continue;
            }
            var bounds = device.area().bounds();
            if (event.getFrustum().isVisible(bounds)) {
                float alpha = device.device().equals(selected) ? 0.92F : 0.58F;
                LevelRenderer.renderLineBox(poses, lines, bounds.move(-camera.x, -camera.y, -camera.z), 1F, 0.73F, 0.32F, alpha);
            }
        }
        buffers.endBatch(RenderType.lines());
    }
}
