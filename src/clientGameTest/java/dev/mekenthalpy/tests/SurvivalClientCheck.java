package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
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

/** One survival player, ordinary recipe slots and block interactions, no injected machine contents or FE. */
@Mod.EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class SurvivalClientCheck {
    private static final String FIXTURE = System.getProperty("mekenthalpy.survivalFixture");
    private static final BlockPos FACTORY = new BlockPos(10, 263, 10);
    private static final BlockPos GENERATOR = FACTORY.north();
    private static final BlockPos SUPPLY = new BlockPos(8, 261, 12);
    private static final BlockPos TABLE = SUPPLY.north();
    private static final BlockPos OUTPUT = FACTORY.below(2);
    private static final List<String> TIERS = List.of("basic", "advanced", "elite", "ultimate");
    private static final List<Craft> recipes = new ArrayList<>();
    private static final List<Use> uses = new ArrayList<>();
    private static Stage stage = Stage.START;
    private static int age;
    private static int recipe;
    private static int action;
    private static int before;
    private static volatile Table table;
    private static Table lastClick;
    private static boolean feedingFuel = true;
    private static volatile boolean observing;
    private static volatile boolean finished;
    private static long used;

    private record Craft(Item result, String shape, Item... keys) {
        Item ingredient(int slot) {
            int symbol = shape.charAt(slot) - '0';
            return symbol == 0 ? Items.AIR : keys[symbol - 1];
        }
    }

    private record Use(Item held, BlockPos click, Direction side, BlockPos position, Item expected) {
        static Use place(Item block, BlockPos at) {
            return new Use(block, at.below(), Direction.UP, at, block);
        }
    }

    private enum Stage { START, SUPPLY, TAKE, TABLE, FILL, COLLECT, EQUIP, USE, CONFIRM, FEED, TRANSFER, RUN, DONE }

    // Use an immutable snapshot of the server's slots. A local click can be predicted before the
    // preceding inventory update arrives, especially during a fresh world's first recipe sync.
    private record Table(int id, List<ItemStack> items, ItemStack cursor) {
        static Table copy(CraftingMenu menu) {
            return new Table(menu.containerId, menu.slots.stream().map(slot -> slot.getItem().copy()).toList(), menu.getCarried().copy());
        }

        boolean matches(CraftingMenu menu) {
            if (id != menu.containerId || items.size() != menu.slots.size() || !ItemStack.matches(cursor, menu.getCarried())) return false;
            for (int i = 0; i < items.size(); i++) {
                if (!ItemStack.matches(items.get(i), menu.getSlot(i).getItem())) return false;
            }
            return true;
        }
    }

    private static Item item(String name) {
        var result = ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(name));
        require(result != null && result != Items.AIR, "Missing survival item " + name);
        return result;
    }

    private static void plan() {
        var tinGear = item("thermal:tin_gear");
        var copperGear = item("thermal:copper_gear");
        var frame = item("thermal:machine_frame");
        var coil = item("thermal:rf_coil");
        var furnace = item("thermal:machine_furnace");
        var heat = item("mekanismgenerators:heat_generator");
        var osmium = item("mekanism:ingot_osmium");
        recipes.add(new Craft(Items.RAW_IRON, "100000000", Items.RAW_IRON_BLOCK));
        recipes.add(new Craft(tinGear, "010121010", item("thermal:tin_ingot"), Items.IRON_NUGGET));
        for (int i = 0; i < 2; i++) {
            recipes.add(new Craft(copperGear, "010121010", Items.COPPER_INGOT, Items.IRON_NUGGET));
        }
        recipes.add(new Craft(frame, "121232121", Items.IRON_INGOT, Items.GLASS, tinGear));
        recipes.add(new Craft(coil, "001020100", Items.REDSTONE, Items.GOLD_INGOT));
        recipes.add(new Craft(furnace, "010232454", Items.REDSTONE, Items.BRICKS, frame, copperGear, coil));
        recipes.add(new Craft(Items.FURNACE, "111101111", Items.COBBLESTONE));
        recipes.add(new Craft(heat, "111232454", Items.IRON_INGOT, Items.OAK_PLANKS, osmium, Items.COPPER_INGOT, Items.FURNACE));
        for (int i = 0; i < 3; i++) {
            recipes.add(new Craft(Items.CHEST, "111101111", Items.OAK_PLANKS));
            recipes.add(new Craft(Items.HOPPER, "101121010", Items.IRON_INGOT, Items.CHEST));
        }
        uses.add(Use.place(heat, GENERATOR));
        uses.add(Use.place(Items.HOPPER, GENERATOR.above()));
        uses.add(Use.place(Items.HOPPER, FACTORY.below()));
        uses.add(Use.place(furnace, FACTORY));
        var alloys = List.of(Items.REDSTONE, item("mekanism:alloy_infused"), item("mekanism:alloy_reinforced"), item("mekanism:alloy_atomic"));
        var metals = List.of(Items.IRON_INGOT, osmium, Items.GOLD_INGOT, Items.DIAMOND);
        for (int i = 0; i < TIERS.size(); i++) {
            var tier = TIERS.get(i);
            var installer = item("mekanism:" + tier + "_tier_installer");
            var circuit = item("mekanism:" + tier + "_control_circuit");
            recipes.add(new Craft(installer, "121343121", alloys.get(i), circuit, metals.get(i), Items.OAK_PLANKS));
            uses.add(new Use(installer, FACTORY, Direction.SOUTH, FACTORY, item("mekenthalpy:" + tier + "_redstone_factory")));
        }
        uses.add(Use.place(Items.HOPPER, FACTORY.above()));
    }

    private static Map<Item, Integer> materials() {
        Map<Item, Integer> needed = new LinkedHashMap<>();
        for (Craft step : recipes) {
            for (int i = 0; i < 9; i++) {
                var item = step.ingredient(i);
                if (item != Items.AIR) needed.merge(item, 1, Integer::sum);
            }
            needed.merge(step.result(), -1, Integer::sum);
        }
        needed.remove(Items.RAW_IRON_BLOCK);
        needed.entrySet().removeIf(entry -> entry.getValue() <= 0);
        needed.put(Items.COAL, 64);
        return needed;
    }

    private static void prepare(MinecraftServer server) {
        var level = server.overworld();
        var player = server.getPlayerList().getPlayers().get(0);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        var source = server.createCommandSourceStack();
        var commands = server.getCommands();
        commands.performPrefixedCommand(source, "difficulty peaceful");
        commands.performPrefixedCommand(source, "fill 5 261 6 13 266 15 minecraft:air");
        commands.performPrefixedCommand(source, "fill 5 260 6 13 260 15 minecraft:stone");
        commands.performPrefixedCommand(source, "tp @a 10.5 261 12.5 180 20");
        level.setBlockAndUpdate(GENERATOR.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(OUTPUT, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(SUPPLY, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(TABLE, Blocks.CRAFTING_TABLE.defaultBlockState());
        Container chest = (Container) level.getBlockEntity(SUPPLY);
        int slot = 0;
        for (var entry : materials().entrySet()) {
            require(entry.getValue() <= entry.getKey().getMaxStackSize(), "Supply stack overflow");
            chest.setItem(slot++, new ItemStack(entry.getKey(), entry.getValue()));
        }
        var ore = new BlockPos(10, 261, 12);
        level.setBlockAndUpdate(ore, Blocks.RAW_IRON_BLOCK.defaultBlockState());
        require(player.gameMode.destroyBlock(ore), "Mine the raw iron block with the survival pickaxe");
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (FIXTURE == null || event.phase != TickEvent.Phase.END || stage == Stage.DONE) return;
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (mc.player == null || mc.gameMode == null || mc.level == null || server == null) return;
        if (++age > (stage == Stage.RUN ? 6000 : 400)) {
            throw new AssertionError("Survival timeout " + stage + " recipe=" + recipe + " action=" + action
                    + " held=" + mc.player.getMainHandItem() + " screen=" + mc.screen);
        }
        if (age < 3) return;
        var player = mc.player;
        var menu = player.containerMenu;
        switch (stage) {
            case START -> {
                require(server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals(FIXTURE),
                        "Only run in the isolated test fixture");
                plan();
                mc.options.pauseOnLostFocus = false;
                server.execute(() -> prepare(server));
                advance(Stage.SUPPLY);
            }
            case SUPPLY -> {
                if (player.getInventory().countItem(Items.RAW_IRON_BLOCK) == 1 && mc.level.getBlockState(SUPPLY).is(Blocks.CHEST)) {
                    require(!player.isCreative() && !player.isSpectator(), "Expected survival mode");
                    interact(mc, SUPPLY, Direction.SOUTH, false);
                    advance(Stage.TAKE);
                }
            }
            case TAKE -> {
                if (menu instanceof ChestMenu && !menu.getSlot(0).getItem().isEmpty()) {
                    for (int i = 0; i < 27; i++) {
                        if (menu.getSlot(i).hasItem()) click(mc, i, 0, ClickType.QUICK_MOVE);
                    }
                    player.closeContainer();
                    advance(Stage.TABLE);
                }
            }
            case TABLE -> {
                if (materials().entrySet().stream().allMatch(e -> player.getInventory().countItem(e.getKey()) == e.getValue())) {
                    interact(mc, TABLE, Direction.SOUTH, false);
                    advance(Stage.FILL);
                }
            }
            case FILL, COLLECT -> {
                Table confirmed = table;
                if (!(menu instanceof CraftingMenu crafting) || confirmed == null || confirmed == lastClick || !confirmed.matches(crafting)) return;
                var step = recipes.get(recipe);
                if (stage == Stage.COLLECT) {
                    if (player.getInventory().countItem(step.result()) != before || !menu.getCarried().isEmpty()) return;
                    for (int slot = 0; slot <= 9; slot++) {
                        if (menu.getSlot(slot).hasItem()) return;
                    }
                    if (++recipe < recipes.size()) {
                        advance(Stage.FILL);
                    } else {
                        LogUtils.getLogger().info("MKE_SURVIVAL_CRAFT_OK recipes={}", recipe);
                        player.closeContainer();
                        advance(Stage.EQUIP);
                    }
                    return;
                }
                if (!menu.getCarried().isEmpty()) return;
                for (int slot = 1; slot <= 9; slot++) {
                    var item = step.ingredient(slot - 1);
                    var actual = menu.getSlot(slot).getItem();
                    if (!actual.isEmpty()) {
                        require(actual.is(item) && actual.getCount() == 1, "Unexpected ingredient at " + slot + " for " + step.result());
                        continue;
                    }
                    if (item == Items.AIR) continue;
                    int from = inventorySlot(mc, item);
                    lastClick = confirmed;
                    click(mc, from, 0, ClickType.PICKUP);
                    click(mc, slot, 1, ClickType.PICKUP);
                    if (!menu.getCarried().isEmpty()) click(mc, from, 0, ClickType.PICKUP);
                    return;
                }
                if (menu.getSlot(0).getItem().is(step.result())) {
                    before = player.getInventory().countItem(step.result()) + menu.getSlot(0).getItem().getCount();
                    lastClick = confirmed;
                    click(mc, 0, 0, ClickType.QUICK_MOVE);
                    advance(Stage.COLLECT);
                } else if (age > 50) {
                    throw new AssertionError("No output for " + step.result() + " in " + menu.getItems().subList(0, 10));
                }
            }
            case EQUIP -> {
                var held = uses.get(action).held();
                before = player.getInventory().countItem(held);
                if (before == 0) return;
                if (!player.getMainHandItem().is(held)) click(mc, inventorySlot(mc, held), 0, ClickType.SWAP);
                advance(Stage.USE);
            }
            case USE -> {
                var use = uses.get(action);
                if (player.getMainHandItem().is(use.held())) {
                    interact(mc, use.click(), use.side(), true);
                    advance(Stage.CONFIRM);
                }
            }
            case CONFIRM -> {
                var use = uses.get(action);
                if (mc.level.getBlockState(use.position()).getBlock().asItem() == use.expected()
                        && player.getInventory().countItem(use.held()) == before - 1) {
                    LogUtils.getLogger().info("MKE_SURVIVAL_BLOCK_OK {} -> {}", use.held(), use.expected());
                    if (++action < uses.size()) {
                        advance(Stage.EQUIP);
                    } else {
                        observing = true;
                        advance(Stage.FEED);
                    }
                }
            }
            case FEED -> {
                interact(mc, (feedingFuel ? GENERATOR : FACTORY).above(), Direction.UP, false);
                advance(Stage.TRANSFER);
            }
            case TRANSFER -> {
                if (menu instanceof HopperMenu) {
                    var item = feedingFuel ? Items.COAL : Items.RAW_IRON;
                    require(player.getInventory().countItem(item) == (feedingFuel ? 64 : 9), "Incorrect hopper feed");
                    click(mc, inventorySlot(mc, item), 0, ClickType.QUICK_MOVE);
                    player.closeContainer();
                    advance(feedingFuel ? Stage.FEED : Stage.RUN);
                    feedingFuel = false;
                }
            }
            case RUN -> {
                if (finished) {
                    require(player.getInventory().countItem(Items.IRON_INGOT) == 0, "No spare iron from crafting");
                    advance(Stage.DONE);
                    mc.stop();
                }
            }
            default -> throw new AssertionError(stage);
        }
    }

    @SubscribeEvent
    public static void audit(TickEvent.ServerTickEvent event) {
        if (FIXTURE == null || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        var player = server.getPlayerList().getPlayers().get(0);
        table = player.containerMenu instanceof CraftingMenu crafting ? Table.copy(crafting) : null;
        if (!observing) return;
        var level = server.overworld();
        var tile = (RedstoneFactoryTile) level.getBlockEntity(FACTORY);
        require(tile.variant().lines() == 9 && tile.owner() != null && player.getUUID().equals(tile.owner().getId()),
                "Owner and ultimate tier");
        require(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Survival throughout");
        used += tile.currentUse();
        var chest = (Container) level.getBlockEntity(OUTPUT);
        int output = chest.countItem(Items.IRON_INGOT);
        require(output <= 9, "Extra iron");
        if (output == 9) {
            var items = tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
            for (int i = 0; i < items.getSlots(); i++) require(items.getStackInSlot(i).isEmpty(), "Unexpected factory leftovers");
            require(((Container) level.getBlockEntity(FACTORY.above())).isEmpty()
                    && ((Container) level.getBlockEntity(FACTORY.below())).isEmpty(), "Unexpected hopper leftovers");
            long cost = RedstoneFactoryThermal.find(new ItemStack(Items.RAW_IRON)).energy();
            require(used == 9 * cost, "Unexpected factory FE " + used);
            LogUtils.getLogger().info("MKE_SURVIVAL_OK raw_iron=9 ingots={} fee={} remaining_fe={} owner={} lanes=9",
                    output, used, tile.energy(), player.getGameProfile().getName());
            observing = false;
            finished = true;
        } else if (level.getGameTime() % 400 == 0) {
            LogUtils.getLogger().info("MKE_SURVIVAL_RUNNING used={} stored={} ingots={}", used, tile.energy(), output);
        }
    }

    private static int inventorySlot(Minecraft mc, Item item) {
        return mc.player.containerMenu.slots.stream().filter(slot -> slot.container == mc.player.getInventory()
                        && slot.getSlotIndex() < 36 && slot.getItem().is(item))
                .findFirst().orElseThrow(() -> new AssertionError("Missing " + item + " at " + stage + " recipe " + recipe)).index;
    }

    private static void click(Minecraft mc, int slot, int button, ClickType type) {
        mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot, button, type, mc.player);
    }

    private static void interact(Minecraft mc, BlockPos target, Direction side, boolean sneak) {
        var hit = new BlockHitResult(Vec3.atCenterOf(target).relative(side, 0.5), side, target, false);
        if (sneak) shift(mc, true);
        try {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        } finally {
            if (sneak) shift(mc, false);
        }
    }

    private static void shift(Minecraft mc, boolean down) {
        mc.player.setShiftKeyDown(down);
        var action = down ? ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY : ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY;
        mc.player.connection.send(new ServerboundPlayerCommandPacket(mc.player, action));
    }

    private static void advance(Stage next) {
        age = 0;
        stage = next;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
