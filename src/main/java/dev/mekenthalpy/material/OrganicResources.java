package dev.mekenthalpy.material;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

public final class OrganicResources {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);

    public static final DeferredBlock<Block> OIL_SAND = addBlock("oil_sand",
            BlockBehaviour.Properties.ofFullCopy(Blocks.SAND).requiresCorrectToolForDrops());
    public static final DeferredBlock<Block> OIL_RED_SAND = addBlock("oil_red_sand",
            BlockBehaviour.Properties.ofFullCopy(Blocks.RED_SAND).requiresCorrectToolForDrops());

    public static final DeferredItem<Item> COMPOST = ITEMS.registerSimpleItem("compost");
    public static final DeferredItem<BoneMealItem> PHYTOGRO = ITEMS.register("phytogro",
            () -> new BoneMealItem(new Item.Properties()));

    static {
        for (String name : new String[] {"rubber", "cured_rubber"}) {
            ITEMS.registerSimpleItem(name);
            addBlock(name + "_block", () -> new ElasticStorageBlock(BlockBehaviour.Properties.of().strength(3F, 3F)
                    .jumpFactor(1.25F).sound(SoundType.FUNGUS)), 0);
        }
        registerFuel("rosin", 800, () -> new ResinStorageBlock(resinProperties(SoundType.HONEY_BLOCK)), 8_000);
        registerFuel("tar", 800, () -> new ResinStorageBlock(resinProperties(SoundType.NETHERRACK)), 8_000);
        registerFuel("bitumen", 1_600, () -> new Block(BlockBehaviour.Properties.of().strength(5F, 10F).sound(SoundType.NETHERRACK)), 16_000);
        registerFuel("coal_coke", 3_200, () -> new Block(BlockBehaviour.Properties.of().strength(5F, 6F)), 32_000);
    }

    private OrganicResources() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    private static DeferredBlock<Block> addBlock(String name, BlockBehaviour.Properties properties) {
        return addBlock(name, () -> new Block(properties), 0);
    }

    private static DeferredBlock<Block> addBlock(String name, Supplier<Block> constructor, int burnTicks) {
        var block = BLOCKS.register(name, constructor);
        if (burnTicks > 0) {
            ITEMS.register(name, () -> new FuelBlockItem(block.get(), burnTicks));
        } else {
            ITEMS.registerSimpleBlockItem(block);
        }
        return block;
    }

    private static void registerFuel(String name, int burnTicks, Supplier<Block> storage, int storageBurnTicks) {
        ITEMS.register(name, () -> new Item(new Item.Properties()) {
            @Override
            public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> type) {
                return burnTicks;
            }
        });
        addBlock(name + "_block", storage, storageBurnTicks);
    }

    private static BlockBehaviour.Properties resinProperties(SoundType sound) {
        return BlockBehaviour.Properties.of().strength(2F, 4F).speedFactor(0.8F).jumpFactor(0.8F).sound(sound);
    }

    private static final class ResinStorageBlock extends Block {
        private static final MapCodec<ResinStorageBlock> CODEC = simpleCodec(ResinStorageBlock::new);

        private ResinStorageBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<ResinStorageBlock> codec() {
            return CODEC;
        }

        @Override
        public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
            entity.causeFallDamage(distance, 0.8F, level.damageSources().fall());
        }
    }

    private static final class ElasticStorageBlock extends Block {
        private static final MapCodec<ElasticStorageBlock> CODEC = simpleCodec(ElasticStorageBlock::new);

        private ElasticStorageBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<ElasticStorageBlock> codec() {
            return CODEC;
        }

        @Override
        public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
            float multiplier = entity.isSuppressingBounce() ? 1F : 0.1F;
            entity.causeFallDamage(distance, multiplier, level.damageSources().fall());
        }

        @Override
        public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
            var motion = entity.getDeltaMovement();
            if (entity.isSuppressingBounce() || motion.y >= -0.1D) {
                super.updateEntityAfterFallOn(level, entity);
                return;
            }
            entity.setDeltaMovement(motion.multiply(1D, entity instanceof LivingEntity ? -0.75D : -0.5D, 1D));
        }
    }
}
