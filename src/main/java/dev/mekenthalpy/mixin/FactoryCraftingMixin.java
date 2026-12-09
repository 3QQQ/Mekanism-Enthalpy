package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.machine.SolidProcessorTile;
import java.util.ArrayList;
import java.util.Collections;
import mekanism.common.attachments.containers.fluid.AttachedFluids;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.recipe.upgrade.MekanismShapedRecipe;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.EntityBlock;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = MekanismShapedRecipe.class, remap = false)
abstract class FactoryCraftingMixin {
    @WrapMethod(method = "assemble")
    private ItemStack mekenthalpy$upgradeCarriedFactory(CraftingInput input, HolderLookup.Provider registries, Operation<ItemStack> original) {
        ItemStack result = ((MekanismShapedRecipe) (Object) this).getResultItem(registries);
        if (input.width() != 3 || input.height() != 3 || !(result.getItem() instanceof BlockItem product)
                || !BuiltInRegistries.BLOCK.getKey(product.getBlock()).getNamespace().equals(Enthalpy.MOD_ID)) {
            return original.call(input, registries);
        }
        var destination = product.getBlock().defaultBlockState();
        var tier = Attribute.get(destination, AttributeTier.class);
        ItemStack source = input.getItem(1, 1);
        if (tier == null || !(tier.tier() instanceof FactoryTier factoryTier) || !(source.getItem() instanceof BlockItem previous)
                || !(product.getBlock() instanceof EntityBlock destinationBlock)) {
            return original.call(input, registries);
        }
        var base = previous.getBlock().defaultBlockState();
        var upgrade = Attribute.get(base, AttributeUpgradeable.class);
        if (upgrade == null || upgrade.upgradeResult(base, factoryTier.getBaseTier()).getBlock() != product.getBlock()) {
            return original.call(input, registries);
        }
        if (source.isComponentsPatchEmpty()) {
            return result.copy();
        }
        if (result.getCount() != 1 || source.has(DataComponents.BLOCK_ENTITY_DATA)) {
            return ItemStack.EMPTY;
        }

        ItemStack output = result.copy();
        output.applyComponents(source.getComponentsPatch());
        var items = source.get(MekanismDataComponents.ATTACHED_ITEMS);
        var fluids = source.get(MekanismDataComponents.ATTACHED_FLUIDS);
        if (items == null && fluids == null) {
            return output;
        }
        // Mekanism only applies attachments whose sizes match the placed block's layout.
        if (!(destinationBlock.newBlockEntity(BlockPos.ZERO, destination) instanceof TileEntityMekanism layout)) {
            return ItemStack.EMPTY;
        }
        if (items != null) {
            int size = layout.getInventorySlots(null).size();
            int shared = mekenthalpy$trailingSlots(layout);
            var existing = items.containers();
            if (existing.size() < shared || existing.size() > size) {
                return ItemStack.EMPTY;
            }
            int shiftAt = existing.size() - shared;
            var contents = new ArrayList<>(Collections.nCopies(size, ItemStack.EMPTY));
            for (int slot = 0; slot < existing.size(); slot++) {
                int target = slot < shiftAt ? slot : size - shared + slot - shiftAt;
                contents.set(target, existing.get(slot).copy());
            }
            output.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(contents));
        }
        if (fluids != null) {
            int size = layout.getFluidTanks(null).size();
            if (fluids.size() > size) {
                return ItemStack.EMPTY;
            }
            var contents = new ArrayList<>(Collections.nCopies(size, FluidStack.EMPTY));
            for (int tank = 0; tank < fluids.size(); tank++) {
                contents.set(tank, fluids.containers().get(tank).copy());
            }
            output.set(MekanismDataComponents.ATTACHED_FLUIDS, new AttachedFluids(contents));
        }
        return output;
    }

    @Unique
    private static int mekenthalpy$trailingSlots(TileEntityMekanism layout) {
        if (layout instanceof InductionReclaimerTile || layout instanceof OrganicInfuserTile) {
            return 2;
        }
        return layout instanceof SolidProcessorTile tile && tile.variant().kind().hasExtraOutput() ? 1 : 0;
    }
}
