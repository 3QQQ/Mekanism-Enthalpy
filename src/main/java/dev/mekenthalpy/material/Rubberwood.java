package dev.mekenthalpy.material;

import dev.mekenthalpy.Enthalpy;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.HangingSignItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Rubberwood {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final BlockSetType SET = BlockSetType.register(new BlockSetType(Enthalpy.MOD_ID + ":rubberwood"));
    public static final WoodType WOOD_TYPE = WoodType.register(new WoodType(Enthalpy.MOD_ID + ":rubberwood", SET));

    private static final TreeGrower GROWER = new TreeGrower("rubberwood",
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id("mega_rubberwood_tree"))),
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, id("rubberwood_tree"))), Optional.empty());

    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_LOG = block("stripped_rubberwood_log",
            () -> new RotatedPillarBlock(copy(Blocks.STRIPPED_JUNGLE_LOG)));
    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_WOOD = block("stripped_rubberwood_wood",
            () -> new RotatedPillarBlock(copy(Blocks.STRIPPED_JUNGLE_WOOD)));
    public static final DeferredBlock<RotatedPillarBlock> LOG = block("rubberwood_log", () -> strip(Blocks.JUNGLE_LOG, STRIPPED_LOG));
    public static final DeferredBlock<RotatedPillarBlock> WOOD = block("rubberwood_wood", () -> strip(Blocks.JUNGLE_WOOD, STRIPPED_WOOD));
    public static final DeferredBlock<LeavesBlock> LEAVES = block("rubberwood_leaves", () -> new LeavesBlock(copy(Blocks.JUNGLE_LEAVES)));
    public static final DeferredBlock<SaplingBlock> SAPLING = block("rubberwood_sapling",
            () -> new SaplingBlock(GROWER, copy(Blocks.JUNGLE_SAPLING)));
    public static final DeferredBlock<Block> PLANKS = block("rubberwood_planks", () -> new Block(copy(Blocks.JUNGLE_PLANKS)));
    public static final DeferredBlock<SlabBlock> SLAB = block("rubberwood_slab", () -> new SlabBlock(copy(Blocks.JUNGLE_SLAB)));
    public static final DeferredBlock<StairBlock> STAIRS = block("rubberwood_stairs",
            () -> new StairBlock(PLANKS.get().defaultBlockState(), copy(Blocks.JUNGLE_STAIRS)));
    public static final DeferredBlock<FenceBlock> FENCE = block("rubberwood_fence", () -> new FenceBlock(copy(Blocks.JUNGLE_FENCE)));
    public static final DeferredBlock<FenceGateBlock> FENCE_GATE = block("rubberwood_fence_gate",
            () -> new FenceGateBlock(WOOD_TYPE, copy(Blocks.JUNGLE_FENCE_GATE)));
    public static final DeferredBlock<ButtonBlock> BUTTON = block("rubberwood_button", () -> new ButtonBlock(SET, 30, copy(Blocks.JUNGLE_BUTTON)));
    public static final DeferredBlock<PressurePlateBlock> PRESSURE_PLATE = block("rubberwood_pressure_plate",
            () -> new PressurePlateBlock(SET, copy(Blocks.JUNGLE_PRESSURE_PLATE)));
    public static final DeferredBlock<DoorBlock> DOOR = block("rubberwood_door", () -> new DoorBlock(SET, copy(Blocks.JUNGLE_DOOR)));
    public static final DeferredBlock<TrapDoorBlock> TRAPDOOR = block("rubberwood_trapdoor",
            () -> new TrapDoorBlock(SET, copy(Blocks.JUNGLE_TRAPDOOR)));
    public static final DeferredBlock<StandingSignBlock> SIGN = BLOCKS.register("rubberwood_sign",
            () -> new StandingSignBlock(WOOD_TYPE, copy(Blocks.JUNGLE_SIGN)));
    public static final DeferredBlock<WallSignBlock> WALL_SIGN = BLOCKS.register("rubberwood_wall_sign",
            () -> new WallSignBlock(WOOD_TYPE, copy(Blocks.JUNGLE_WALL_SIGN)));
    public static final DeferredBlock<CeilingHangingSignBlock> HANGING_SIGN = BLOCKS.register("rubberwood_hanging_sign",
            () -> new CeilingHangingSignBlock(WOOD_TYPE, copy(Blocks.JUNGLE_HANGING_SIGN)));
    public static final DeferredBlock<WallHangingSignBlock> WALL_HANGING_SIGN = BLOCKS.register("rubberwood_wall_hanging_sign",
            () -> new WallHangingSignBlock(WOOD_TYPE, copy(Blocks.JUNGLE_WALL_HANGING_SIGN)));
    public static final DeferredBlock<FlowerPotBlock> POTTED = BLOCKS.register("potted_rubberwood_sapling",
            () -> new FlowerPotBlock(() -> (FlowerPotBlock) Blocks.FLOWER_POT, SAPLING, copy(Blocks.POTTED_JUNGLE_SAPLING)));
    public static final DeferredItem<SignItem> SIGN_ITEM = ITEMS.register("rubberwood_sign",
            () -> new SignItem(new Item.Properties().stacksTo(16), SIGN.get(), WALL_SIGN.get()));
    public static final DeferredItem<HangingSignItem> HANGING_SIGN_ITEM = ITEMS.register("rubberwood_hanging_sign",
            () -> new HangingSignItem(HANGING_SIGN.get(), WALL_HANGING_SIGN.get(), new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BoatItem> BOAT = ITEMS.register("rubberwood_boat",
            () -> new BoatItem(false, RubberwoodBoatType.TYPE.getValue(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BoatItem> CHEST_BOAT = ITEMS.register("rubberwood_chest_boat",
            () -> new BoatItem(true, RubberwoodBoatType.TYPE.getValue(), new Item.Properties().stacksTo(1)));

    private Rubberwood() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(Rubberwood::registerSignBlocks);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Rubberwood::setupCommon));
    }

    private static void registerSignBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityType.SIGN, SIGN.get(), WALL_SIGN.get());
        event.modify(BlockEntityType.HANGING_SIGN, HANGING_SIGN.get(), WALL_HANGING_SIGN.get());
    }

    private static void setupCommon() {
        ((FlowerPotBlock) Blocks.FLOWER_POT).addPlant(SAPLING.getId(), POTTED);
        var fire = (FireBlock) Blocks.FIRE;
        for (var log : java.util.List.of(LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD)) {
            fire.setFlammable(log.get(), 5, 5);
        }
        for (var planks : java.util.List.of(PLANKS, SLAB, STAIRS, FENCE, FENCE_GATE)) {
            fire.setFlammable(planks.get(), 5, 20);
        }
        fire.setFlammable(LEAVES.get(), 30, 60);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> factory) {
        var block = BLOCKS.register(name, factory);
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static RotatedPillarBlock strip(Block template, Supplier<RotatedPillarBlock> stripped) {
        return new RotatedPillarBlock(copy(template)) {
            @Override
            public BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility action, boolean simulate) {
                if (action == ItemAbilities.AXE_STRIP && context.getItemInHand().canPerformAction(action)) {
                    return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
                }
                return super.getToolModifiedState(state, context, action, simulate);
            }
        };
    }

    private static BlockBehaviour.Properties copy(Block template) {
        return BlockBehaviour.Properties.ofFullCopy(template);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, name);
    }
}
