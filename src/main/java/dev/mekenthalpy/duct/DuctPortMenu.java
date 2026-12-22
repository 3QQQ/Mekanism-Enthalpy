package dev.mekenthalpy.duct;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.IngressFilterMenu;
import java.util.function.IntSupplier;
import net.minecraft.core.registries.Registries;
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

public final class DuctPortMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Enthalpy.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<DuctPortMenu>> TYPE = MENUS.register("duct_port",
          () -> IMenuTypeExtension.create((id, inv, data) -> new DuctPortMenu(id, null,
                data.readVarInt(), data.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(data),
                ItemStack.OPTIONAL_STREAM_CODEC.decode(data))));
    private final DuctTile tile;
    private final int medium, kind;
    private final ItemStack module, filter;
    private final DataSlot lower, upper, mode, flags;

    private DuctPortMenu(int id, DuctTile tile, int medium, int kind, ItemStack module, ItemStack filter) {
        super(TYPE.get(), id);
        this.tile = tile;
        this.medium = medium;
        this.kind = kind;
        this.module = module.copy();
        this.filter = filter.copy();
        lower = value(() -> tile.portRate() & 65535);
        upper = value(() -> tile.portRate() >>> 16);
        mode = value(() -> tile.portMode());
        flags = value(() -> tile.portFlags());
        addDataSlot(lower);
        addDataSlot(upper);
        addDataSlot(mode);
        addDataSlot(flags);
    }

    private DataSlot value(IntSupplier getter) {
        if (tile == null) return DataSlot.standalone();
        return new DataSlot() {
            @Override public int get() { return getter.getAsInt(); }
            @Override public void set(int value) {}
        };
    }

    static void register(IEventBus bus) { MENUS.register(bus); }

    static void open(ServerPlayer player, DuctTile tile) {
        int medium = tile.medium.ordinal(), kind = tile.portKind();
        var module = tile.modulePart();
        var filter = tile.filterPart();
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
              new DuctPortMenu(id, tile, medium, kind, module, filter), tile.getBlockState().getBlock().getName()), data -> {
            data.writeVarInt(medium);
            data.writeVarInt(kind);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(data, module);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(data, filter);
        });
    }

    public ItemStack module() { return module; }
    public ItemStack filter() { return filter; }
    public int medium() { return medium; }
    public int kind() { return kind; }
    public int rate() { return (upper.get() << 16) | (lower.get() & 65535); }
    public int step() { return mode.get(); }
    public int flags() { return flags.get(); }

    @Override
    public boolean stillValid(Player player) {
        return tile == null || tile.canConfigure(player) && tile.face != null
              && ItemStack.matches(module, tile.modulePart()) && ItemStack.matches(filter, tile.filterPart());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer server) || tile == null || !stillValid(player)) return false;
        if (id == 0 && kind != 0) {
            tile.adjust();
            return true;
        }
        return id == 1 && IngressFilterMenu.openDuct(server, tile);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
