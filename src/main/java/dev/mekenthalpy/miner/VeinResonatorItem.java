package dev.mekenthalpy.miner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import mekanism.api.radial.RadialData;
import mekanism.api.radial.mode.IRadialMode;
import mekanism.common.lib.radial.IGenericRadialModeItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class VeinResonatorItem extends Item implements IGenericRadialModeItem {
    public static final int LOCAL_RADIUS = 16;
    private static final String PREFERENCE = "mekenthalpy:vein_source";
    private static final String DATA = "mekenthalpy:vein";
    private static final String SAVED = "mekenthalpy:vein_bookmarks";
    private static final Map<ServerPlayer, Confirmation> CONFIRMATIONS = new WeakHashMap<>();
    private final boolean remote;

    private record Confirmation(UUID token, ResourceLocation dimension, BlockPos pos, ResourceLocation provider, long deadline) {}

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

    private static CompoundTag saved(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(SAVED);
    }

    public static boolean hasBindings(ItemStack stack) {
        return token(stack) != null || !saved(stack).isEmpty();
    }

    private static List<ResourceLocation> sources(ItemStack stack, List<ResourceLocation> available) {
        // Keep remote destinations selectable when standing in a dimension that cannot survey that source.
        var choices = new ArrayList<>(available);
        var active = record(stack);
        if (active.hasUUID("token") && !choices.contains(boundSource(active))) choices.add(boundSource(active));
        var other = saved(stack);
        for (var key : other.getAllKeys().stream().sorted().toList()) {
            var id = ResourceLocation.tryParse(key);
            if (id != null && other.getCompound(key).hasUUID("token") && !choices.contains(id)) choices.add(id);
        }
        return choices;
    }

    private boolean ownsBookmarks(ItemStack stack, VeinLedger ledger, UUID owner) {
        var other = saved(stack);
        for (String key : other.getAllKeys()) {
            var entry = other.getCompound(key);
            if (!entry.hasUUID("token")) return false;
            var link = ledger.lookup(entry.getUUID("token"));
            if (link != null && (!owner.equals(link.owner()) || link.remote() != remote || !link.provider().toString().equals(key))) return false;
        }
        return true;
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
        return survey(player, hand, pos, player.getItemInHand(hand), false);
    }

    // The server chooses the column from a recent scan. Never accept coordinates from a client packet.
    boolean recordFromMap(ServerPlayer player, InteractionHand hand, BlockPos pos, ResourceLocation source) {
        var held = player.getItemInHand(hand);
        if (!remote || !held.is(this) || held.getCount() != 1) return false;
        var copy = held.copy();
        preference(copy, source);
        if (!survey(player, hand, pos, copy, true)) return false;
        player.setItemInHand(hand, copy);
        return true;
    }

    private boolean survey(ServerPlayer player, InteractionHand hand, BlockPos pos, ItemStack held, boolean fromMap) {
        var level = player.serverLevel();
        if (!held.is(this) || player.isSpectator()
                || !fromMap && (!level.hasChunkAt(pos) || !player.canInteractWithBlock(pos, 0) || level.isEmptyBlock(pos))
                || !VirtualMining.allowed(level, pos, player.getUUID(), remote)) {
            return tell(player, "denied");
        }
        var rules = VeinRules.get(level);
        var zone = rules.zone(level);
        if (zone == null || remote && !zone.allowRemote()) return tell(player, "disabled");
        var ledger = VeinLedger.get(level);
        var old = token(held);
        var previous = ledger.lookup(old);
        if (!ownsBookmarks(held, ledger, player.getUUID())
                || previous != null && (!previous.owner().equals(player.getUUID()) || previous.remote() != remote)) return tell(player, "denied");
        Component name;
        String fallback;
        String fingerprint;
        ResourceLocation display;
        var dimension = level.dimension().location();
        var choices = VeinSources.available(level, zone);
        var preference = selectedSource(held);
        if (choices.isEmpty()) return tell(player, "disabled");
        var provider = previous != null ? previous.provider() : preference != null ? preference : choices.getFirst();
        var title = VeinSources.title(provider);
        if (!choices.contains(provider)) return tell(player, "source_missing", title);
        boolean ie = VeinSources.IE.equals(provider);
        boolean needsCore = VeinSources.core(provider, zone);
        BlockPos extraction;
        List<MineralShare> minerals;
        if (!VeinSources.MKE.equals(provider)) {
            try {
                extraction = VeinSources.locate(level, pos, provider, zone);
                if (extraction == null) return tell(player, "empty_source", title);
                if (!VeinSources.validColumn(level, pos, extraction, provider, zone)
                        || !pos.equals(extraction) && !VirtualMining.allowed(level, extraction, player.getUUID(), remote)) {
                    return tell(player, "denied");
                }
                var site = VeinSources.lookup(provider, level, extraction);
                if (site == null) return tell(player, "empty_source", title);
                if (site.remaining() == 0) return tell(player, "exhausted");
                if (needsCore && (fromMap || hand != InteractionHand.MAIN_HAND
                        || !(site instanceof ImmersiveVeins.Site nativeSite) || !nativeSite.matches(player.getOffhandItem()))) {
                    return tell(player, "bind_core");
                }
                if (!VeinSources.allowedDrops(site)) return tell(player, "denied");
                fingerprint = site.fingerprint();
                display = site.mineralId();
                fallback = display.getPath();
                minerals = site instanceof ImmersiveVeins.Site nativeSite ? nativeSite.minerals() : List.of();
                name = minerals.size() > 1 ? MineralShare.summary(minerals) : VeinSources.deposit(provider, display, fallback);
            } catch (RuntimeException | LinkageError error) {
                VeinSources.report(provider, error);
                return tell(player, "unavailable");
            }
        } else {
            extraction = pos;
            minerals = List.of();
            var reserve = ledger.region(level, pos, rules, zone, false);
            if (reserve == null) return tell(player, "empty");
            display = reserve.layer(false) == null ? reserve.layer(true) : reserve.layer(false);
            var vein = rules.existing(zone, display);
            if (vein == null) return tell(player, "disabled");
            name = vein.displayName();
            fallback = vein.name();
            fingerprint = display.toString();
        }
        if (old != null && !confirm(player, old, pos, provider)) {
            return tell(player, "confirm", title, name, dimension.toString(), pos.toShortString());
        }
        if (held.getCount() > 1) {
            // Preserve the old stack size for blank local cards, but never stamp the same token onto a stack.
            var inventory = player.getInventory();
            int slot = inventory.getFreeSlot();
            if (slot < 0 || hasBindings(held)) return tell(player, "split_first");
            inventory.setItem(slot, held.split(held.getCount() - 1));
        }
        VeinVariation.Deposit profile = null;
        if (VeinSources.MKE.equals(provider)) {
            var reserve = ledger.region(level, pos, rules, zone, true);
            var vein = rules.existing(zone, display);
            if (reserve == null || vein == null) return tell(player, "changed");
            profile = reserve.deposit(rules, vein, true);
        } else if (VeinSources.regional(provider, zone)) ledger.rememberWidth(zone);
        var geology = profile;
        var token = ledger.bind(new VeinLedger.Binding(player.getUUID(), dimension, pos.immutable(), extraction.immutable(),
                provider, fingerprint, needsCore, remote));
        ledger.forget(old, player.getUUID());
        CustomData.update(DataComponents.CUSTOM_DATA, held, tag -> {
            var data = new CompoundTag();
            data.putUUID("token", token);
            data.putString("dimension", dimension.toString());
            data.putLong("pos", pos.asLong());
            if (!pos.equals(extraction)) data.putLong("extraction", extraction.asLong());
            data.putString("provider", provider.toString());
            data.putString("name", display.toString());
            data.putString("label", fallback);
            data.putBoolean("ie", ie);
            if (ie) MineralShare.save(data, minerals);
            if (geology != null && geology.grade() > 0) {
                data.putInt("grade", geology.grade());
                if (geology.associate() != null) data.putString("associate", geology.associate().normal().id().toString());
            }
            tag.put(DATA, data);
            tag.putString(PREFERENCE, provider.toString());
        });
        return tell(player, "bound", title, name, dimension.toString(), pos.toShortString());
    }

    static boolean awaitingConfirmation(ServerPlayer player, ItemStack card, ResourceLocation source, BlockPos pos) {
        var request = CONFIRMATIONS.get(player);
        if (request == null || !source.equals(request.provider) || !pos.equals(request.pos)
                || !request.dimension.equals(player.serverLevel().dimension().location())
                || request.deadline < player.serverLevel().getGameTime()) return false;
        var selected = card.copy();
        preference(selected, source);
        return request.token.equals(token(selected));
    }

    private static boolean confirm(ServerPlayer player, UUID token, @Nullable BlockPos pos, @Nullable ResourceLocation provider) {
        var last = CONFIRMATIONS.remove(player);
        var id = player.serverLevel().dimension().location();
        long now = player.serverLevel().getGameTime();
        if (last != null && token.equals(last.token) && id.equals(last.dimension) && now <= last.deadline
                && java.util.Objects.equals(pos, last.pos) && java.util.Objects.equals(provider, last.provider)) return true;
        CONFIRMATIONS.put(player, new Confirmation(token, id, pos == null ? null : pos.immutable(), provider, now + 80));
        return false;
    }

    /** The active entry retains the legacy shape. Only inactive sources live in the bookmarks map. */
    public static void preference(ItemStack stack, ResourceLocation source) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            var active = tag.getCompound(DATA);
            var other = tag.getCompound(SAVED);
            if (active.hasUUID("token") && !source.equals(boundSource(active))) {
                other.put(boundSource(active).toString(), active);
                tag.remove(DATA);
            }
            var selected = other.getCompound(source.toString());
            if (selected.hasUUID("token") && source.equals(boundSource(selected))) {
                tag.put(DATA, selected);
                other.remove(source.toString());
            }
            if (other.isEmpty()) tag.remove(SAVED);
            else tag.put(SAVED, other);
            tag.putString(PREFERENCE, source.toString());
        });
    }

    @Nullable
    static ResourceLocation preferred(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.contains(PREFERENCE) ? ResourceLocation.tryParse(data.getString(PREFERENCE)) : null;
    }

    @Override
    public RadialData<?> getRadialData(ItemStack stack) {
        return VeinWheel.forCard(sources(stack, List.of()));
    }

    @Nullable
    private static ResourceLocation selectedSource(ItemStack stack) {
        // On older cards the preference meant "next survey". Do not redirect an existing link on upgrade.
        var data = record(stack);
        return data.hasUUID("token") ? boundSource(data) : preferred(stack);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <M extends IRadialMode> M getMode(ItemStack stack, RadialData<M> radialData) {
        return radialData instanceof VeinWheel wheel ? (M) wheel.selected(selectedSource(stack)) : null;
    }

    @Override
    public <M extends IRadialMode> void setMode(ItemStack stack, Player player, RadialData<M> radialData, M mode) {
        if (!(radialData instanceof VeinWheel) || !(mode instanceof VeinWheel.Option choice)
                || !(player instanceof ServerPlayer server) || server.isSpectator()) return;
        var level = server.serverLevel();
        var zone = VeinRules.get(level).zone(level);
        if (sources(stack, zone == null ? List.of() : VeinSources.available(level, zone)).contains(choice.id())) {
            select(server, stack, choice.id());
        }
    }

    @Override
    public void changeMode(Player player, ItemStack stack, int shift, DisplayChange displayChange) {
        if (!(player instanceof ServerPlayer server) || server.isSpectator() || shift == 0) return;
        var level = server.serverLevel();
        var zone = VeinRules.get(level).zone(level);
        var choices = sources(stack, zone == null ? List.of() : VeinSources.available(level, zone));
        if (choices.isEmpty()) return;
        var current = selectedSource(stack);
        int index = current == null ? 0 : choices.indexOf(current);
        int next = index < 0 ? 0 : Math.floorMod((long) index + shift, choices.size());
        if (index != next) select(server, stack, choices.get(next));
    }

    @Override
    public Component getScrollTextComponent(ItemStack stack) {
        var source = selectedSource(stack);
        if (source != null) return VirtualMining.text(token(stack) == null ? "source" : "fixed_source", VeinSources.title(source));
        var mode = VeinWheel.INSTANCE.selected(null);
        return mode == null ? VirtualMining.text("disabled") : VirtualMining.text("source", mode.sliceName());
    }

    private static void select(ServerPlayer player, ItemStack stack, ResourceLocation source) {
        preference(stack, source);
        CONFIRMATIONS.remove(player);
        if (token(stack) != null) tell(player, "active_binding", VeinSources.title(source));
        else if (hasBindings(stack)) tell(player, "source_unbound", VeinSources.title(source));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        UUID token = token(held);
        if (!player.isShiftKeyDown() || token == null) return InteractionResultHolder.pass(held);
        if (player instanceof ServerPlayer server && !server.isSpectator()) {
            var ledger = VeinLedger.get(server.serverLevel());
            var binding = ledger.lookup(token);
            if (binding != null && !binding.owner().equals(server.getUUID())) {
                tell(server, "denied");
            } else if (confirm(server, token, null, null)) {
                ledger.forget(token, server.getUUID());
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
        return key.equals("bound");
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity carrier, int slot, boolean selected) {
        if (!(carrier instanceof ServerPlayer player) || level.getGameTime() % 20 != 0) return;
        var data = record(stack);
        if (!data.getBoolean("ie") || data.contains("minerals") || !data.hasUUID("token")) return;
        var binding = VeinLedger.get(player.serverLevel()).lookup(data.getUUID("token"));
        if (binding == null || !player.getUUID().equals(binding.owner()) || binding.remote() != remote
                || !VeinSources.IE.equals(binding.provider())) return;
        var target = player.serverLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension()));
        if (target == null) return;
        var zone = VeinRules.get(target).zone(target);
        if (zone == null || remote && (!zone.allowRemote() || level != target && !zone.allowCrossDimension())
                || !VeinSources.available(target, zone).contains(VeinSources.IE)
                || !VirtualMining.allowed(target, binding.pos(), player.getUUID(), remote)
                || !binding.pos().equals(binding.extraction()) && !VirtualMining.allowed(target, binding.extraction(), player.getUUID(), remote)) return;
        try {
            var site = ImmersiveVeins.query(target, binding.extraction());
            if (site == null || !binding.fingerprint().equals(site.fingerprint())) return;
            data.putString("provider", binding.provider().toString());
            MineralShare.save(data, site.minerals());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(DATA, data));
        } catch (ImmersiveVeins.Unavailable error) {
            VeinSources.report(VeinSources.IE, error);
        }
    }

    private static ResourceLocation boundSource(CompoundTag data) {
        // An absent NBT string parses as the syntactically valid but wrong resource location "minecraft:".
        var source = data.contains("provider") ? ResourceLocation.tryParse(data.getString("provider")) : null;
        if (source != null && !source.getPath().isEmpty()) return source;
        return data.getBoolean("ie") ? VeinSources.IE : VeinSources.MKE;
    }

    public static void bindingDetails(ItemStack stack, List<Component> tooltip) {
        bindingDetails(stack, tooltip, List.of());
    }

    public static void bindingDetails(ItemStack stack, List<Component> tooltip, List<MineralShare> current) {
        var data = record(stack);
        if (!data.hasUUID("token")) {
            var selected = preferred(stack);
            if (selected != null && hasBindings(stack)) {
                tooltip.add(VirtualMining.text("source_unbound", VeinSources.title(selected)).withStyle(ChatFormatting.YELLOW));
                otherBindings(stack, tooltip);
            }
            return;
        }
        var source = boundSource(data);
        tooltip.add(VirtualMining.text("fixed_source", VeinSources.title(source)).withStyle(ChatFormatting.GOLD));
        var id = ResourceLocation.tryParse(data.getString("name"));
        var minerals = !current.isEmpty() && source.equals(VeinSources.IE) ? current : MineralShare.read(data);
        if (minerals.size() > 1) {
            tooltip.add(VirtualMining.text("mixed").withStyle(ChatFormatting.GRAY));
            MineralShare.describe(tooltip, minerals, false);
        } else if (id != null) {
            tooltip.add(VeinSources.deposit(source, id, data.getString("label")));
        }
        if (data.getInt("grade") > 0 && source.equals(VeinSources.MKE)) {
            tooltip.add(VirtualMining.text("grade", data.getInt("grade")).withStyle(ChatFormatting.GOLD));
            if (data.contains("associate")) {
                var ore = ResourceLocation.tryParse(data.getString("associate"));
                if (ore != null) net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(ore)
                        .ifPresent(item -> tooltip.add(VirtualMining.text("companion", item.getDescription())));
            }
        }
        tooltip.add(VeinSources.location(data.getString("dimension"), BlockPos.of(data.getLong("pos")).toShortString())
                .withStyle(ChatFormatting.AQUA));
        otherBindings(stack, tooltip);
    }

    private static void otherBindings(ItemStack stack, List<Component> tooltip) {
        var other = saved(stack);
        for (var key : other.getAllKeys().stream().sorted().toList()) {
            var entry = other.getCompound(key);
            if (!entry.hasUUID("token")) continue;
            tooltip.add(VirtualMining.text("saved_source", VeinSources.title(boundSource(entry)),
                    VeinSources.location(entry.getString("dimension"), BlockPos.of(entry.getLong("pos")).toShortString()))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var data = record(stack);
        var next = preferred(stack);
        boolean bound = data.hasUUID("token");
        if (!bound && !hasBindings(stack)) {
            tooltip.add(VirtualMining.text(remote ? "remote_hint" : "local_hint").withStyle(ChatFormatting.GRAY));
            if (next == null && !VeinWheel.INSTANCE.getModes().isEmpty()) next = VeinWheel.INSTANCE.getModes().getFirst().id();
            tooltip.add(VirtualMining.text("source", next == null ? VirtualMining.text("dimension_default")
                    : VeinSources.title(next)).withStyle(ChatFormatting.AQUA));
        } else {
            bindingDetails(stack, tooltip);
        }
        if (!remote) tooltip.add(VirtualMining.text("local_range", LOCAL_RADIUS).withStyle(ChatFormatting.GRAY));
        if (bound) {
            tooltip.add(VirtualMining.text("clear_hint").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
