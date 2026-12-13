package dev.mekenthalpy.miner;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class VeinResonatorItem extends Item {
    private static final String DATA = "mekenthalpy:vein";
    private static final Map<ServerPlayer, Confirmation> CONFIRMATIONS = new WeakHashMap<>();
    private final boolean remote;

    private record Confirmation(UUID token, ResourceLocation dimension, BlockPos pos, long deadline) {}

    public VeinResonatorItem(boolean remote) {
        super(new Item.Properties().stacksTo(remote ? 1 : 16));
        this.remote = remote;
    }

    public boolean remote() {
        return remote;
    }

    private static CompoundTag record(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(DATA);
    }

    public static UUID token(ItemStack stack) {
        var record = record(stack);
        return record.hasUUID("token") ? record.getUUID("token") : null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer player) {
            survey(player, context.getHand(), context.getClickedPos());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    public boolean survey(ServerPlayer player, InteractionHand hand, BlockPos pos) {
        var level = player.serverLevel();
        var held = player.getItemInHand(hand);
        if (!held.is(this) || player.isSpectator() || !level.hasChunkAt(pos) || !player.canInteractWithBlock(pos, 0)
                || level.isEmptyBlock(pos) || !level.mayInteract(player, pos) || !VirtualMining.allowed(level, pos, player.getUUID(), remote)) {
            return tell(player, "denied");
        }
        var rules = VeinRules.get(level);
        var zone = rules.zone(level);
        if (zone == null || zone.source() == VeinRules.Provider.OFF || remote && !zone.allowRemote()) return tell(player, "disabled");
        var ledger = VeinLedger.get(level);
        var old = token(held);
        var previous = ledger.lookup(old);
        if (previous != null && !previous.owner().equals(player.getUUID())) return tell(player, "denied");
        Component name;
        String fallback;
        String fingerprint;
        ResourceLocation display;
        var dimension = level.dimension().location();
        boolean ie = zone.source() == VeinRules.Provider.IE;
        if (ie) {
            try {
                var site = ImmersiveVeins.query(level, pos);
                if (site == null) return tell(player, "empty");
                if (site.remaining() == 0) return tell(player, "exhausted");
                if (remote && zone.requireCore() && (hand != InteractionHand.MAIN_HAND || !site.matches(player.getOffhandItem()))) {
                    return tell(player, "bind_core");
                }
                if (site.results().stream().anyMatch(VeinRules::forbidden)) return tell(player, "denied");
                fingerprint = site.fingerprint();
                display = site.names().stream().sorted().findFirst().orElseThrow();
                name = VirtualMining.mineralName(display);
                fallback = display.getPath();
            } catch (ImmersiveVeins.Unavailable error) {
                return tell(player, "unavailable");
            }
        } else {
            var reserve = ledger.region(level, pos, rules, zone, false);
            if (reserve == null) return tell(player, "empty");
            display = reserve.layer(false) == null ? reserve.layer(true) : reserve.layer(false);
            var vein = rules.existing(zone, display);
            if (vein == null) return tell(player, "disabled");
            name = vein.displayName();
            fallback = vein.name();
            fingerprint = display.toString();
        }
        if (!remote) return tell(player, "survey", name, dimension.toString(), pos.getX(), pos.getY(), pos.getZ());
        if (old != null && !confirm(player, old, pos)) return tell(player, "confirm", name, dimension.toString(), pos.toShortString());
        if (!ie) ledger.region(level, pos, rules, zone, true);
        var token = ledger.bind(new VeinLedger.Binding(player.getUUID(), dimension, pos.immutable(), zone.source(), fingerprint,
                ie && zone.requireCore()));
        ledger.forget(old, player.getUUID());
        CustomData.update(DataComponents.CUSTOM_DATA, held, tag -> {
            var data = new CompoundTag();
            data.putUUID("token", token);
            data.putString("dimension", dimension.toString());
            data.putLong("pos", pos.asLong());
            data.putString("name", display.toString());
            data.putString("label", fallback);
            data.putBoolean("ie", ie);
            tag.put(DATA, data);
        });
        return tell(player, "bound", name, dimension.toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean confirm(ServerPlayer player, UUID token, BlockPos pos) {
        var last = CONFIRMATIONS.remove(player);
        var id = player.serverLevel().dimension().location();
        long now = player.serverLevel().getGameTime();
        if (last != null && token.equals(last.token) && id.equals(last.dimension) && now <= last.deadline
                && java.util.Objects.equals(pos, last.pos)) return true;
        CONFIRMATIONS.put(player, new Confirmation(token, id, pos == null ? null : pos.immutable(), now + 80));
        return false;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        UUID token = token(held);
        if (!remote || token == null || !player.isShiftKeyDown()) return InteractionResultHolder.pass(held);
        if (player instanceof ServerPlayer server && !server.isSpectator()) {
            if (confirm(server, token, null)) {
                VeinLedger.get(server.serverLevel()).forget(token, server.getUUID());
                CustomData.update(DataComponents.CUSTOM_DATA, held, tag -> tag.remove(DATA));
                tell(server, "cleared");
            } else {
                tell(server, "confirm_clear");
            }
        }
        return InteractionResultHolder.sidedSuccess(held, world.isClientSide);
    }

    private static boolean tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(VirtualMining.text(key, args), true);
        return key.equals("survey") || key.equals("bound");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(VirtualMining.text(remote ? "remote_hint" : "local_hint").withStyle(ChatFormatting.GRAY));
        var data = record(stack);
        if (remote && data.hasUUID("token")) {
            var id = ResourceLocation.tryParse(data.getString("name"));
            if (id != null) {
                tooltip.add(data.getBoolean("ie") ? VirtualMining.mineralName(id)
                        : VeinRules.display(id, data.getString("label")));
            }
            tooltip.add(Component.literal(data.getString("dimension") + " · " + BlockPos.of(data.getLong("pos")).toShortString())
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(VirtualMining.text("clear_hint").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
