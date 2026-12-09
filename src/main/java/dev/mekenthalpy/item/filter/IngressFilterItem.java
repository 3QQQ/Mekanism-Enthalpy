package dev.mekenthalpy.item.filter;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.IngressFilterMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IngressFilterItem extends Item {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    public static final DeferredItem<IngressFilterItem> ITEM = ITEMS.register("item_filter_augment", () -> new IngressFilterItem(IngressFilter.Kind.ITEM));
    public static final DeferredItem<IngressFilterItem> FLUID = ITEMS.register("fluid_filter_augment", () -> new IngressFilterItem(IngressFilter.Kind.FLUID));
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<IngressFilter>> FILTER = COMPONENTS.registerComponentType("ingress_filter",
            builder -> builder.persistent(IngressFilter.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(IngressFilter.CODEC)));

    private final IngressFilter.Kind kind;

    private IngressFilterItem(IngressFilter.Kind kind) {
        super(new Properties().stacksTo(1));
        this.kind = kind;
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        IngressFilterMenu.register(bus);
    }

    public IngressFilter.Kind kind() {
        return kind;
    }

    public static IngressFilter read(ItemStack stack) {
        return stack.getOrDefault(FILTER, IngressFilter.OPEN);
    }

    public static void write(ItemStack stack, IngressFilter config) {
        stack.set(FILTER, config);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }
        if (player instanceof ServerPlayer owner) {
            int index = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
            IngressFilterMenu.openHeld(owner, index, this, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.ingress_filter").withStyle(ChatFormatting.GRAY));
    }
}
