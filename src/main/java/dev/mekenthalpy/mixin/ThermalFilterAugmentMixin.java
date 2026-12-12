package dev.mekenthalpy.mixin;

import cofh.core.util.filter.EmptyFilter;
import cofh.core.util.filter.FilterHolderType;
import cofh.core.util.filter.FluidFilter;
import cofh.core.util.filter.IFilter;
import cofh.core.util.filter.IFilterableItem;
import cofh.core.util.filter.ItemFilter;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Expose the two Thermal filter augments to the stock CoFH item and fluid filter menus. */
@Pseudo
@Mixin(targets = "cofh.thermal.lib.common.item.AugmentItem", remap = false)
abstract class ThermalFilterAugmentMixin implements IFilterableItem {
    @Override
    public IFilter getFilter(ItemStack stack) {
        var part = MekThermalPart.forStack(stack);
        var tag = stack.hasTag() ? stack.getTag() : new CompoundTag();
        if (part == MekThermalPart.ITEM_FILTER) {
            return new ItemFilter(15, FilterHolderType.ITEM, 0, BlockPos.ZERO).read(tag);
        }
        if (part == MekThermalPart.FLUID_FILTER) {
            return new FluidFilter(15, FilterHolderType.ITEM, 0, BlockPos.ZERO).read(tag);
        }
        return EmptyFilter.INSTANCE;
    }

    @Override
    public void onFilterChanged(ItemStack stack) {
        // CoFH's item menus write the full filter data directly to the locked stack on close.
    }
}
