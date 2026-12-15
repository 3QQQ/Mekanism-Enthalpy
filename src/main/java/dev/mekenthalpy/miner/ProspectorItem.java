package dev.mekenthalpy.miner;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.EquipmentIntegral;
import dev.mekenthalpy.item.HardenableEquipment;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.List;
import mekanism.api.radial.RadialData;
import mekanism.api.radial.mode.IRadialMode;
import mekanism.common.lib.radial.IGenericRadialModeItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class ProspectorItem extends Item implements IGenericRadialModeItem, HardenableEquipment {
    public ProspectorItem() {
        super(new Properties().stacksTo(1));
    }

    public static int diameter(ItemStack stack) {
        var integral = stack.get(InnovationItems.INTEGRAL);
        return integral == null ? 3 : integral.profile().capacityMultiplier() >= 4 ? 7 : 5;
    }

    @Override
    public ItemStack integralPart(ItemStack stack) {
        var value = stack.get(InnovationItems.INTEGRAL);
        return value == null ? ItemStack.EMPTY : value.part().copy();
    }

    @Override
    public boolean isHardened(ItemStack stack) {
        return stack.has(InnovationItems.INTEGRAL);
    }

    @Override
    public void setHardened(ItemStack stack, boolean hardened) {
        if (!hardened) stack.remove(InnovationItems.INTEGRAL);
        else if (!isHardened(stack)) stack.set(InnovationItems.INTEGRAL,
                new EquipmentIntegral(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack(), EquipmentIntegral.Profile.HARDENED));
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return true;
    }

    @Override
    public InstallResult installIntegral(ServerLevel level, ItemStack stack, ItemStack source) {
        if (!source.is(EquipmentIntegral.COMPONENTS)) return InstallResult.WRONG_MACHINE;
        var profile = MachineUpgrades.equipmentIntegral(level, source).orElse(null);
        if (profile == null) return InstallResult.WRONG_MACHINE;
        int next = profile.capacityMultiplier() >= 4 ? 7 : 5;
        if (diameter(stack) >= next) return InstallResult.OCCUPIED_SLOT;
        stack.set(InnovationItems.INTEGRAL, new EquipmentIntegral(source.copyWithCount(1), profile));
        return InstallResult.INSTALLED;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (player.isShiftKeyDown()) changeMode(player, stack, 1, DisplayChange.NONE);
            else ProspectorSurvey.open(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    static List<ResourceLocation> sources(ServerLevel level) {
        var zone = VeinRules.get(level).zone(level);
        return zone == null ? List.of() : VeinSources.available(level, zone);
    }

    static void select(ServerPlayer player, ItemStack stack, ResourceLocation source) {
        VeinResonatorItem.preference(stack, source);
        player.displayClientMessage(VirtualMining.text("source", VeinSources.title(source)), true);
    }

    @Override
    public RadialData<?> getRadialData(ItemStack stack) {
        return VeinWheel.INSTANCE;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <M extends IRadialMode> M getMode(ItemStack stack, RadialData<M> data) {
        return data == VeinWheel.INSTANCE ? (M) VeinWheel.INSTANCE.selected(VeinResonatorItem.preferred(stack)) : null;
    }

    @Override
    public <M extends IRadialMode> void setMode(ItemStack stack, Player player, RadialData<M> data, M mode) {
        if (player instanceof ServerPlayer server && !player.isSpectator() && data == VeinWheel.INSTANCE
                && mode instanceof VeinWheel.Option choice && sources(server.serverLevel()).contains(choice.id())) {
            select(server, stack, choice.id());
        }
    }

    @Override
    public void changeMode(Player player, ItemStack stack, int shift, DisplayChange display) {
        if (!(player instanceof ServerPlayer server) || player.isSpectator() || shift == 0) return;
        var choices = sources(server.serverLevel());
        if (choices.isEmpty()) return;
        var id = VeinResonatorItem.preferred(stack);
        int current = id == null ? 0 : choices.indexOf(id);
        select(server, stack, choices.get(current < 0 ? 0 : Math.floorMod((long) current + shift, choices.size())));
    }

    @Override
    public Component getScrollTextComponent(ItemStack stack) {
        var mode = VeinWheel.INSTANCE.selected(VeinResonatorItem.preferred(stack));
        return mode == null ? VirtualMining.text("disabled") : VirtualMining.text("source", mode.sliceName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(getScrollTextComponent(stack).copy().withStyle(ChatFormatting.AQUA));
        lines.add(VirtualMining.text("scan_size", diameter(stack)).withStyle(ChatFormatting.GOLD));
        lines.add(VirtualMining.text("scan_hint").withStyle(ChatFormatting.GRAY));
        if (isHardened(stack)) lines.add(integralPart(stack).getHoverName());
    }
}
