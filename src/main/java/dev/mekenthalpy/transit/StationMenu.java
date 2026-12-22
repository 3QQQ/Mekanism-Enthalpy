package dev.mekenthalpy.transit;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The quoted destination and price are checked again on the server when boarding. */
public final class StationMenu extends AbstractContainerMenu {
    public record Quote(String label, int ticks, int fare) {}
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Enthalpy.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<StationMenu>> TYPE = MENUS.register("viaduct_navigation",
          () -> IMenuTypeExtension.create((id, inv, data) -> {
              int size = data.readVarInt();
              if (size < 0 || size > 2048) throw new IllegalArgumentException("Invalid destination count");
              var quotes = new ArrayList<Quote>(size);
              for (int i = 0; i < size; i++) quotes.add(new Quote(data.readUtf(96), data.readVarInt(), data.readVarInt()));
              return new StationMenu(id, null, null, null, List.of(), List.copyOf(quotes));
          }));
    public static final int CANCEL = 2049;
    private final DataSlot tripState = DataSlot.standalone();
    private final ServerPlayer viewer;
    private final TransitTile tile;
    private final PassengerRoutes routes;
    private final List<PassengerRoutes.Destination> destinations;
    private final List<Quote> quotes;

    private StationMenu(int id, ServerPlayer viewer, TransitTile tile, PassengerRoutes routes,
          List<PassengerRoutes.Destination> destinations, List<Quote> quotes) {
        super(TYPE.get(), id);
        this.viewer = viewer;
        this.tile = tile;
        this.routes = routes;
        this.destinations = destinations;
        this.quotes = quotes;
        if (viewer != null) tripState.set(routes.tripState(viewer));
        addDataSlot(tripState);
    }

    static void register(IEventBus bus) { MENUS.register(bus); }

    static void open(ServerPlayer player, TransitTile tile, PassengerRoutes routes, ServerLevel level) {
        var destinations = routes.destinations(level, tile);
        var quotes = destinations.stream().map(d -> new Quote(d.label(), d.time(), d.fare())).toList();
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
              new StationMenu(id, player, tile, routes, destinations, quotes), tile.getBlockState().getBlock().getName()), buffer -> {
            buffer.writeVarInt(quotes.size());
            for (var quote : quotes) {
                buffer.writeUtf(quote.label(), 96);
                buffer.writeVarInt(quote.ticks());
                buffer.writeVarInt(quote.fare());
            }
        });
    }

    public boolean busy() { return tripState.get() != 0; }
    public boolean canCancel() { return tripState.get() == 2; }

    @Override
    public void broadcastChanges() {
        if (viewer != null) tripState.set(routes.tripState(viewer));
        super.broadcastChanges();
    }

    public List<Quote> quotes() { return quotes; }

    @Override
    public boolean stillValid(Player player) {
        return tile == null || !tile.isRemoved() && player instanceof ServerPlayer server
              && tile.getLevel() instanceof ServerLevel level && routes.available(level, tile, server);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || tile == null || !stillValid(player)
              || !(tile.getLevel() instanceof ServerLevel level)) return false;
        if (button == CANCEL) {
            if (routes.cancel(server)) server.closeContainer();
            return true;
        }
        if (button < 0 || button >= destinations.size()) return false;
        if (routes.begin(level, tile, server, destinations.get(button))) server.closeContainer();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
