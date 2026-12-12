package dev.mekenthalpy.tests;

import cofh.core.client.gui.ContainerScreenCoFH;
import cofh.core.client.gui.element.panel.AugmentPanel;
import cofh.core.client.gui.element.panel.PanelBase;
import com.mojang.logging.LogUtils;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.client.MekUpgradePage;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import dev.mekenthalpy.menu.ThermalUpgradeMenu.State;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Upgrade;
import mekanism.client.gui.element.scroll.GuiUpgradeScrollList;
import mekanism.client.gui.element.slot.GuiVirtualSlot;
import mekanism.client.gui.element.window.GuiUpgradeWindow;
import mekanism.common.registries.MekanismItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Runs only in the copied GameTest world created by runPhase7ClientCheck. */
@Mod.EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class NativeUpgradeClientCheck {
    private static final String FIXTURE = System.getProperty("mekenthalpy.upgradeFixture");
    private static final BlockPos POS = new BlockPos(9, 261, 10);
    private static List<String> devices;
    private static int device;
    private static int ticks;
    private static int age;
    private static Stage stage = Stage.PREPARE;

    private enum Stage {
        PREPARE, OPEN, PICK_UP, INSERT, INSTALLING, SELECT, REMOVE, TAKE, STORE, CLOSE, REOPEN, REMOVE_ALL, VERIFY_RETURN, FINISH
    }

    private static List<String> devicesToCheck() {
        if (!Boolean.getBoolean("mekenthalpy.allUpgradeWindows")) {
            return List.of("thermal:machine_furnace", "mekenthalpy:basic_redstone_factory",
                    "thermal:machine_smelter", "mekenthalpy:ultimate_induction_factory");
        }
        var all = new ArrayList<String>();
        ProcessorCoverageGameTest.THERMAL_PROCESSORS.forEach(name -> all.add("thermal:machine_" + name));
        for (var variant : Variant.values()) {
            all.add(ForgeRegistries.BLOCKS.getKey(variant.block()).toString());
        }
        return List.copyOf(all);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) throws ReflectiveOperationException {
        if (FIXTURE == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        var client = Minecraft.getInstance();
        var server = client.getSingleplayerServer();
        if (server == null || client.level == null || client.player == null || client.gameMode == null) {
            return;
        }
        if (devices == null) {
            devices = devicesToCheck();
        }
        if (device >= devices.size()) {
            return;
        }
        if (++ticks > 500) {
            throw new AssertionError("Upgrade window timed out on " + devices.get(device) + " at " + stage);
        }
        if (stage == Stage.PREPARE) {
            require(server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals(FIXTURE),
                    "Expected the isolated upgrade fixture");
            client.options.pauseOnLostFocus = false;
            server.execute(() -> prepare(client));
            advance(Stage.OPEN);
        } else if (client.screen == null && ticks % 12 == 0 && client.level.getBlockState(POS).is(block())) {
            var hit = new BlockHitResult(Vec3.atCenterOf(POS).add(0, .5, 0), Direction.UP, POS, false);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
        } else if (client.screen instanceof ContainerScreenCoFH<?> screen && ++age >= 6) {
            var menu = (ThermalUpgradeMenu) screen.getMenu();
            exercise(client, screen, menu.thermalUpgrades());
        }
    }

    private static void prepare(Minecraft client) {
        var server = client.getSingleplayerServer();
        var player = server.getPlayerList().getPlayers().get(0);
        var commands = server.getCommands();
        var sender = server.createCommandSourceStack();
        commands.performPrefixedCommand(sender, "difficulty peaceful");
        commands.performPrefixedCommand(sender, "fill 5 260 6 13 260 15 minecraft:stone");
        commands.performPrefixedCommand(sender, "tp @a 9.5 261 12.5 180 30");
        var world = server.overworld();
        world.setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
        world.setBlockAndUpdate(POS, block().defaultBlockState());
        if (world.getBlockEntity(POS) instanceof RedstoneFactoryTile factory) {
            factory.assignOwner(player.getGameProfile());
        }
        player.getInventory().selected = 0;
        player.getInventory().setItem(1, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
    }

    private static void exercise(Minecraft client, ContainerScreenCoFH<?> screen, State state) throws ReflectiveOperationException {
        if (stage == Stage.OPEN || stage == Stage.REOPEN) {
            require(!state.open(), "The closed tab must not act on the inventory");
            var field = ContainerScreenCoFH.class.getDeclaredField("panels");
            field.setAccessible(true);
            var panels = (List<?>) field.get(screen);
            require(panels.stream().anyMatch(AugmentPanel.class::isInstance), "Missing native CoFH augment panel");
            var tab = panels.stream().filter(MekUpgradePage.Tab.class::isInstance).map(PanelBase.class::cast).findFirst().orElseThrow();
            var bounds = tab.getBoundsOnScreen();
            click(screen, bounds.getX() + 8, bounds.getY() + 8);
            advance(stage == Stage.OPEN ? Stage.PICK_UP : Stage.REMOVE_ALL);
            return;
        }
        if (stage == Stage.FINISH) {
            require(!state.open(), "Escape closes just the upgrade page");
            LogUtils.getLogger().info("MKE_NATIVE_WINDOW_OK {} slots={}", devices.get(device), state.supported());
            client.player.closeContainer();
            if (++device == devices.size()) {
                LogUtils.getLogger().info("MKE_CLIENT_PROFILE_OK devices={}", device);
                client.stop();
            } else {
                ticks = 0;
                advance(Stage.PREPARE);
            }
            return;
        }
        var window = (GuiUpgradeWindow) state.input().getLinkedWindow();
        require(window != null && window == state.output().getLinkedWindow()
                        && window.children().stream().filter(GuiVirtualSlot.class::isInstance).count() == 2,
                "The original window must handle both slots");
        var list = window.children().stream().filter(GuiUpgradeScrollList.class::isInstance)
                .map(GuiUpgradeScrollList.class::cast).findFirst().orElseThrow();
        var menu = screen.getMenu();
        var hotbar = menu.slots.stream().filter(slot -> slot.container == client.player.getInventory() && slot.getSlotIndex() == 1)
                .findFirst().orElseThrow();
        int x = window.getX();
        int y = window.getY();
        switch (stage) {
            case PICK_UP -> {
                if (hotbar.getItem().getCount() == 8) {
                    click(screen, screen.getGuiLeft() + hotbar.x + 8, screen.getGuiTop() + hotbar.y + 8);
                    advance(Stage.INSERT);
                }
            }
            case INSERT -> {
                if (menu.getCarried().is(MekanismItems.SPEED_UPGRADE.get())) {
                    click(screen, x + 142, y + 26);
                    advance(Stage.INSTALLING);
                }
            }
            case INSTALLING -> {
                if (state.progress() > 0 && state.input().hasItem()) advance(Stage.SELECT);
            }
            case SELECT -> {
                if (state.installed(0) == 8) {
                    require(!state.input().hasItem() && menu.getCarried().isEmpty(), "Install exactly eight upgrades");
                    click(screen, x + 22, y + 25);
                    advance(Stage.REMOVE);
                }
            }
            case REMOVE -> {
                require(list.getSelection() == Upgrade.SPEED, "Select the installed entry in the original list");
                click(screen, x + 100, y + 60);
                advance(Stage.TAKE);
            }
            case TAKE -> {
                if (state.installed(0) == 7 && state.output().getItem().getCount() == 1) {
                    click(screen, x + 142, y + 81);
                    advance(Stage.STORE);
                }
            }
            case STORE -> {
                if (menu.getCarried().is(MekanismItems.SPEED_UPGRADE.get())) {
                    click(screen, screen.getGuiLeft() + hotbar.x + 8, screen.getGuiTop() + hotbar.y + 8);
                    advance(Stage.CLOSE);
                }
            }
            case CLOSE -> {
                if (menu.getCarried().isEmpty()) {
                    click(screen, x + 10, y + 10);
                    advance(Stage.REOPEN);
                }
            }
            case REMOVE_ALL -> {
                require(!list.hasSelection() && state.installed(0) == 7, "Restore counts on reopen");
                ((ThermalUpgradeMenu.Window) window.gui()).uninstall(Upgrade.SPEED, true);
                advance(Stage.VERIFY_RETURN);
            }
            case VERIFY_RETURN -> {
                if (state.installed(0) == 0 && state.output().getItem().getCount() == 7) {
                    screen.keyPressed(256, 0, 0);
                    advance(Stage.FINISH);
                }
            }
            default -> throw new IllegalStateException("Unexpected page state " + stage);
        }
    }

    private static net.minecraft.world.level.block.Block block() {
        return ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse(devices.get(device)));
    }

    private static void click(ContainerScreenCoFH<?> screen, int x, int y) {
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    private static void advance(Stage next) {
        stage = next;
        age = 0;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
