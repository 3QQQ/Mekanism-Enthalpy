package dev.mekenthalpy.material;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

final class FuelBlockItem extends BlockItem {
    private final int burnTicks;

    FuelBlockItem(Block block, int burnTicks) {
        super(block, new Properties());
        this.burnTicks = burnTicks;
    }

    @Override
    public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> type) {
        return burnTicks;
    }
}
