package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.data.CopyStorageDataFunction", remap = false)
abstract class SophisticatedStorageDropMixin {
    @ModifyReturnValue(method = "apply(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/storage/loot/LootContext;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"))
    private ItemStack mekenthalpy$preserveStorageHolding(ItemStack drop, ItemStack input, LootContext loot) {
        var tile = loot.getParamOrNull(LootContextParams.BLOCK_ENTITY);
        if (tile != null) {
            SophisticatedHolding.copyToItem(tile, drop);
        }
        return drop;
    }
}
