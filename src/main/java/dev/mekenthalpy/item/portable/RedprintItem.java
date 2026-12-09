package dev.mekenthalpy.item.portable;

import mekanism.api.IConfigCardAccess;
import mekanism.api.SerializationConstants;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.item.ItemConfigurationCard;
import mekanism.common.registries.MekanismDataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class RedprintItem extends ItemConfigurationCard {
    RedprintItem() {
        super(new Properties());
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return useOn(context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var access = world.getCapability(Capabilities.CONFIG_CARD, pos, context.getClickedFace());
        if (player == null || access == null) {
            return InteractionResult.PASS;
        }
        if (player.isSpectator() || !IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, world, pos)) {
            return InteractionResult.FAIL;
        }
        var stack = context.getItemInHand();
        var config = stack.get(MekanismDataComponents.CONFIGURATION_DATA);
        if (!world.isClientSide()) {
            if (config == null || config.isEmpty() || player.isShiftKeyDown()) {
                var captured = access.getConfigurationData(world.registryAccess(), player).copy();
                captured.putString(SerializationConstants.DATA_TYPE, BuiltInRegistries.BLOCK.getKey(access.getConfigurationDataType()).toString());
                captured.putString(SerializationConstants.DATA_NAME, access.getConfigCardName());
                stack.set(MekanismDataComponents.CONFIGURATION_DATA, captured);
                player.displayClientMessage(Component.translatable("message.mekenthalpy.redprint.saved",
                        Component.translatable(access.getConfigCardName())), true);
            } else if (!apply(access, world, player, config)) {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.redprint.incompatible"), true);
                return InteractionResult.FAIL;
            } else {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.redprint.applied"), true);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide());
    }

    static void onPlacement(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var held = player.getOffhandItem();
        if (!held.is(PortableEquipment.REDPRINT.get())) {
            return;
        }
        var config = held.get(MekanismDataComponents.CONFIGURATION_DATA);
        var pos = event.getPos().immutable();
        var placed = level.getBlockEntity(pos);
        if (config == null || config.isEmpty() || placed == null) {
            return;
        }
        var snapshot = config.copy();
        var server = level.getServer();
        // The placement event precedes block updates and can still be rolled back by another listener.
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (event.isCanceled() || player.isRemoved() || player.level() != level || placed.isRemoved()
                    || !level.isLoaded(pos) || level.getBlockEntity(pos) != placed
                    || !IBlockSecurityUtils.INSTANCE.canAccess(player, level, pos)) {
                return;
            }
            var access = level.getCapability(Capabilities.CONFIG_CARD, pos, null);
            if (access != null) {
                apply(access, level, player, snapshot);
            }
        }));
    }

    private static boolean apply(IConfigCardAccess target, Level level, Player player, CompoundTag config) {
        var id = ResourceLocation.tryParse(config.getString(SerializationConstants.DATA_TYPE));
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)
                || !target.isConfigurationDataCompatible(BuiltInRegistries.BLOCK.get(id))) {
            return false;
        }
        target.setConfigurationData(level.registryAccess(), player, config.copy());
        target.configurationDataSet();
        return true;
    }
}
