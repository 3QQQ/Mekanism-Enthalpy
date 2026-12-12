package dev.mekenthalpy.mixin;

import mekanism.common.item.interfaces.IItemSustainedInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

// MEK's recipe and loot code expects the generator item to carry its charge slot.
// These three Evolved items extend ItemBlockTooltip directly and omit that interface.
@Pseudo
@Mixin(targets = {"fr.iglee42.emgenerators.items.ItemBlockTieredWindGenerator",
        "fr.iglee42.emgenerators.items.ItemBlockTieredSolarGenerator",
        "fr.iglee42.emgenerators.items.ItemBlockTieredLunarGenerator"}, remap = false)
abstract class EvolvedGeneratorItemMixin implements IItemSustainedInventory {
}
