package dev.mekenthalpy;

import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;

final class EnthalpyCreativeTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Enthalpy.MOD_ID);

    private EnthalpyCreativeTab() {}

    static void register(IEventBus bus) {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.mekenthalpy.main"))
                .icon(() -> new ItemStack(RedstoneFactoryBlock.Variant.WET_SIEVE.block()))
                .displayItems((parameters, output) -> {
                    if (ThermalEndpoints.available()) {
                        for (var variant : RedstoneFactoryBlock.Variant.values()) {
                            output.accept(variant.block());
                        }
                        for (var item : RedstoneFactoryBlock.ITEMS.getEntries()) {
                            if (!(item.get() instanceof BlockItem)) {
                                output.accept(item.get());
                            }
                        }
                    }
                }).build());
        TABS.register(bus);
    }
}
