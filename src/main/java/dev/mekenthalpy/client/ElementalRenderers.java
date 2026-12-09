package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.elemental.ElementKind;
import dev.mekenthalpy.elemental.ElementalMob;
import dev.mekenthalpy.elemental.EnthalpyElementals;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ElementalRenderers {
    private ElementalRenderers() {
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var kind : ElementKind.values()) {
            event.registerLayerDefinition(layer(kind), () -> ElementalModel.layer(kind));
        }
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var kind : ElementKind.values()) {
            event.registerEntityRenderer(EnthalpyElementals.mob(kind), context -> new Renderer(context, kind));
            event.registerEntityRenderer(EnthalpyElementals.bolt(kind), context -> new ThrownItemRenderer<>(context, .72F, true));
        }
    }

    private static ModelLayerLocation layer(ElementKind kind) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, kind.id), "main");
    }

    private static final class Renderer extends MobRenderer<ElementalMob, ElementalModel> {
        private final ResourceLocation texture;

        private Renderer(EntityRendererProvider.Context context, ElementKind kind) {
            super(context, new ElementalModel(context.bakeLayer(layer(kind)), kind), .43F);
            texture = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "textures/entity/" + kind.id + ".png");
        }

        @Override
        public ResourceLocation getTextureLocation(ElementalMob entity) {
            return texture;
        }
    }
}
