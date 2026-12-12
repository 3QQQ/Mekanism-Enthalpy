package dev.mekenthalpy.integration.thermal;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public enum MekThermalPart {
    HARDENED(ThermalEndpoints.HARDENED_COMPONENT, "menu.mekenthalpy.hardened_storage"),
    STORAGE_COIL(ThermalEndpoints.STORAGE_COIL, "menu.mekenthalpy.coil_storage");

    private final ResourceLocation itemId;
    private final String tooltip;

    MekThermalPart(ResourceLocation itemId, String tooltip) {
        this.itemId = itemId;
        this.tooltip = tooltip;
    }

    public int socket() {
        return ordinal();
    }

    public Component description() {
        return Component.translatable(tooltip);
    }

    public ItemStack stack() {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(itemId));
    }

    public static MekThermalPart forSocket(int slot) {
        return switch (slot) {
            case 0 -> HARDENED;
            case 1 -> STORAGE_COIL;
            default -> null;
        };
    }

    public static MekThermalPart forStack(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (HARDENED.itemId.equals(id)) {
            return HARDENED;
        }
        return STORAGE_COIL.itemId.equals(id) ? STORAGE_COIL : null;
    }
}
