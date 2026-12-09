package dev.mekenthalpy.item.portable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;

public final class ThrownFlorb extends ThrowableItemProjectile {
    private boolean recoverShell = true;
    private int flightTicks;

    ThrownFlorb(EntityType<? extends ThrownFlorb> type, Level level) {
        super(type, level);
    }

    void releaseFrom(Player owner, ItemStack stack) {
        setOwner(owner);
        setItem(stack.copyWithCount(1));
        recoverShell = !owner.getAbilities().instabuild;
        setPos(owner.getX(), owner.getEyeY() - 0.1, owner.getZ());
        shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0, 1.1F, 0.5F);
    }

    @Override
    protected Item getDefaultItem() {
        return PortableEquipment.FLORB.get();
    }

    @Override
    public void tick() {
        super.tick();
        if (!isRemoved() && level() instanceof ServerLevel && ++flightTicks >= 200) {
            finish(getItem());
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (isRemoved() || !(level() instanceof ServerLevel server)) {
            return;
        }
        var shell = getItem();
        var contents = FlorbItem.contents(shell);
        if (hit instanceof BlockHitResult block && contents.getAmount() == FluidType.BUCKET_VOLUME
                && getOwner() instanceof Player player) {
            var clicked = block.getBlockPos();
            var face = block.getDirection();
            var target = server.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(face);
            if (canPlace(server, player, target) && server.mayInteract(player, clicked)
                    && player.mayUseItemAt(target, face, shell)) {
                var result = FluidUtil.tryPlaceFluid(player, server, InteractionHand.MAIN_HAND, target, shell, contents);
                if (result.isSuccess()) {
                    shell = result.getResult();
                }
            }
        }
        finish(shell);
    }

    private static boolean canPlace(ServerLevel server, Player player, BlockPos target) {
        return server.isLoaded(target) && server.getWorldBorder().isWithinBounds(target)
                && server.mayInteract(player, target) && !server.getFluidState(target).isSource();
    }

    private void finish(ItemStack shell) {
        discard();
        if (recoverShell) {
            spawnAtLocation(shell);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("RecoverShell", recoverShell);
        tag.putInt("FlightTicks", flightTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        recoverShell = tag.getBoolean("RecoverShell");
        flightTicks = tag.getInt("FlightTicks");
    }
}
