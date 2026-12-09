package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.GeneratorCrafting;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.math.MathUtils;
import mekanism.common.recipe.upgrade.MekanismShapedRecipe;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.util.StorageUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MekanismShapedRecipe.class, remap = false)
abstract class NativeStorageCraftingMixin {
    @ModifyExpressionValue(method = "assemble", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;copy()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack mekenthalpy$transferStoragePartsBeforeResources(ItemStack output, CraftingInput input) {
        ItemStack source = NativeStorageHolding.upgradeInput(input, output);
        if (!source.isEmpty()) {
            var enchantments = source.get(DataComponents.ENCHANTMENTS);
            if (enchantments != null && !enchantments.isEmpty()) {
                EnchantmentHelper.updateEnchantments(output, result -> enchantments.entrySet()
                        .forEach(entry -> result.upgrade(entry.getKey(), entry.getIntValue())));
            }
            MachineUpgrades.copyCarriedParts(source, output);
            // Mekanism's lock recipe data only recognizes its own bin item class. Extras uses a sibling class.
            if (NativeStorageHolding.kind(output.getItem()) == NativeStorageHolding.Kind.BIN) {
                var lock = source.get(MekanismDataComponents.LOCK);
                if (lock != null) output.set(MekanismDataComponents.LOCK, lock);
            }
        }
        return output;
    }

    @ModifyReturnValue(method = "assemble", at = @At("RETURN"))
    private ItemStack mekenthalpy$protectStorageUpgrade(ItemStack output, CraftingInput input) {
        var creativeStorage = NativeStorageHolding.creativeStorageKind(output.getItem());
        if (creativeStorage != null) {
            for (int slot = 0; slot < input.size(); slot++) {
                var candidate = input.getItem(slot);
                if (NativeStorageHolding.kind(candidate.getItem()) == creativeStorage && (MachineUpgrades.hasCarriedParts(candidate)
                        || Holding.present(candidate.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)))) return ItemStack.EMPTY;
            }
        }
        if (!NativeStorageHolding.supportsEnergyCube(output.getItem()) || NativeStorageHolding.upgradeInput(input, output).isEmpty()) {
            return GeneratorCrafting.preserve(input, output);
        }
        long incoming = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            var attachment = input.getItem(slot).get(MekanismDataComponents.ATTACHED_ENERGY.get());
            if (attachment != null) {
                for (long energy : attachment.containers()) {
                    incoming = MathUtils.addClamped(incoming, energy);
                }
            }
        }
        var container = StorageUtils.getEnergyContainer(output, 0);
        return container != null && container.getEnergy() < incoming ? ItemStack.EMPTY : output;
    }
}
