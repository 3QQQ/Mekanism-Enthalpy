package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.text.EnumColor;
import mekanism.common.MekanismLang;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.util.StorageUtils;
import mekanism.common.util.text.EnergyDisplay;
import mekanism.common.util.text.TextUtils;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Mekanism's capacity line reads the bare tier even when the item handler has more space. */
@Mod.EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class MekStorageTooltip {
    private MekStorageTooltip() {
    }

    @SubscribeEvent
    public static void updateRecipes(net.minecraftforge.client.event.RecipesUpdatedEvent event) {
        if (dev.mekenthalpy.integration.thermal.ThermalEndpoints.available()) {
            dev.mekenthalpy.integration.thermal.WetSievingRecipe.clientUpdate(event.getRecipeManager());
        }
    }

    @SubscribeEvent
    public static void showCapacity(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var kind = MekCarriedParts.equippedStorage(stack);
        if (kind == null) {
            return;
        }
        var field = switch (kind) {
            case ENERGY_CUBE -> MekanismLang.CAPACITY;
            case FLUID_TANK, CHEMICAL_TANK -> MekanismLang.CAPACITY_MB;
            case BIN -> MekanismLang.CAPACITY_ITEMS;
            default -> null;
        };
        if (field == null) {
            return;
        }
        var lines = event.getToolTip().listIterator();
        while (lines.hasNext()) {
            if (!(lines.next().getContents() instanceof TranslatableContents line) || !field.getTranslationKey().equals(line.getKey())) {
                continue;
            }
            Object value;
            if (kind == MekComponentHost.ENERGY_CUBE) {
                var energy = StorageUtils.getEnergyContainer(stack, 0);
                if (energy == null) {
                    return;
                }
                value = EnergyDisplay.of(energy.getMaxEnergy());
            } else {
                long capacity = switch (kind) {
                    case BIN -> MekCarriedParts.binCapacity(stack);
                    case FLUID_TANK -> stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)
                            .map(tanks -> tanks.getTankCapacity(0)).orElse(0);
                    case CHEMICAL_TANK -> stack.getCapability(Capabilities.GAS_HANDLER)
                            .map(tanks -> tanks.getTankCapacity(0)).orElse(0L);
                    default -> 0;
                };
                if (capacity <= 0) {
                    return;
                }
                value = TextUtils.format(capacity);
            }
            lines.set(field.translateColored(EnumColor.INDIGO, EnumColor.GRAY, value));
            return;
        }
    }
}
