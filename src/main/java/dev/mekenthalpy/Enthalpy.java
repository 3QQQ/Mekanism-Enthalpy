package dev.mekenthalpy;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.integration.mekanism.AddonStorageUpgrades;
import dev.mekenthalpy.integration.thermal.MachinePartDrops;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.FactoryFluidSync;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransferPackets;
import dev.mekenthalpy.integration.thermal.MekPartClicks;
import dev.mekenthalpy.integration.thermal.MekBinParts;
import dev.mekenthalpy.integration.thermal.MekFilterClicks;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.integration.thermal.adaptive.ProcessingReload;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Enthalpy.MOD_ID)
public final class Enthalpy {
    public static final String MOD_ID = "mekenthalpy";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Enthalpy(FMLJavaModLoadingContext context) {
        var bus = context.getModEventBus();
        bus.addListener(this::commonSetup);
        bus.addListener(MachineParts::register);
        dev.mekenthalpy.integration.thermal.ComponentPolicy.register(context);
        if (ModList.get().isLoaded("thermal_expansion") && ModList.get().isLoaded("thermal")) {
            dev.mekenthalpy.integration.thermal.WetSievingRecipe.register(bus);
        }
        dev.mekenthalpy.integration.thermal.adaptive.AdaptiveSawingRecipe.register(bus);
        RedstoneFactoryMenu.REGISTRY.register(bus);
        RedstoneFactoryBlock.BLOCKS.register(bus);
        for (String name : new String[]{"atomic_integral_component", "antimatter_integral_component", "bulk_ejection_augment",
                "generator_efficiency_augment", "renewable_generation_augment", "gas_burn_rate_augment", "moonlight_generation_augment",
                "chemical_capacity_augment", "factory_energy_capacity_augment",
                "sawdust_recovery_augment"}) {
            RedstoneFactoryBlock.ITEMS.register(name, () -> new Item(new Item.Properties()));
        }
        for (var special : dev.mekenthalpy.factory.FactorySpecialization.values()) {
            RedstoneFactoryBlock.ITEMS.register(special.itemName(), special::createItem);
        }
        RedstoneFactoryBlock.ITEMS.register(bus);
        RedstoneFactoryBlock.TILES.register(bus);
        EnthalpyCreativeTab.register(bus);
        MachinePartDrops.REGISTRY.register(bus);
        MekPartClicks.register();
        FactoryFluidSync.register();
        FactoryRecipeTransferPackets.register();
        MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.world.level.block.entity.BlockEntity.class, MachineParts::attach);
        MinecraftForge.EVENT_BUS.addListener(RedstoneFactoryBlock::protectBreak);
        MinecraftForge.EVENT_BUS.addListener(MekBinParts::interact);
        MinecraftForge.EVENT_BUS.addListener(MekFilterClicks::use);
        MinecraftForge.EVENT_BUS.addListener(dev.mekenthalpy.integration.thermal.HoldingRemoval::onPlace);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            AddonStorageUpgrades.configure();
            dev.mekenthalpy.integration.thermal.HoldingSupport.register();
            if (!ModList.get().isLoaded("thermal_expansion")) {
                LOGGER.info("MKE Forge started without Thermal Expansion");
            } else if (ThermalEndpoints.available()) {
                MinecraftForge.EVENT_BUS.addListener(RedstoneFactoryThermal::onInstaller);
                MinecraftForge.EVENT_BUS.addListener(ProcessingReload::onReload);
                MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, ProcessingReload::onTags);
                MinecraftForge.EVENT_BUS.addListener(ProcessingReload::onStarted);
                MinecraftForge.EVENT_BUS.addListener(ProcessingReload::onStop);
                LOGGER.info("MKE Forge enabled Thermal and Mekanism machine and factory integration");
            } else {
                LOGGER.warn("MKE Forge could not resolve the expected registry entry points for Thermal compatibility");
            }
        });
    }
}
