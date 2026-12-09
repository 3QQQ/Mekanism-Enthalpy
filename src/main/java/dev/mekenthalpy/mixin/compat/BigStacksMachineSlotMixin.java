package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BasicInventorySlot.class, remap = false)
abstract class BigStacksMachineSlotMixin {
    @Shadow @Final private int limit;

    @ModifyReturnValue(method = "getLimit", at = @At("RETURN"))
    private int mekenthalpy$allowConfiguredStacks(int original, ItemStack stack) {
        Object slot = this;
        if (limit == Item.ABSOLUTE_MAX_STACK_SIZE && !stack.isEmpty()
                && (slot instanceof InputInventorySlot || slot instanceof OutputInventorySlot)
                && ModList.get().isLoaded("bigstacks")) {
            return Math.max(original, stack.getMaxStackSize());
        }
        return original;
    }
}
