package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity", remap = false)
abstract class SophisticatedStorageEntityMixin implements SophisticatedHolding.BlockStorage {
    @Shadow @Final private StorageWrapper storageWrapper;
    @Unique private ItemEnchantments mekenthalpy$observedHolding = ItemEnchantments.EMPTY;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$bindStorageEnchantments(CallbackInfo ci) {
        ((SophisticatedHolding.Wrapper) storageWrapper).mekenthalpy$bindHolding(() -> SophisticatedHolding.enchantments((BlockEntity) (Object) this));
    }

    @Override
    public void mekenthalpy$refreshHolding() {
        var tile = (BlockEntity) (Object) this;
        var current = SophisticatedHolding.enchantments(tile);
        if (current.equals(mekenthalpy$observedHolding)) {
            return;
        }
        // Normal construction and item placement can initialize the inventory before its components arrive.
        mekenthalpy$observedHolding = current;
        ((SophisticatedHolding.Wrapper) storageWrapper).mekenthalpy$refreshHoldingLimit();
        var level = tile.getLevel();
        if (level != null && !level.isClientSide() && !tile.isRemoved()) {
            tile.setChanged();
            var state = tile.getBlockState();
            level.sendBlockUpdated(tile.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void mekenthalpy$syncHolding(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> cir) {
        var enchantments = SophisticatedHolding.enchantments((BlockEntity) (Object) this);
        if (!Holding.present(enchantments)) {
            return;
        }
        var tag = cir.getReturnValue();
        var components = tag.getCompound("components");
        ItemEnchantments.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), enchantments)
                .result().ifPresent(value -> {
                    components.put("minecraft:enchantments", value);
                    tag.put("components", components);
                });
    }

    @Inject(method = "onDataPacket", at = @At("RETURN"))
    private void mekenthalpy$readSyncedHolding(Connection connection, ClientboundBlockEntityDataPacket packet,
                                               HolderLookup.Provider registries, CallbackInfo ci) {
        var tile = (BlockEntity) (Object) this;
        var value = packet.getTag().getCompound("components").get("minecraft:enchantments");
        if (value != null) {
            ItemEnchantments.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), value)
                    .result().ifPresent(enchantments -> SophisticatedHolding.setEnchantments(tile, enchantments));
        } else if (Holding.present(SophisticatedHolding.enchantments(tile))) {
            SophisticatedHolding.setEnchantments(tile, ItemEnchantments.EMPTY);
        }
    }
}
