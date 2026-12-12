package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.client.MachineAugmentWindow;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import java.util.ArrayList;
import java.util.List;
import mekanism.client.gui.GuiMekanismTile;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.common.block.interfaces.IHasTileEntity;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.StorageUtils;
import mekanism.common.util.text.EnergyDisplay;
import mekanism.common.util.text.TextUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class MekComponentClientCheck {
    private static final String FIXTURE = System.getProperty("mekenthalpy.componentFixture");
    private static final BlockPos POS = new BlockPos(9, 261, 10);
    private static final List<String> STORAGE_TIERS = List.of("mekanism:basic_", "mekanism:advanced_", "mekanism:elite_", "mekanism:ultimate_",
            "mekanism_extras:absolute_", "mekanism_extras:supreme_", "mekanism_extras:cosmic_", "mekanism_extras:infinite_",
            "evolvedmekanism:overclocked_", "evolvedmekanism:quantum_", "evolvedmekanism:dense_", "evolvedmekanism:multiversal_");
    private static final List<Device> DEVICES = devices();
    private static int index;
    private static boolean checkedFilters;
    private static mekanism.api.math.FloatingLong nativeCapacity;
    private static mekanism.api.math.FloatingLong nativeCost;
    private static int ticks;
    private static int age;
    private static Stage stage = Stage.PREPARE;

    private enum Stage {
        PREPARE, FILTER_ITEM, FILTER_ITEM_OPEN, FILTER_FLUID, FILTER_FLUID_OPEN, PLACE, OPEN, SHOW_HELP, NEXT_HELP, CLOSE_HELP, PICK_PART, INSERT, INSTALLED, PICK_COIL, INSERT_COIL, REMOVE_COIL, RETURN_COIL, PICK_EFFICIENCY, INSERT_EFFICIENCY, TAKE_EFFICIENCY, RETURN_EFFICIENCY, REMOVE_PART, RETURN_PART, FINISH
    }

    private record Device(String id, int slots) {
        boolean lateTier() {
            return id.equals("mekanism:energized_smelter") || id.equals("mekanism:ultimate_smelting_factory");
        }

        MekThermalPart integral() {
            return lateTier() ? MekThermalPart.ANTIMATTER : MekThermalPart.HARDENED;
        }

        Block block() {
            var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse(id));
            require(block != null && block != Blocks.AIR, "Missing " + id);
            return block;
        }
    }

    private static List<Device> devices() {
        var all = new ArrayList<Device>();
        all.add(new Device("mekanism:energized_smelter", 2));
        all.add(new Device("mekanism:ultimate_smelting_factory", 2));
        for (String name : List.of("dimension_miner", "mini_ritual_assembler", "ritual_engine", "spirit_processor")) {
            all.add(new Device("mekanism_magic:" + name, 2));
        }
        for (String tier : List.of("basic", "advanced", "elite", "ultimate", "absolute", "supreme", "cosmic", "infinite")) {
            all.add(new Device("mekanism_magic:" + tier + "_spirit_factory", 2));
        }
        for (String tier : List.of("advanced", "elite", "ultimate", "overclocked", "quantum", "dense", "multiversal")) {
            for (String source : List.of("wind", "lunar", "solar")) {
                all.add(new Device("evolvedmekanism:" + tier + "_" + source + "_generator", 2));
            }
        }
        all.add(new Device("evolvedmekanism:basic_advanced_lunar_generator", 2));
        for (String tier : STORAGE_TIERS) {
            all.add(new Device(tier + "energy_cube", 2));
            all.add(new Device(tier + "chemical_tank", 1));
            all.add(new Device(tier + "fluid_tank", 1));
        }
        for (String machine : List.of("osmium_compressor", "purification_chamber", "chemical_injection_chamber", "metallurgic_infuser")) {
            all.add(new Device("mekanism:" + machine, 2));
        }
        for (String tier : List.of("basic", "advanced", "elite", "ultimate")) {
            for (String process : List.of("compressing", "purifying", "injecting", "infusing")) {
                all.add(new Device("mekanism:" + tier + "_" + process + "_factory", 2));
            }
        }
        all.add(new Device("mekanismgenerators:heat_generator", 2));
        all.add(new Device("mekanismgenerators:bio_generator", 2));
        if (net.minecraftforge.fml.ModList.get().isLoaded("solarpanels")) {
            for (String tier : List.of("advanced", "hybrid", "light_absorbing", "photonic", "quantum", "singular", "spectral", "ultimate_hybrid")) {
                all.add(new Device("solarpanels:" + tier + "_solar_panel", 2));
            }
        }
        return List.copyOf(all);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (FIXTURE == null || event.phase != TickEvent.Phase.END || index == DEVICES.size()) {
            return;
        }
        var client = Minecraft.getInstance();
        var server = client.getSingleplayerServer();
        if (client.player == null || client.level == null || client.gameMode == null || server == null) {
            return;
        }
        var sample = DEVICES.get(index);
        require(++ticks <= 400, "Timed out on " + sample.id + " at " + stage + " with " + client.screen);
        if (stage == Stage.PREPARE) {
            require(server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals(FIXTURE),
                    "Component checks require the isolated test fixture");
            client.options.pauseOnLostFocus = false;
            if (index == 0 && !checkedFilters) {
                checkTooltips(client);
                equipFilter(server, MekThermalPart.ITEM_FILTER);
                advance(Stage.FILTER_ITEM);
                return;
            }
            server.execute(() -> prepare(server, sample));
            advance(Stage.PLACE);
        } else if (stage == Stage.FILTER_ITEM || stage == Stage.FILTER_FLUID) {
            var type = stage == Stage.FILTER_ITEM ? MekThermalPart.ITEM_FILTER : MekThermalPart.FLUID_FILTER;
            if (MekThermalPart.forStack(client.player.getMainHandItem()) == type && client.screen == null && ++age >= 4) {
                client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
                advance(stage == Stage.FILTER_ITEM ? Stage.FILTER_ITEM_OPEN : Stage.FILTER_FLUID_OPEN);
            }
        } else if (stage == Stage.FILTER_ITEM_OPEN && client.player.containerMenu instanceof cofh.core.common.inventory.ItemFilterMenu menu
                && client.screen != null && ++age >= 4) {
            require(menu.getFilterSize() == 15 && !menu.lockedSlot.mayPickup(client.player)
                            && menu.lockedSlot.getItem().is(MekThermalPart.ITEM_FILTER.stack().getItem())
                            && ItemStack.isSameItemSameTags(menu.lockedSlot.getItem(), menu.getFilterStack()),
                    "Native item filter must lock its real stack. Size " + menu.getFilterSize() + ", held " + menu.getFilterStack()
                            + ", slot " + menu.lockedSlot.getItem());
            client.player.closeContainer();
            equipFilter(server, MekThermalPart.FLUID_FILTER);
            advance(Stage.FILTER_FLUID);
        } else if (stage == Stage.FILTER_FLUID_OPEN && client.player.containerMenu instanceof cofh.core.common.inventory.FluidFilterMenu menu
                && client.screen != null && ++age >= 4) {
            require(menu.getFilterSize() == 15 && !menu.lockedSlot.mayPickup(client.player)
                            && menu.lockedSlot.getItem().is(MekThermalPart.FLUID_FILTER.stack().getItem())
                            && ItemStack.isSameItemSameTags(menu.lockedSlot.getItem(), menu.getFilterStack()),
                    "Native fluid filter must lock its real stack. Size " + menu.getFilterSize() + ", held " + menu.getFilterStack()
                            + ", slot " + menu.lockedSlot.getItem());
            client.player.closeContainer();
            LogUtils.getLogger().info("MKE_NATIVE_FILTER_MENUS_OK");
            checkedFilters = true;
            advance(Stage.PREPARE);
        } else if (stage == Stage.PLACE) {
            if (client.player.getMainHandItem().is(sample.block().asItem()) && client.level.isEmptyBlock(POS)
                    && client.level.getBlockState(POS.below()).is(Blocks.STONE) && client.player.distanceToSqr(Vec3.atCenterOf(POS)) < 20) {
                var hit = new BlockHitResult(Vec3.atCenterOf(POS.below()).add(0, .5, 0), Direction.UP, POS.below(), false);
                client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
                advance(Stage.OPEN);
            }
        } else if (stage == Stage.OPEN && client.screen == null && ticks % 12 == 0 && client.player.getMainHandItem().isEmpty()
                && client.level.getBlockState(POS).is(sample.block())) {
            var hit = new BlockHitResult(Vec3.atCenterOf(POS).add(0, .5, 0), Direction.UP, POS, false);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
        } else if (client.screen instanceof GuiMekanismTile<?, ?> screen
                && screen.getMenu().getTileEntity().getBlockState().is(sample.block()) && ++age >= 6) {
            exercise(client, screen, sample);
        }
    }

    private static void equipFilter(MinecraftServer server, MekThermalPart type) {
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().get(0);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, type.stack());
        });
    }

    private static void prepare(MinecraftServer server, Device sample) {
        var player = server.getPlayerList().getPlayers().get(0);
        var commands = server.getCommands();
        var sender = server.createCommandSourceStack();
        commands.performPrefixedCommand(sender, "difficulty peaceful");
        commands.performPrefixedCommand(sender, "fill 5 260 6 13 260 15 minecraft:stone");
        commands.performPrefixedCommand(sender, "tp @a 9.5 261 12.5 180 30");
        var level = server.overworld();
        level.setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(sample.block()));
        player.getInventory().setItem(1, sample.integral().stack());
        player.getInventory().setItem(3, MekThermalPart.EFFICIENCY.stack());
        player.getInventory().setItem(2, MekThermalPart.STORAGE_COIL.stack());
    }

    private static void exercise(Minecraft client, GuiMekanismTile<?, ?> screen, Device sample) {
        var menu = screen.getMenu();
        var parts = MachineParts.get(menu.getTileEntity());
        require(parts != null && parts.slots() == (sample.lateTier() && parts.componentTier() > 0 ? 6
                        : parts.componentTier() > 0 && (sample.id.endsWith("fluid_tank") || sample.id.endsWith("chemical_tank")) ? 2 : sample.slots),
                "Wrong component slots for " + sample.id);
        if (stage == Stage.OPEN) {
            var tab = screen.children().stream().filter(GuiElement.class::isInstance).map(GuiElement.class::cast)
                    .filter(widget -> widget.getMessage().getString().equals(MachineAugmentWindow.TITLE.getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing component tab on " + sample.id));
            click(screen, tab.getRelativeX() + tab.getWidth() / 2, tab.getRelativeY() + tab.getHeight() / 2, sample.lateTier() ? Stage.SHOW_HELP : Stage.PICK_PART);
            return;
        }
        var window = screen.getWindows().stream().filter(MachineAugmentWindow.class::isInstance)
                .map(MachineAugmentWindow.class::cast).findFirst().orElseThrow();
        var sockets = window.children().stream().filter(GuiSlot.class::isInstance).map(GuiSlot.class::cast).filter(slot -> slot.visible).toList();
        if (stage == Stage.SHOW_HELP || stage == Stage.NEXT_HELP || stage == Stage.CLOSE_HELP) {
            var help = window.children().stream().filter(GuiElement.class::isInstance).map(GuiElement.class::cast)
                    .filter(widget -> widget.getMessage().getString().equals(switch (stage) {
                        case SHOW_HELP -> "?";
                        case NEXT_HELP -> ">";
                        default -> "<";
                    })).findFirst().orElseThrow();
            if (stage == Stage.NEXT_HELP) {
                require(sockets.size() == 10, "Five components and five augment examples");
            } else if (stage == Stage.CLOSE_HELP) {
                require(sockets.size() > 5 && sockets.size() < 10, "Additional compatible examples on the same page");
            }
            click(screen, help.getRelativeX() + 6, help.getRelativeY() + 6,
                    stage == Stage.SHOW_HELP ? Stage.NEXT_HELP : stage == Stage.NEXT_HELP ? Stage.CLOSE_HELP : Stage.PICK_PART);
            return;
        }
        if (sockets.size() != parts.slots()) {
            return; // The page redraw follows the menu sync.
        }
        int coilIndex = sample.lateTier() ? 5 : 1;
        var efficiency = menu.getHotBarSlots().get(3);
        double capacity = sample.lateTier() ? 8.5 : 2;
        var main = menu.getHotBarSlots().get(1);
        var coil = menu.getHotBarSlots().get(2);
        var carried = menu.getCarried();
        switch (stage) {
            case PICK_PART -> {
                if (sample.lateTier()) {
                    var energy = (mekanism.common.capabilities.energy.MachineEnergyContainer<?>) menu.getTileEntity().getEnergyContainers(null).get(0);
                    nativeCapacity = energy.getMaxEnergy().copy();
                    nativeCost = energy.getEnergyPerTick().copy();
                }
                if (main.getItem().is(sample.integral().stack().getItem())) {
                    click(screen, main.x + 8, main.y + 8, Stage.INSERT);
                }
            }
            case INSERT -> {
                if (carried.is(sample.integral().stack().getItem())) {
                    socket(screen, sockets.get(0), Stage.INSTALLED);
                }
            }
            case INSTALLED -> {
                if (carried.isEmpty() && parts.storageMultiplier() == capacity) {
                    advance(sample.slots == 2 ? Stage.PICK_COIL : Stage.REMOVE_PART);
                }
            }
            case PICK_COIL -> click(screen, coil.x + 8, coil.y + 8, Stage.INSERT_COIL);
            case INSERT_COIL -> {
                if (carried.is(MekThermalPart.STORAGE_COIL.stack().getItem())) {
                    socket(screen, sockets.get(coilIndex), Stage.REMOVE_COIL);
                }
            }
            case REMOVE_COIL -> {
                if (carried.isEmpty() && parts.storageMultiplier() == capacity * 6) {
                    if (sample.lateTier()) {
                        var energy = (mekanism.common.capabilities.energy.MachineEnergyContainer<?>) menu.getTileEntity().getEnergyContainers(null).get(0);
                        require(energy.getMaxEnergy().equals(nativeCapacity.multiply(51)) && energy.getEnergyPerTick().equals(nativeCost.multiply(6)),
                                "Client must display the server capacity and power once. Actual " + energy.getMaxEnergy() + " / " + energy.getEnergyPerTick());
                    }
                    socket(screen, sockets.get(coilIndex), Stage.RETURN_COIL);
                }
            }
            case RETURN_COIL -> {
                if (carried.is(MekThermalPart.STORAGE_COIL.stack().getItem()) && parts.storageMultiplier() == capacity) {
                    click(screen, coil.x + 8, coil.y + 8, sample.lateTier() ? Stage.PICK_EFFICIENCY : Stage.REMOVE_PART);
                }
            }
            case PICK_EFFICIENCY -> click(screen, efficiency.x + 8, efficiency.y + 8, Stage.INSERT_EFFICIENCY);
            case INSERT_EFFICIENCY -> {
                if (carried.is(MekThermalPart.EFFICIENCY.stack().getItem())) {
                    socket(screen, sockets.get(3), Stage.TAKE_EFFICIENCY);
                }
            }
            case TAKE_EFFICIENCY -> {
                if (carried.isEmpty() && parts.energyUsage() == 0.9) {
                    socket(screen, sockets.get(3), Stage.RETURN_EFFICIENCY);
                }
            }
            case RETURN_EFFICIENCY -> {
                if (carried.is(MekThermalPart.EFFICIENCY.stack().getItem()) && parts.energyUsage() == 1) {
                    click(screen, efficiency.x + 8, efficiency.y + 8, Stage.REMOVE_PART);
                }
            }
            case REMOVE_PART -> {
                if (carried.isEmpty()) {
                    socket(screen, sockets.get(0), Stage.RETURN_PART);
                }
            }
            case RETURN_PART -> {
                if (carried.is(sample.integral().stack().getItem()) && parts.storageMultiplier() == 1) {
                    click(screen, main.x + 8, main.y + 8, Stage.FINISH);
                }
            }
            case FINISH -> {
                if (carried.isEmpty() && !parts.hasParts() && ItemStack.matches(main.getItem(), sample.integral().stack())
                        && ItemStack.matches(coil.getItem(), MekThermalPart.STORAGE_COIL.stack())) {
                    LogUtils.getLogger().info("MKE_COMPONENT_WINDOW_OK {} slots={}", sample.id, sample.slots);
                    client.player.closeContainer();
                    if (++index == DEVICES.size()) {
                        LogUtils.getLogger().info("MKE_COMPONENT_PROFILE_OK devices={}", index);
                        client.stop();
                    } else {
                        ticks = 0;
                        advance(Stage.PREPARE);
                    }
                }
            }
            default -> throw new AssertionError(stage);
        }
    }

    private static void socket(GuiMekanismTile<?, ?> screen, GuiSlot slot, Stage next) {
        click(screen, slot.getRelativeX() + 8, slot.getRelativeY() + 8, next);
    }

    private static void click(GuiMekanismTile<?, ?> screen, int x, int y, Stage next) {
        int left = screen.getGuiLeft() + x;
        int top = screen.getGuiTop() + y;
        require(screen.mouseClicked(left, top, 0), "Click failed on " + DEVICES.get(index).id + " at " + stage);
        screen.mouseReleased(left, top, 0);
        advance(next);
    }

    private static void advance(Stage next) {
        stage = next;
        age = 0;
    }

    private static void checkTooltips(Minecraft client) {
        int count = 0;
        for (String tier : STORAGE_TIERS) {
            for (String kind : List.of("energy_cube", "fluid_tank", "chemical_tank", "bin")) {
                var id = ResourceLocation.parse(tier + kind);
                var block = ForgeRegistries.BLOCKS.getValue(id);
                var machine = (IHasTileEntity<?>) block;
                var item = new ItemStack(block);
                var component = new CompoundTag();
                component.put("first", MekThermalPart.HARDENED.stack().serializeNBT());
                if (kind.equals("energy_cube")) {
                    component.put("second", MekThermalPart.STORAGE_COIL.stack().serializeNBT());
                }
                var caps = new CompoundTag();
                caps.put("mekenthalpy:cross_machine_parts", component);
                var data = new CompoundTag();
                data.put("ForgeCaps", caps);
                BlockItem.setBlockEntityData(item, machine.getTileType().get(), data);
                var tooltip = item.getTooltipLines(client.player, TooltipFlag.Default.NORMAL);
                var expected = switch (kind) {
                    case "energy_cube" -> EnergyDisplay.of(StorageUtils.getEnergyContainer(item, 0).getMaxEnergy()).getTextComponent().getString();
                    case "fluid_tank" -> TextUtils.format((long) item.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)
                            .orElseThrow(IllegalStateException::new).getTankCapacity(0));
                    case "chemical_tank" -> TextUtils.format(item.getCapability(Capabilities.GAS_HANDLER)
                            .orElseThrow(IllegalStateException::new).getTankCapacity(0));
                    default -> {
                        var tile = (TileEntityMekanism) machine.createDummyBlockEntity();
                        MachineParts.get(tile).deserializeNBT(component);
                        yield TextUtils.format((long) tile.getInventorySlots(null).get(0).getLimit(ItemStack.EMPTY));
                    }
                };
                require(tooltip.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents text
                                && text.getKey().startsWith("capacity.mekanism.") && line.getString().contains(expected)),
                        "Wrong capacity tooltip on " + id + ", expected " + expected + ", saw " + tooltip);
                count++;
            }
        }
        LogUtils.getLogger().info("MKE_STORAGE_TOOLTIPS_OK items={}", count);
    }

    private static void require(boolean value, String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }
}
