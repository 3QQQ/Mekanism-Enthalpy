package dev.mekenthalpy.duct;

import dev.mekenthalpy.Enthalpy;
import java.util.List;
import mekanism.common.integration.energy.EnergyCompatUtils;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Ducts {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TILES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents DATA = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> CONTENTS =
          DATA.registerComponentType("duct_contents", b -> b.persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC));

    public enum Medium {
        ITEM(64), FLUID(4000), ENERGY(32000);
        final int rate;

        Medium(int rate) {
            this.rate = rate;
        }
    }

    public static final DeferredBlock<DuctBlock> ITEM = duct("item_duct", Medium.ITEM);
    public static final DeferredBlock<DuctBlock> FLUID = duct("fluid_duct", Medium.FLUID);
    public static final DeferredBlock<DuctBlock> ENERGY = duct("energy_duct", Medium.ENERGY);
    public static final DeferredBlock<DuctBlock> CRYO = duct("cryo_energy_duct", Medium.ENERGY);
    public static final DeferredBlock<DuctBlock> SIGNALUM_ITEM = duct("signalum_item_duct", Medium.ITEM, true);
    public static final DeferredBlock<DuctBlock> SIGNALUM_FLUID = duct("signalum_fluid_duct", Medium.FLUID, true);
    public static final DeferredItem<Item> DISTRIBUTOR = module("duct_distributor");
    public static final DeferredItem<Item> SERVO = module("duct_servo");
    public static final DeferredItem<Item> TURBO = module("duct_turbo_servo");
    public static final DeferredItem<Item> RETRIEVER = module("duct_retriever");
    public static final DeferredItem<Item> REGULATOR = module("duct_regulator");
    public static final DeferredItem<Item> STOP = module("duct_cap");
    public static final DeferredItem<DuctCover> COVER = ITEMS.register("duct_cover", DuctCover::new);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DuctTile>> TILE = TILES.register("duct",
          () -> BlockEntityType.Builder.of(DuctTile::new, ITEM.get(), FLUID.get(), ENERGY.get(),
                SIGNALUM_ITEM.get(), SIGNALUM_FLUID.get(), CRYO.get()).build(null));

    private static DeferredBlock<DuctBlock> duct(String id, Medium medium) {
        return duct(id, medium, false);
    }

    private static DeferredBlock<DuctBlock> duct(String id, Medium medium, boolean powered) {
        int width = medium != Medium.ENERGY ? 8 : id.equals("cryo_energy_duct") ? 6 : 4;
        var block = BLOCKS.register(id, () -> new DuctBlock(medium, powered, width));
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredItem<Item> module(String id) {
        return ITEMS.register(id, () -> new Item(new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
                tooltip.add(Component.translatable("tooltip.mekenthalpy." + id));
                tooltip.add(Component.translatable("tooltip.mekenthalpy.duct_use"));
            }
        });
    }

    public static void register(IEventBus bus) {
        DuctCoverRecipe.register(bus);
        DuctPortMenu.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
        DATA.register(bus);
        bus.addListener(Ducts::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TILE.get(), (t, side) ->
              t.exposes(Medium.ITEM, side) ? t.itemPort(side) : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TILE.get(), (t, side) ->
              t.exposes(Medium.FLUID, side) ? t.fluidPort(side) : null);
        event.registerBlockEntity(mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), TILE.get(), (t, side) ->
              t.exposes(Medium.ENERGY, side) ? t.energyPort(side) : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TILE.get(), (t, side) ->
              t.exposes(Medium.ENERGY, side) ? (IEnergyStorage) EnergyCompatUtils.wrapStrictEnergyHandler(
                    Capabilities.EnergyStorage.BLOCK, t.energyPort(side)) : null);
    }

    private Ducts() {}
}
