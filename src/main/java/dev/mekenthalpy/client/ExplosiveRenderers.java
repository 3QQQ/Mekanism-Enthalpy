package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.explosive.EnthalpyExplosives;
import dev.mekenthalpy.explosive.Payload;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.TntMinecartRenderer;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ExplosiveRenderers {
    private ExplosiveRenderers() {
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        for (var payload : Payload.values()) {
            if (payload.hasBlock()) {
                event.registerEntityRenderer(EnthalpyExplosives.primed(payload), TntRenderer::new);
                event.registerEntityRenderer(EnthalpyExplosives.cart(payload), TntMinecartRenderer::new);
            }
            event.registerEntityRenderer(EnthalpyExplosives.projectile(payload), ThrownItemRenderer::new);
        }
    }
}
