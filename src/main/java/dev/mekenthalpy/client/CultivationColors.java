package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.CultivationItems;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class CultivationColors {
    private CultivationColors() {
    }

    @SubscribeEvent
    public static void register(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1 ? DyedItemColor.getOrDefault(stack, 0xFF64A8B3) : -1,
                CultivationItems.WATERING_CAN.get());
    }
}
