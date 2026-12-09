package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.recipe.ReclaimingSawingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.BooleanSupplier;
import mekanism.api.functions.ConstantPredicates;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.SawmillRecipe.ChanceOutput;
import mekanism.api.recipes.cache.CachedRecipe.OperationTracker;
import mekanism.api.recipes.cache.OneInputCachedRecipe;
import mekanism.api.recipes.inputs.IInputHandler;
import mekanism.api.recipes.outputs.IOutputHandler;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Uses the original recipe identity and Mekanism's own operation and output handlers. */
public final class RecoverySawingCache extends OneInputCachedRecipe<ItemStack, ChanceOutput, SawmillRecipe> {
    public RecoverySawingCache(TileEntityMekanism tile, ReclaimingSawingRecipe recipe, BooleanSupplier recheckAllErrors,
            IInputHandler<ItemStack> inputHandler, IOutputHandler<ChanceOutput> outputHandler) {
        super(recipe, recheckAllErrors, inputHandler, NativeProcessingExperience.credit(tile, recipe.experienceHundredths(), oneCutAtATime(outputHandler)),
                recipe::getInput, input -> output(tile, recipe, input),
                ConstantPredicates.ITEM_EMPTY, ConstantPredicates.alwaysFalse());
    }

    private static ChanceOutput output(TileEntityMekanism tile, ReclaimingSawingRecipe recipe, ItemStack input) {
        if (tile.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !tile.isRemoved()
                && MachineUpgrades.stats(tile).sawdustRecovery()) {
            return recipe.recoveredOutput();
        }
        return recipe.getOutput(input);
    }

    private static IOutputHandler<ChanceOutput> oneCutAtATime(IOutputHandler<ChanceOutput> nativeOutput) {
        return new IOutputHandler<>() {
            @Override
            public void calculateOperationsCanSupport(OperationTracker tracker, ChanceOutput output) {
                nativeOutput.calculateOperationsCanSupport(tracker, output);
            }

            @Override
            public void handleOutput(ChanceOutput output, int operations) {
                if (operations <= 0) {
                    return;
                }
                // The target Mekanism version iterates secondary rolls and scales each roll by the operation count.
                // Submit one operation at a time so every roll is inserted once.
                nativeOutput.handleOutput(output, 1);
                for (int i = 1; i < operations; i++) {
                    nativeOutput.handleOutput(new NextCut(output, output.nextSecondaryOutput()), 1);
                }
            }
        };
    }

    private record NextCut(ChanceOutput original, ItemStack secondary) implements ChanceOutput {
        @Override
        public ItemStack getMainOutput() {
            return original.getMainOutput();
        }

        @Override
        public ItemStack getMaxSecondaryOutput() {
            return original.getMaxSecondaryOutput();
        }

        @Override
        public ItemStack getSecondaryOutput() {
            return secondary.copy();
        }

        @Override
        public ItemStack nextSecondaryOutput() {
            return original.nextSecondaryOutput();
        }
    }
}
