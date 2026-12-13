package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.item.Holding;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Pseudo
@Mixin(targets = {"com.wintercogs.ae2omnicells.common.items.AEUniversalCellItem",
        "cn.dancingsnow.neoecoae.integration.ae2omnicells.item.ECOUniversalStorageCellItem"}, remap = false)
abstract class OmniTooltipHoldingMixin {
    @ModifyArgs(method = "appendHoverText", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/wintercogs/ae2omnicells/common/me/localization/AEUniversalTooltips;bytesUsed(JJ)Lnet/minecraft/network/chat/Component;"))
    private void mekenthalpy$showBytes(Args args, ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (Holding.canEnchantAe2Cell(stack)) args.set(1, Holding.capacity(stack, (long) args.get(1)));
    }
}
