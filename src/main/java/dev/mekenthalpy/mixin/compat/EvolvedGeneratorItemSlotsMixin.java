package dev.mekenthalpy.mixin.compat;

import mekanism.api.functions.ConstantPredicates;
import mekanism.common.attachments.containers.ContainerType;
import mekanism.common.attachments.containers.item.ComponentBackedInventorySlot;
import mekanism.common.integration.energy.EnergyCompatUtils;
import mekanism.common.attachments.containers.item.ItemSlotsBuilder;
import mekanism.common.registration.impl.BlockRegistryObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "fr.iglee42.emgenerators.registries.EMGenBlocks", remap = false)
abstract class EvolvedGeneratorItemSlotsMixin {
    @Inject(method = {"registerTieredSolarGenerator", "registerTieredLunarGenerator", "registerTieredWindGenerator"}, at = @At("RETURN"))
    private static void mekenthalpy$registerCarriedBatterySlot(CallbackInfoReturnable<BlockRegistryObject<?, ?>> callback) {
        // A stored battery may already be full. Moving it with its generator must not require it to accept a charge.
        callback.getReturnValue().forItemHolder(item -> item.addAttachmentOnlyContainers(ContainerType.ITEM, () -> ItemSlotsBuilder.builder()
                .addSlot((type, owner, index) -> new ComponentBackedInventorySlot(owner, index, ConstantPredicates.alwaysTrueBi(),
                        ConstantPredicates.alwaysTrueBi(), battery -> EnergyCompatUtils.getStrictEnergyHandler(battery) != null)).build()));
    }
}
