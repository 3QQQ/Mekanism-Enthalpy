package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.adaptive.SawdustOutput;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntitySawingFactory;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.inputs.IInputHandler;
import mekanism.api.recipes.outputs.IOutputHandler;
import net.minecraft.world.item.ItemStack;
import java.util.function.BooleanSupplier;

@Mixin(value = {TileEntityPrecisionSawmill.class, TileEntitySawingFactory.class}, remap = false)
abstract class MekSawingOutputMixin {
    @ModifyArg(index = 3, method = "createNewCachedRecipe(Lmekanism/api/recipes/SawmillRecipe;I)Lmekanism/api/recipes/cache/CachedRecipe;",
            at = @At(value = "INVOKE", target = "Lmekanism/api/recipes/cache/OneInputCachedRecipe;sawing("
                    + "Lmekanism/api/recipes/SawmillRecipe;Ljava/util/function/BooleanSupplier;Lmekanism/api/recipes/inputs/IInputHandler;"
                    + "Lmekanism/api/recipes/outputs/IOutputHandler;)Lmekanism/api/recipes/cache/OneInputCachedRecipe;"))
    private IOutputHandler<SawmillRecipe.ChanceOutput> mekenthalpy$collectSawdust(SawmillRecipe recipe, BooleanSupplier errors,
            IInputHandler<ItemStack> input, IOutputHandler<SawmillRecipe.ChanceOutput> output) {
        return new SawdustOutput((TileEntityMekanism) (Object) this, recipe, output);
    }
}
