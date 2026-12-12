package dev.mekenthalpy.client;

import cofh.core.client.gui.IGuiAccess;
import cofh.core.client.gui.element.ElementConditionalLayered;
import cofh.lib.api.control.IReconfigurable;
import cofh.lib.api.control.IRedstoneControllable;
import cofh.lib.api.control.ISecurable;
import cofh.lib.api.control.ITransferControllable;
import cofh.lib.util.helpers.BlockHelper;
import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.minecraft.core.Direction;

import static cofh.core.util.helpers.RenderHelper.textureExists;
import static cofh.thermal.core.client.ThermalTextures.*;

final class FactorySidebarControls implements IReconfigurable, IRedstoneControllable, ISecurable, ITransferControllable {
    private static final GameProfile UNOWNED = new GameProfile(new UUID(0, 0), "");
    private final RedstoneFactoryMenu menu;
    private final IntConsumer send;

    FactorySidebarControls(RedstoneFactoryMenu menu, IntConsumer send) {
        this.menu = menu;
        this.send = send;
    }

    @Override public Direction getFacing() { return menu.facing(); }
    @Override public boolean isReconfigurable() { return true; }
    @Override public boolean isControllable() { return true; }
    @Override public boolean hasTransferIn() { return true; }
    @Override public boolean hasTransferOut() { return true; }
    @Override public boolean getTransferIn() { return (menu.controls() & (1 << 18)) != 0; }
    @Override public boolean getTransferOut() { return (menu.controls() & (1 << 19)) != 0; }
    @Override public int getPower() { return (menu.controls() >>> 24) & 15; }
    @Override public int getThreshold() { return 0; }
    @Override public void setPower(int power) { }
    @Override public ControlMode getMode() { return ControlMode.values()[menu.controls() >>> 20 & 3]; }
    @Override public AccessMode getAccess() { return AccessMode.values()[menu.controls() >>> 22 & 3]; }
    @Override public boolean setOwner(GameProfile profile) { return false; }
    @Override public GameProfile getOwner() { return menu.owner() == null ? UNOWNED : menu.owner(); }

    @Override
    public void setControl(boolean pull, boolean push) {
        send.accept(FactoryControls.TRANSFER_BUTTON + (pull ? 1 : 0) + (push ? 2 : 0));
    }

    @Override
    public void setControl(int threshold, ControlMode mode) {
        send.accept(FactoryControls.REDSTONE_BUTTON + mode.ordinal());
    }

    @Override
    public void setAccess(AccessMode access) {
        send.accept(FactoryControls.SECURITY_BUTTON + access.ordinal());
    }

    @Override
    public SideConfig getSideConfig(Direction side) {
        int mode = FactoryControls.side(menu.controls(), side, getFacing());
        return mode < FactoryControls.SIDE_MODES ? SideConfig.values()[mode] : SideConfig.SIDE_NONE;
    }

    @Override
    public boolean prevSideConfig(Direction side) {
        return setSideConfig(side, getSideConfig(side).prev());
    }

    @Override
    public boolean nextSideConfig(Direction side) {
        return setSideConfig(side, getSideConfig(side).next());
    }

    @Override
    public boolean setSideConfig(Direction side, SideConfig config) {
        int index = FactoryControls.relativeSide(side, getFacing());
        send.accept(FactoryControls.SIDE_BUTTON + FactoryControls.SIDE_MODES * index + config.ordinal());
        return true;
    }

    @Override
    public boolean clearAllSides() {
        send.accept(FactoryControls.CLEAR_SIDES_BUTTON);
        return true;
    }

    @Override
    public boolean hasInputSide() {
        for (var side : Direction.values()) {
            if (getSideConfig(side).isInput()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasOutputSide() {
        for (var side : Direction.values()) {
            if (getSideConfig(side).isOutput()) {
                return true;
            }
        }
        return false;
    }

    ElementConditionalLayered[] sideIcons(IGuiAccess gui, String machine) {
        var facing = getFacing();
        return new ElementConditionalLayered[]{
                sideIcon(gui, Direction.UP, machine, "_top", "top"),
                sideIcon(gui, BlockHelper.left(facing), machine, "_side", "side"),
                sideIcon(gui, facing, machine, "", "side"),
                sideIcon(gui, BlockHelper.right(facing), machine, "_side", "side"),
                sideIcon(gui, Direction.DOWN, machine, "_bottom", "bottom"),
                sideIcon(gui, facing.getOpposite(), machine, "_side", "side")
        };
    }

    private ElementConditionalLayered sideIcon(IGuiAccess gui, Direction direction, String machine, String suffix, String fallback) {
        String sprite = "thermal:block/machines/machine_" + machine + suffix;
        return (ElementConditionalLayered) new ElementConditionalLayered(gui)
                .addSprite(textureExists(sprite) ? sprite : "thermal:block/machines/machine_" + fallback, () -> true)
                .addSprite(MACHINE_CONFIG_INPUT, () -> getSideConfig(direction) == SideConfig.SIDE_INPUT)
                .addSprite(MACHINE_CONFIG_OUTPUT, () -> getSideConfig(direction) == SideConfig.SIDE_OUTPUT)
                .addSprite(MACHINE_CONFIG_BOTH, () -> getSideConfig(direction) == SideConfig.SIDE_BOTH)
                .addSprite(MACHINE_CONFIG_ACCESSIBLE, () -> getSideConfig(direction) == SideConfig.SIDE_ACCESSIBLE)
                .setSize(16, 16);
    }
}
