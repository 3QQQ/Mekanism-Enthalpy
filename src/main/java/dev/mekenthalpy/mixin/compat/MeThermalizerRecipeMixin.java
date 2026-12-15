package dev.mekenthalpy.mixin.compat;

import java.lang.reflect.InvocationTargetException;
import mekanism.api.recipes.ItemStackToFluidRecipe;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mek Energistics 3.0.7's bridge casts to the old MEK recipe before reaching Evolved's heat-only melter. */
@Pseudo
@Mixin(targets = "com.beipuo.mekenergistics.blockentity.compat.eme.machine.MeThermalizerBlockEntity", remap = false)
abstract class MeThermalizerRecipeMixin {
    @Inject(method = "createNewCachedRecipe(Lmekanism/api/recipes/MekanismRecipe;I)Lmekanism/api/recipes/cache/CachedRecipe;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void mekenthalpy$meltingRecipe(MekanismRecipe<?> recipe, int index, CallbackInfoReturnable<CachedRecipe<?>> cir) {
        if (recipe instanceof ItemStackToFluidRecipe) return;
        var parent = getClass().getSuperclass();
        if (!parent.getName().equals("fr.iglee42.evolvedmekanism.tiles.machine.TileEntityMelter")) return;
        try {
            var melting = Class.forName("fr.iglee42.evolvedmekanism.recipes.MeltingRecipe", false, parent.getClassLoader());
            if (melting.isInstance(recipe)) {
                // Use Evolved's typed method, which owns the temperature check, input, progress and output.
                var factory = parent.getMethod("createNewCachedRecipe", melting, int.class);
                cir.setReturnValue((CachedRecipe<?>) factory.invoke(this, recipe, index));
            }
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            // Different Evolved API, leave the addon's own bridge alone.
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("Cannot create the ME thermalizer recipe cache", ex);
        }
    }
}
