package dev.mekenthalpy.transit;

import dev.mekenthalpy.machine.PlayerCharging;
import dev.mekenthalpy.transit.Transit.Device;
import java.util.Set;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TransitTile extends BlockEntity implements IStrictEnergyHandler {
    private static final java.util.Map<Entity, Long> LAST_CONTACT = new java.util.WeakHashMap<>();
    private static final int[] SHIFT_DISTANCE = {4, 8, 12};
    private final BasicEnergyContainer energy = BasicEnergyContainer.input(256000, this::setChanged);
    final Device device;
    private final PassengerRoutes routes;
    private UUID owner;
    private UUID identity = UUID.randomUUID();
    private CompoundTag destination;
    private int mode;
    private String name = "";
    private long pulseEnd;
    private int relayStrength;
    private long relayUntil;
    private long lastChargeTick = Long.MIN_VALUE;
    private long chargeBudget;

    TransitTile(BlockPos pos, BlockState state) {
        super(Transit.TILE.get(), pos, state);
        device = ((TransitBlock) state.getBlock()).device;
        routes = device == Device.STATION ? new PassengerRoutes() : null;
    }

    void initialize(Player player, ItemStack stack) {
        owner = player.getUUID();
        name = stack.getOrDefault(DataComponents.CUSTOM_NAME, Component.empty()).getString(40);
        setChanged();
    }

    boolean canConfigure(ServerPlayer player) {
        return owner != null && owner.equals(player.getUUID()) && player.mayBuild() && !player.isSpectator()
              && player.level() == level && level.mayInteract(player, worldPosition);
    }

    UUID identity() { return identity; }
    boolean sameOwner(TransitTile tile) { return owner != null && owner.equals(tile.owner); }

    CompoundTag address() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", identity);
        tag.putString("dimension", level.dimension().location().toString());
        tag.putLong("pos", worldPosition.asLong());
        return tag;
    }

    static String location(CompoundTag address) {
        return address.getString("dimension") + " " + BlockPos.of(address.getLong("pos")).toShortString();
    }

    String location() { return location(address()); }
    String label() { return name.isBlank() ? worldPosition.toShortString() : name + " " + worldPosition.toShortString(); }

    private TransitTile resolve(CompoundTag tag) {
        if (tag == null || !tag.hasUUID("id") || !(level instanceof ServerLevel here)) return null;
        var dim = ResourceLocation.tryParse(tag.getString("dimension"));
        if (dim == null) return null;
        var there = here.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        var pos = BlockPos.of(tag.getLong("pos"));
        if (there == null || !there.isLoaded(pos) || !there.getWorldBorder().isWithinBounds(pos)
              || !(there.getBlockEntity(pos) instanceof TransitTile other) || other == this || !sameOwner(other)
              || other.device != device || !other.identity.equals(tag.getUUID("id"))) return null;
        if ((device == Device.REDSTONE || device == Device.RELAY) && here != there) return null;
        return other;
    }

    boolean bind(ServerPlayer player, CompoundTag tag) {
        if (!canConfigure(player)) return false;
        var target = resolve(tag);
        if (target == null || device == Device.RELAY && target.destination != null) return false;
        destination = tag.copy();
        setChanged();
        return true;
    }

    boolean disabled() { return device != Device.REDSTONE && device != Device.RELAY && level.hasNeighborSignal(worldPosition); }
    boolean signalling() { return pulseEnd > 0 && level != null && level.getGameTime() < pulseEnd; }
    boolean hasPower(int cost) { return energy.getEnergy() >= cost; }
    Component stored() { return EnergyDisplay.of(energy.getEnergy()).getTextComponent(); }

    public void openNavigation(ServerPlayer user) {
        if (routes == null || !(level instanceof ServerLevel server) || !routes.available(server, this, user)) return;
        StationMenu.open(user, this, routes, server);
    }

    public void use(ServerPlayer user) {
        if (!(level instanceof ServerLevel server) || user.isSpectator() || user.level() != server) return;
        if (routes != null) {
            routes.use(server, this, user);
            return;
        }
        if (user.isShiftKeyDown() && canConfigure(user)) {
            if (device == Device.TELEPORT || device == Device.REDSTONE || device == Device.RELAY) destination = null;
            if (device == Device.LAUNCH || device == Device.SHIFT || device == Device.TRACTION) mode = (mode + 1) % 3;
            setChanged();
        }
        Component detail = switch (device) {
            case LAUNCH -> Transit.text("angle_" + mode);
            case SHIFT -> Transit.text("distance", SHIFT_DISTANCE[mode]);
            case TRACTION -> Transit.text("force_" + mode);
            case TELEPORT, REDSTONE, RELAY -> destination == null ? Transit.text("unbound") :
                  canConfigure(user) ? Component.literal(location(destination)) : Transit.text("bound");
            default -> getBlockState().getBlock().getName();
        };
        user.displayClientMessage(Transit.text(disabled() ? "disabled" : "status", detail, stored()), true);
    }

    private Direction direction() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }

    public static void tick(Level world, BlockPos pos, BlockState state, TransitTile tile) {
        if (!(world instanceof ServerLevel level)) return;
        if (tile.routes != null) tile.routes.tick(level, tile);
        else if (tile.device == Device.TRACTION) tile.traction(level);
        else if (tile.device == Device.RELAY) tile.relayTick(level);
        else if (tile.pulseEnd != 0 && !tile.signalling()) {
            tile.pulseEnd = 0;
            tile.setChanged();
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }

    int relaySignal() {
        return device == Device.RELAY && destination == null ? relayStrength : 0;
    }

    private void relayTick(ServerLevel world) {
        if (destination != null) {
            setRelay(0);
            var target = resolve(destination);
            if (target == null || target.destination != null) return;
            int strength = world.getBestNeighborSignal(worldPosition);
            if (strength > 0 && hasPower(10)) {
                energy.extract(10, Action.EXECUTE, AutomationType.INTERNAL);
                target.relayUntil = world.getGameTime() + 2;
                target.setRelay(strength);
            }
        } else if (relayStrength != 0 && world.getGameTime() > relayUntil) {
            setRelay(0);
        }
    }

    private void setRelay(int signal) {
        if (relayStrength == signal) return;
        relayStrength = signal;
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    private static boolean movable(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && !entity.isShiftKeyDown()
              && !entity.isPassenger() && !entity.isVehicle() && !(entity instanceof LivingEntity living && living.isSleeping())
              && (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof AbstractMinecart);
    }

    private void traction(ServerLevel level) {
        if (!hasPower(10) || disabled()) return;
        var column = new AABB(worldPosition).expandTowards(0, 5, 0);
        for (var entity : level.getEntitiesOfClass(Entity.class, column, TransitTile::movable)) {
            if (!hasPower(10)) break;
            if (level.clip(new net.minecraft.world.level.ClipContext(worldPosition.getCenter(), entity.position(),
                  net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                  entity)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            var v = entity.getDeltaMovement();
            var facing = Vec3.atLowerCornerOf(direction().getNormal());
            if (mode == 2) {
                if (v.dot(facing) >= 0.45) continue;
                v = v.add(facing.scale(0.1));
            } else {
                if (mode == 1 && entity.getY() <= worldPosition.getY() + 0.15) continue;
                v = new Vec3(v.x, mode == 0 ? 0.36 : -0.24, v.z);
                entity.fallDistance = 0;
            }
            energy.extract(10, Action.EXECUTE, AutomationType.INTERNAL);
            entity.setDeltaMovement(v);
            entity.hurtMarked = true;
        }
    }

    public void contact(Entity entity) {
        if (!(level instanceof ServerLevel server) || entity.level() != server || !movable(entity)
              || entity.getY() < worldPosition.getY() || entity.getY() > worldPosition.getY() + 0.5
              || !entity.getBoundingBox().intersects(new AABB(worldPosition)) || disabled()) return;
        long now = server.getServer().overworld().getGameTime();
        if (device == Device.CHARGE) {
            if (entity instanceof ServerPlayer player && hasPower(1)) {
                if (lastChargeTick != now) {
                    lastChargeTick = now;
                    chargeBudget = 4000;
                }
                chargeBudget -= PlayerCharging.transfer(player, energy, chargeBudget, false);
            }
            return;
        }
        if (device == Device.TELEPORT || device == Device.SHIFT) {
            Long previous = LAST_CONTACT.put(entity, now);
            if (previous != null && now >= previous && now - previous <= 2) return;
        }
        switch (device) {
            case LAUNCH -> {
                if (!hasPower(500) || entity.getDeltaMovement().y > 0.1) return;
                var v = Vec3.atLowerCornerOf(direction().getNormal()).scale(mode == 0 ? 1.05 : mode == 1 ? 0.72 : 0);
                entity.setDeltaMovement(v.add(0, mode == 0 ? 0.45 : mode == 1 ? 0.84 : 1.08, 0));
                entity.hurtMarked = true;
                energy.extract(500, Action.EXECUTE, AutomationType.INTERNAL);
            }
            case SHIFT -> shift(server, entity);
            case TELEPORT -> {
                if (!(entity instanceof ServerPlayer player)) return;
                var target = resolve(destination);
                if (target == null || target.disabled() || !move(player, target, level == target.level ? 8000 : 32000))
                    player.displayClientMessage(Transit.text("blocked"), true);
            }
            case REDSTONE -> {
                var target = resolve(destination);
                if (target != null && !target.signalling() && hasPower(100)) {
                    energy.extract(100, Action.EXECUTE, AutomationType.INTERNAL);
                    target.pulseEnd = server.getGameTime() + 10;
                    target.setChanged();
                    server.updateNeighborsAt(target.worldPosition, target.getBlockState().getBlock());
                }
            }
            default -> {}
        }
    }

    private void shift(ServerLevel server, Entity entity) {
        var pos = worldPosition.relative(direction(), SHIFT_DISTANCE[mode]);
        if (!server.isLoaded(pos) || !server.getBlockState(pos.below()).isFaceSturdy(server, pos.below(), Direction.UP)
              || !hasPower(1000) || !clear(server, entity, pos, 0)) return;
        if (entity.teleportTo(server, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), entity.getYRot(), entity.getXRot())) {
            entity.fallDistance = 0;
            energy.extract(1000, Action.EXECUTE, AutomationType.INTERNAL);
        }
    }

    private static boolean clear(ServerLevel world, Entity passenger, BlockPos pos, double height) {
        if (!world.isLoaded(pos) || world.isOutsideBuildHeight(pos.above(2))
              || passenger instanceof Player player && !world.mayInteract(player, pos)) return false;
        Vec3 feet = Vec3.atBottomCenterOf(pos).add(0, height, 0);
        AABB box = passenger.getBoundingBox().move(feet.subtract(passenger.position()));
        if (!world.getWorldBorder().isWithinBounds(box) || !world.noCollision(passenger, box)) return false;
        return BlockPos.betweenClosedStream(box.deflate(0.001)).allMatch(cell ->
              world.isLoaded(cell) && (cell.equals(pos) && height > 0 || world.getBlockState(cell).isAir()));
    }

    boolean safeLanding(ServerPlayer player) {
        return level instanceof ServerLevel target && clear(target, player, worldPosition, device == Device.STATION ? 1 : 0.125);
    }

    boolean move(ServerPlayer player, TransitTile target, int cost) {
        if (!hasPower(cost) || !(target.level instanceof ServerLevel world) || !target.safeLanding(player)
              || player.isPassenger() || player.isVehicle() || player.isSleeping()) return false;
        var pos = target.worldPosition;
        double y = pos.getY() + (target.device == Device.STATION ? 1 : 0.125);
        energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (!player.teleportTo(world, pos.getX() + 0.5, y, pos.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot())
              || player.level() != world) {
            energy.insert(cost, Action.EXECUTE, AutomationType.INTERNAL);
            return false;
        }
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        return true;
    }

    @Override public int getEnergyContainerCount() { return 1; }
    @Override public long getEnergy(int index) { return index == 0 ? energy.getEnergy() : 0; }
    @Override public long getMaxEnergy(int index) { return index == 0 ? energy.getMaxEnergy() : 0; }
    @Override public long getNeededEnergy(int index) { return index == 0 ? energy.getNeeded() : 0; }
    @Override public void setEnergy(int index, long value) {
        if (index == 0) energy.setEnergy(Math.clamp(value, 0L, energy.getMaxEnergy()));
    }
    @Override public long insertEnergy(int index, long amount, Action action) {
        return index == 0 && !isRemoved() ? energy.insert(amount, action, AutomationType.EXTERNAL) : amount;
    }
    @Override public long extractEnergy(int index, long amount, Action action) { return 0; }

    private CompoundTag carried() {
        var data = new CompoundTag();
        data.putLong("joules", energy.getEnergy());
        data.putInt("mode", mode);
        if (!name.isEmpty()) data.putString("station_name", name);
        return data;
    }

    private void restore(CompoundTag data) {
        setEnergy(0, data.getLong("joules"));
        mode = Math.clamp(data.getInt("mode"), 0, 2);
        name = data.getString("station_name");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("transit", carried());
        tag.putUUID("station_id", identity);
        if (owner != null) tag.putUUID("owner", owner);
        if (destination != null) tag.put("destination", destination.copy());
        if (pulseEnd > 0) tag.putLong("pulse", pulseEnd);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag.getCompound("transit"));
        if (tag.hasUUID("station_id")) identity = tag.getUUID("station_id");
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        destination = tag.contains("destination") ? tag.getCompound("destination").copy() : null;
        pulseEnd = tag.getLong("pulse");
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (mode != 0 || !energy.isEmpty() || !name.isEmpty()) builder.set(Transit.STATE.get(), CustomData.of(carried()));
        if (!name.isEmpty()) builder.set(DataComponents.CUSTOM_NAME, Component.literal(name));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CustomData data = input.get(Transit.STATE.get());
        if (data != null) restore(data.copyTag());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        for (String key : new String[]{"transit", "station_id", "owner", "pulse", "destination"}) tag.remove(key);
    }
}
