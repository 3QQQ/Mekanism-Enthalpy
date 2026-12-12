package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.p3pp3rf1y.sophisticatedstorage.block.TankBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.TankSplitPlan;
import net.p3pp3rf1y.sophisticatedstorage.block.TankTier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.TankBlockEntity", remap = false)
abstract class SophisticatedTankEntityHoldingMixin {
    @Inject(method = "restoreStack", at = @At("HEAD"))
    private void mekenthalpy$restorePackedTankHolding(ItemStack stack, CallbackInfo ci) {
        if (stack.is(SophisticatedHolding.TANKS)) {
            mekenthalpy$setGroupHolding((TankBlockEntity) (Object) this, stack.getEnchantments());
        }
    }

    @Inject(method = "getMergedContents", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$onlyExtendMatchingTank(ItemStack stack, CallbackInfoReturnable<Optional<CompoundTag>> cir) {
        if (!SophisticatedHolding.sameHoldingLevel(stack, (TankBlockEntity) (Object) this)) {
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(method = "extendWith", at = @At("RETURN"))
    private void mekenthalpy$bindNewTankSections(ItemStack stack, CallbackInfo ci) {
        var tank = (TankBlockEntity) (Object) this;
        mekenthalpy$setGroupHolding(tank, SophisticatedHolding.enchantments(tank));
    }

    @Inject(method = "joinAbove", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$onlyJoinMatchingGroups(CallbackInfo ci) {
        var tank = (TankBlockEntity) (Object) this;
        var level = tank.getLevel();
        if (level != null && level.getBlockEntity(tank.getBlockPos().above(tank.getHeight())) instanceof TankBlockEntity other
                && !SophisticatedHolding.sameHoldingLevel(tank, other)) {
            ci.cancel();
        }
    }

    @ModifyReturnValue(method = "createPackedStack", at = @At("RETURN"))
    private ItemStack mekenthalpy$packTankHolding(ItemStack stack) {
        SophisticatedHolding.copyToItem((TankBlockEntity) (Object) this, stack);
        return stack;
    }

    @ModifyArg(method = "splitUnlinkedGroup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"), index = 2)
    private ItemStack mekenthalpy$keepHoldingOnSeparatedTank(ItemStack stack) {
        SophisticatedHolding.copyToItem((TankBlockEntity) (Object) this, stack);
        return stack;
    }

    @WrapOperation(method = "splitPlan", at = @At(value = "INVOKE",
            target = "Lnet/p3pp3rf1y/sophisticatedstorage/block/TankSplitPlan;create(Lnet/p3pp3rf1y/sophisticatedstorage/block/TankTier;IIIIZLjava/util/List;)Ljava/util/Optional;"))
    private Optional<TankSplitPlan> mekenthalpy$planExpandedTankSplit(TankTier tier, int height, int section, int capacity,
                                                                     int stored, boolean floats, List<ItemStack> upgrades,
                                                                     Operation<Optional<TankSplitPlan>> original) {
        var tank = (TankBlockEntity) (Object) this;
        var storage = (SophisticatedHolding.Wrapper) tank.getStorageWrapper();
        double multiplier = Holding.capacityMultiplier(storage.mekenthalpy$holding());
        return SophisticatedHolding.planTankSplit(multiplier, () -> original.call(tier, height, section, capacity, stored, floats, upgrades));
    }

    @Inject(method = "changeTier", at = @At("HEAD"))
    private void mekenthalpy$rememberTankHolding(CallbackInfoReturnable<Boolean> ci,
                                                @Share("mekenthalpyTankHolding") LocalRef<ItemEnchantments> previous) {
        previous.set(SophisticatedHolding.enchantments((TankBlockEntity) (Object) this));
    }

    @Inject(method = "changeTier", at = @At("RETURN"))
    private void mekenthalpy$restoreNewTierHolding(CallbackInfoReturnable<Boolean> ci,
                                                  @Share("mekenthalpyTankHolding") LocalRef<ItemEnchantments> previous) {
        var tank = (TankBlockEntity) (Object) this;
        var level = tank.getLevel();
        if (ci.getReturnValueZ() && level != null && level.getBlockEntity(tank.getBlockPos()) instanceof TankBlockEntity upgraded) {
            mekenthalpy$setGroupHolding(upgraded, previous.get());
        }
    }

    @Unique
    private static void mekenthalpy$setGroupHolding(TankBlockEntity tank, ItemEnchantments enchantments) {
        var level = tank.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        var primary = tank.getPrimary().orElse(tank);
        for (int i = 0; i < primary.getHeight(); i++) {
            if (level.getBlockEntity(primary.getBlockPos().above(i)) instanceof TankBlockEntity member
                    && member.getPrimary().orElse(member) == primary) {
                SophisticatedHolding.setEnchantments(member, enchantments);
            }
        }
    }
}
