package dev.mekenthalpy.item.innovation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.EquipmentIntegral;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class InnovationItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);

    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY = number("field_energy", Integer.MAX_VALUE);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<EquipmentAugment>> ENERGY_COIL =
            COMPONENTS.registerComponentType("field_energy_coil", builder -> builder.persistent(EquipmentAugment.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(EquipmentAugment.CODEC)));
    private static final Codec<List<EquipmentAugment.Socket>> ADDITIONAL_CODEC = EquipmentAugment.Socket.CODEC.listOf(0, 2)
            .validate(parts -> parts.stream().map(EquipmentAugment.Socket::index).distinct().count() == parts.size()
                    ? DataResult.success(parts) : DataResult.error(() -> "Duplicate field equipment augment slot"));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<List<EquipmentAugment.Socket>>> ADDITIONAL_AUGMENTS =
            COMPONENTS.registerComponentType("field_additional_augments", builder -> builder.persistent(ADDITIONAL_CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(ADDITIONAL_CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MODE = number("field_mode", 5);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> CHARGING_PAUSED = flag("field_charging_paused");
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FILTER_MODE = number("field_filter_mode", 2);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ARROWS =
            number("field_arrows", Integer.MAX_VALUE);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DOSES = number("field_doses", 64 * 16);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> POTION_VOLUME =
            number("field_potion_volume", Integer.MAX_VALUE);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HARDENED = flag("field_hardened");
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<EquipmentIntegral>> INTEGRAL =
            COMPONENTS.registerComponentType("field_integral", builder -> builder.persistent(EquipmentIntegral.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(EquipmentIntegral.CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> QUIVER_AMMO =
            COMPONENTS.registerComponentType("field_quiver_ammo", builder -> builder.networkSynchronized(ByteBufCodecs.BOOL));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> FLUID =
            COMPONENTS.registerComponentType("field_fluid",
                    builder -> builder.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<PotionContents>> POTION =
            COMPONENTS.registerComponentType("field_potion",
                    builder -> builder.persistent(PotionContents.CODEC).networkSynchronized(PotionContents.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<MagnetFilter>> FILTER =
            COMPONENTS.registerComponentType("field_filter",
                    builder -> builder.persistent(MagnetFilter.CODEC.codec())
                            .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(MagnetFilter.CODEC.codec())));

    public static final DeferredItem<Item> DRILL_HEAD = ITEMS.registerSimpleItem("drill_head");
    public static final DeferredItem<Item> SAW_BLADE = ITEMS.registerSimpleItem("saw_blade");
    public static final DeferredItem<InnovationMiningTool> DRILL = ITEMS.register("flux_drill",
            () -> new InnovationMiningTool(true));
    public static final DeferredItem<InnovationMiningTool> SAW = ITEMS.register("flux_saw",
            () -> new InnovationMiningTool(false));
    public static final DeferredItem<PortableCapacitorItem> CAPACITOR = ITEMS.register("flux_capacitor",
            PortableCapacitorItem::new);
    public static final DeferredItem<FieldEquipmentItem> CAPACITATO = ITEMS.register("capacitato",
            () -> new FieldEquipmentItem(100_000, 40, 40, "passive") {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
                    super.appendHoverText(stack, context, tooltip, flag);
                    tooltip.add(Component.translatable("tooltip.mekenthalpy.capacitato").withStyle(ChatFormatting.GRAY));
                }
            });
    public static final DeferredItem<PortableMagnetItem> MAGNET = ITEMS.register("flux_magnet", PortableMagnetItem::new);
    public static final DeferredItem<PortableReservoirItem> RESERVOIR = ITEMS.register("fluid_reservoir",
            PortableReservoirItem::new);
    public static final DeferredItem<PotionInfuserItem> INFUSER = ITEMS.register("potion_infuser", PotionInfuserItem::new);
    public static final DeferredItem<PotionQuiverItem> QUIVER = ITEMS.register("potion_quiver", PotionQuiverItem::new);

    public static final DeferredItem<IndustrialTool> TRANSFUSER = ITEMS.register("flux_transfuser",
            () -> new IndustrialTool(IndustrialTool.Kind.TRANSFER, "siphon", "supply"));
    public static final DeferredItem<IndustrialTool> PUMP = ITEMS.register("fluivac",
            () -> new IndustrialTool(IndustrialTool.Kind.PUMP, "single_source", "connected_sources", "empty"));
    public static final DeferredItem<IndustrialTool> CHILLER = ITEMS.register("flux_chiller",
            () -> new IndustrialTool(IndustrialTool.Kind.CHILL, "single_source", "connected_sources"));
    public static final DeferredItem<IndustrialTool> IGNITER = ITEMS.register("flux_igniter",
            () -> new IndustrialTool(IndustrialTool.Kind.IGNITE, "ignite"));
    public static final DeferredItem<IndustrialTool> SPONGE = ITEMS.register("heatproof_sponge",
            () -> new IndustrialTool(IndustrialTool.Kind.SPONGE, "absorb"));

    private InnovationItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(InnovationItems::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, context) -> ((FieldEquipmentItem) stack.getItem()).energy(stack),
                DRILL.get(), SAW.get(), CAPACITOR.get(), CAPACITATO.get(), MAGNET.get(), INFUSER.get(), QUIVER.get(),
                TRANSFUSER.get(), PUMP.get(), CHILLER.get(), IGNITER.get());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> IndustrialTool.tank(stack), PUMP.get(), SPONGE.get());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> PortableReservoirItem.tank(stack), RESERVOIR.get());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new PotionDeviceTank(stack), INFUSER.get(), QUIVER.get());
    }

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> number(String id, int max) {
        return COMPONENTS.registerComponentType(id,
                builder -> builder.persistent(Codec.intRange(0, max)).networkSynchronized(ByteBufCodecs.VAR_INT));
    }

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> flag(String id) {
        return COMPONENTS.registerComponentType(id,
                builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    }
}
