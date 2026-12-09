package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.material.Rubberwood;
import net.minecraft.client.renderer.Sheets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class RubberwoodClient {
    private RubberwoodClient() {
    }

    @SubscribeEvent
    public static void registerMaterials(FMLClientSetupEvent event) {
        event.enqueueWork(() -> Sheets.addWoodType(Rubberwood.WOOD_TYPE));
    }
}
