package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.GeneratorUpgradeData;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.HoldingSupport;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"mekanism.common.item.ItemTierInstaller", "com.jerry.mekanism_extras.common.item.ExtraItemTierInstaller",
        "fr.iglee42.evolvedmekanism.items.ItemMaxTierInstaller"}, remap = false)
abstract class MekTierInstallerMixin {
    @Inject(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/interfaces/ITierUpgradable;getUpgradeData()Lmekanism/common/upgrade/IUpgradeData;"),
            cancellable = true)
    private void mekenthalpy$checkGeneratorLinks(UseOnContext use, CallbackInfoReturnable<InteractionResult> callback) {
        if (GeneratorUpgradeData.incomplete(use.getLevel(), use.getClickedPos())) {
            callback.setReturnValue(InteractionResult.FAIL);
        }
    }

    @ModifyVariable(method = {"useOn", "m_6225_"}, at = @At("STORE"), ordinal = 0)
    private IUpgradeData mekenthalpy$captureGenerator(IUpgradeData original, UseOnContext use) {
        return use.getLevel().getBlockEntity(use.getClickedPos()) instanceof TileEntityMekanism tile
                ? GeneratorUpgradeData.capture(tile, original) : original;
    }

    @Redirect(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;parseUpgradeData(Lmekanism/common/upgrade/IUpgradeData;)V"))
    private void mekenthalpy$restoreGenerator(TileEntityMekanism tile, IUpgradeData data) {
        if (data instanceof GeneratorUpgradeData generator) {
            generator.restore(tile);
        } else {
            tile.parseUpgradeData(data);
        }
    }

    @Group(name = "replaceMachine", min = 1, max = 1)
    @Redirect(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 0)
    private boolean mekenthalpy$replaceNamed(Level level, BlockPos pos, BlockState state, UseOnContext use) {
        return mekenthalpy$replaceMachine(level, pos, state, use);
    }

    @Group(name = "replaceMachine", min = 1, max = 1)
    @Redirect(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;m_46597_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 0)
    private boolean mekenthalpy$replaceSrg(Level level, BlockPos pos, BlockState state, UseOnContext use) {
        return mekenthalpy$replaceMachine(level, pos, state, use);
    }

    @Unique
    private static boolean mekenthalpy$replaceMachine(Level level, BlockPos pos, BlockState state, UseOnContext use) {
        var original = level.getBlockEntity(pos);
        int holding = HoldingSupport.level(original);
        if (holding > 0 && MekComponentHost.storageKind(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.getBlock()))
                != MekComponentHost.find(original)) {
            return false;
        }
        var source = MachineParts.get(original);
        if (source == null || source.kind() != MachineParts.Kind.MEKANISM || !source.hasUpgradeData()) {
            boolean changed = level.setBlockAndUpdate(pos, state);
            if (changed && holding > 0) {
                HoldingSupport.place(level.getBlockEntity(pos), holding);
            }
            return changed;
        }
        var snapshot = source.serializeNBT();
        if (!level.setBlockAndUpdate(pos, state)) {
            return false;
        }
        if (holding > 0) {
            HoldingSupport.place(level.getBlockEntity(pos), holding);
        }
        var target = MachineParts.get(level.getBlockEntity(pos));
        if (target == source) {
            return true;
        }
        if (target != null && target.kind() == MachineParts.Kind.MEKANISM) {
            // Restore capacity before the tier installer reloads Mekanism's storage data.
            target.readUpgradeSnapshot(snapshot);
        }
        for (int slot = 0; slot < source.trackedSockets(); slot++) {
            if (target != null && target.kind() == MachineParts.Kind.MEKANISM && !target.copyAt(slot).isEmpty()) {
                continue;
            }
            var part = source.copyAt(slot);
            if (!part.isEmpty()) {
                var player = use.getPlayer();
                if (player == null) {
                    Block.popResource(level, pos, part);
                } else {
                    player.getInventory().placeItemBackInInventory(part);
                }
            }
        }
        return true;
    }
}

