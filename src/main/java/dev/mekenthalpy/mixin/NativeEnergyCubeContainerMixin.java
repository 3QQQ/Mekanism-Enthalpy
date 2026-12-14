package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeCubeEnergy;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.LongSupplier;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.capabilities.energy.EnergyCubeEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = EnergyCubeEnergyContainer.class,
        targets = "com.jerry.mekextras.common.capabilities.energy.ExtraEnergyCubeEnergyContainer", remap = false)
abstract class NativeEnergyCubeContainerMixin extends BasicEnergyContainer implements NativeCubeEnergy {
    @Shadow(remap = false) @Final private LongSupplier rate;
    @Unique
    private TileEntityMekanism mekenthalpy$cube;
    @Unique
    private long mekenthalpy$clientCapacity;
    @Unique
    private long mekenthalpy$clientRate;
    @Unique
    private boolean mekenthalpy$restoring;

    protected NativeEnergyCubeContainerMixin() {
        super(1, ConstantPredicates.alwaysTrue(), ConstantPredicates.alwaysTrue(), null);
    }

    @Override
    public void bind(TileEntityMekanism cube) {
        mekenthalpy$cube = cube;
    }

    @Override
    public long getMaxEnergy() {
        long nativeCapacity = nativeCapacity();
        if (mekenthalpy$onServer()) {
            long upgraded = MachineUpgrades.stats(mekenthalpy$cube).energyCapacity(nativeCapacity);
            return Holding.capacity(NativeStorageHolding.enchantments(mekenthalpy$cube), upgraded);
        }
        return mekenthalpy$onClient() && mekenthalpy$clientCapacity > 0 ? mekenthalpy$clientCapacity : nativeCapacity;
    }

    @Override
    public long nativeCapacity() {
        return super.getMaxEnergy();
    }

    @Override
    public long getNeeded() {
        return Math.max(0, super.getNeeded());
    }

    @Override
    protected long clampEnergy(long amount) {
        return mekenthalpy$cube != null && (mekenthalpy$restoring || mekenthalpy$onClient() || amount <= getEnergy())
                ? amount : super.clampEnergy(amount);
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag data) {
        mekenthalpy$restoring = true;
        try {
            super.deserializeNBT(provider, data);
        } finally {
            mekenthalpy$restoring = false;
        }
    }

    @Override
    public void restoreEnergy(long energy) {
        mekenthalpy$restoring = true;
        try {
            setEnergy(energy);
        } finally {
            mekenthalpy$restoring = false;
        }
    }

    @ModifyReturnValue(method = {"getInsertRate", "getExtractRate"}, at = @At("RETURN"))
    private long mekenthalpy$scaleInternalTransfer(long rate) {
        return rate == Long.MAX_VALUE ? rate : outputRate(rate);
    }

    @Override
    public long outputRate(long nativeRate) {
        if (mekenthalpy$onServer()) {
            long upgraded = MachineUpgrades.stats(mekenthalpy$cube).energyTransfer(nativeRate);
            return Holding.capacity(NativeStorageHolding.enchantments(mekenthalpy$cube), upgraded);
        }
        return mekenthalpy$onClient() && mekenthalpy$clientRate > 0 ? mekenthalpy$clientRate : nativeRate;
    }

    @Override
    public void trackCapacity(MekanismContainer menu) {
        if (mekenthalpy$cube != null) {
            menu.track(SyncableLong.create(this::getMaxEnergy, capacity -> mekenthalpy$clientCapacity = capacity));
            menu.track(SyncableLong.create(() -> outputRate(rate.getAsLong()), value -> mekenthalpy$clientRate = value));
        }
    }

    @Unique
    private boolean mekenthalpy$onServer() {
        return mekenthalpy$cube != null && mekenthalpy$cube.getLevel() instanceof ServerLevel level
                && level.getServer().isSameThread() && !mekenthalpy$cube.isRemoved();
    }

    @Unique
    private boolean mekenthalpy$onClient() {
        return mekenthalpy$cube != null && mekenthalpy$cube.getLevel() != null && mekenthalpy$cube.getLevel().isClientSide();
    }
}
