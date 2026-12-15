package dev.mekenthalpy.mixin.compat;

import com.mojang.logging.LogUtils;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A reusable installed mold leaves just the two fluids in a processing pattern. */
@Pseudo
@Mixin(targets = "com.beipuo.mekenergistics.blockentity.compat.eme.machine.MeSolidifierBlockEntity", remap = false)
abstract class MeSolidifierInputMixin {
    @Inject(method = "getPatternInputLayout", at = @At("RETURN"), cancellable = true, require = 0)
    private void mekenthalpy$routeSolidifierInputs(CallbackInfoReturnable<Object> cir) {
        var layout = cir.getReturnValue();
        if (layout == null) return;
        try {
            // The addon caches this layout. Keep its own ports and transactional router for both full and preloaded patterns.
            var type = layout.getClass();
            if (type.getMethod("lanes").invoke(layout) instanceof List<?> lanes && lanes.size() == 3
                    && lanes.get(0) instanceof List<?> items && items.size() == 1
                    && lanes.get(1) instanceof List<?> tanks && tanks.size() == 2 && tanks.equals(lanes.get(2))) {
                var ports = List.of(items.getFirst(), tanks.getFirst(), tanks.getLast());
                cir.setReturnValue(type.getMethod("unordered", List.class).invoke(null, ports));
            }
        } catch (ReflectiveOperationException | LinkageError ex) {
            LogUtils.getLogger().warn("Keeping the original ME solidifier input layout", ex);
        }
    }
}
