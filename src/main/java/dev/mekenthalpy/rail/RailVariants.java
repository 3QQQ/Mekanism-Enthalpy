package dev.mekenthalpy.rail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import mekanism.api.MekanismItemAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

final class RailVariants {
    enum Finish implements StringRepresentable {
        IRON("iron", 0, 0.4F), PRISMARINE("prismarine", 8, 0.4F), LUMINOUS("luminous", 15, 0.6F);

        static final Codec<Finish> CODEC = StringRepresentable.fromEnum(Finish::values);
        private final String id;
        final int light;
        private final float speed;

        Finish(String id, int light, float speed) {
            this.id = id;
            this.light = light;
            this.speed = speed;
        }

        @Override
        public String getSerializedName() {
            return id;
        }

        float speed(BlockState state) {
            if (!state.getValue(BlockStateProperties.WATERLOGGED)) {
                return speed;
            }
            return this == PRISMARINE ? 0.6F : speed * 0.5F;
        }
    }

    private RailVariants() {
    }

    static void useConfigurator(PlayerInteractEvent.RightClickBlock event) {
        var level = event.getLevel();
        var pos = event.getPos();
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Travel || state.getBlock() instanceof Signal || state.getBlock() instanceof Sensor)) {
            return;
        }
        var player = event.getEntity();
        var tool = event.getItemStack();
        boolean dismantle = player.isShiftKeyDown();
        if (!tool.canPerformAction(dismantle ? MekanismItemAbilities.WRENCH_DISMANTLE : MekanismItemAbilities.WRENCH_ROTATE)
                || player.isSpectator() || !player.canInteractWithBlock(pos, 0) || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, event.getFace(), tool)) {
            return;
        }
        if (dismantle) {
            if (level.isClientSide || player instanceof ServerPlayer owner && owner.gameMode.destroyBlock(pos)) {
                finishInteraction(event, InteractionResult.sidedSuccess(level.isClientSide));
            }
            return;
        }

        var rotated = state.rotate(level, pos, Rotation.CLOCKWISE_90);
        if (rotated == state) {
            return;
        }
        var rail = (BaseRailBlock) state.getBlock();
        var rise = switch (rail.getRailDirection(rotated, level, pos, null)) {
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            case ASCENDING_EAST -> Direction.EAST;
            case ASCENDING_WEST -> Direction.WEST;
            default -> null;
        };
        if (rise != null && !Block.canSupportRigidBlock(level, pos.relative(rise))) {
            finishInteraction(event, InteractionResult.FAIL);
            return;
        }
        if (!level.isClientSide) {
            level.setBlockAndUpdate(pos, rotated);
        }
        finishInteraction(event, InteractionResult.sidedSuccess(level.isClientSide));
    }

    private static void finishInteraction(PlayerInteractEvent.RightClickBlock event, InteractionResult result) {
        event.setCancellationResult(result);
        event.setCanceled(true);
    }

    static final class Travel extends RailBlock {
        private final Finish finish;
        private final boolean crossover;
        static final MapCodec<RailBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                propertiesCodec(),
                Finish.CODEC.fieldOf("finish").forGetter(rail -> ((Travel) rail).finish),
                Codec.BOOL.fieldOf("crossover").forGetter(rail -> ((Travel) rail).crossover)
        ).apply(instance, Travel::new));

        Travel(Properties properties, Finish finish, boolean crossover) {
            super(properties);
            this.finish = finish;
            this.crossover = crossover;
        }

        @Override
        public MapCodec<RailBlock> codec() {
            return CODEC;
        }

        @Override
        public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, AbstractMinecart cart) {
            return finish.speed(state);
        }

        @Override
        public boolean isStraight() {
            return crossover || super.isStraight();
        }

        @Override
        public boolean canMakeSlopes(BlockState state, BlockGetter level, BlockPos pos) {
            return !crossover && super.canMakeSlopes(state, level, pos);
        }

        @Override
        public RailShape getRailDirection(BlockState state, BlockGetter level, BlockPos pos, @Nullable AbstractMinecart cart) {
            var original = super.getRailDirection(state, level, pos, cart);
            if (!crossover) {
                return original;
            }
            if (cart != null) {
                var motion = cart.getDeltaMovement();
                if (motion.horizontalDistanceSqr() > 0.000001) {
                    return Math.abs(motion.x) > Math.abs(motion.z) ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
                }
            }
            return switch (original) {
                case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> RailShape.EAST_WEST;
                default -> RailShape.NORTH_SOUTH;
            };
        }
    }

    static final class Signal extends PoweredRailBlock {
        private final Finish finish;
        private final boolean booster;
        static final MapCodec<PoweredRailBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                propertiesCodec(),
                Finish.CODEC.fieldOf("finish").forGetter(rail -> ((Signal) rail).finish),
                Codec.BOOL.fieldOf("booster").forGetter(rail -> ((Signal) rail).booster)
        ).apply(instance, Signal::new));

        Signal(Properties properties, Finish finish, boolean booster) {
            super(properties, booster);
            this.finish = finish;
            this.booster = booster;
        }

        @Override
        public MapCodec<PoweredRailBlock> codec() {
            return CODEC;
        }

        @Override
        public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, AbstractMinecart cart) {
            return finish.speed(state);
        }
    }

    static final class Sensor extends DetectorRailBlock {
        private final Finish finish;
        static final MapCodec<DetectorRailBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                propertiesCodec(), Finish.CODEC.fieldOf("finish").forGetter(rail -> ((Sensor) rail).finish)
        ).apply(instance, Sensor::new));

        Sensor(Properties properties, Finish finish) {
            super(properties);
            this.finish = finish;
        }

        @Override
        public MapCodec<DetectorRailBlock> codec() {
            return CODEC;
        }

        @Override
        public float getRailMaxSpeed(BlockState state, Level level, BlockPos pos, AbstractMinecart cart) {
            return finish.speed(state);
        }
    }
}
