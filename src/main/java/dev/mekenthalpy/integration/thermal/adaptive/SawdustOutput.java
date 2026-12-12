package dev.mekenthalpy.integration.thermal.adaptive;

import dev.mekenthalpy.integration.thermal.MachineParts;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.SawmillRecipe.ChanceOutput;
import mekanism.api.recipes.cache.CachedRecipe.OperationTracker;
import mekanism.api.recipes.outputs.IOutputHandler;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.item.ItemStack;

public record SawdustOutput(TileEntityMekanism machine, SawmillRecipe recipe,
                            IOutputHandler<ChanceOutput> target) implements IOutputHandler<ChanceOutput> {
    @Override
    public void calculateOperationsCanSupport(OperationTracker tracker, ChanceOutput output) {
        // MEK must reserve enough room for the largest possible secondary before charging the batch.
        target.calculateOperationsCanSupport(tracker, output);
    }

    @Override
    public void handleOutput(ChanceOutput output, int operations) {
        if (operations <= 0) {
            return;
        }
        var parts = MachineParts.get(machine);
        boolean recover = parts != null && parts.sawdustRecovery() && output.getMaxSecondaryOutput().is(MekanismItems.SAWDUST.get());
        if (!recover && !(recipe instanceof AdaptiveSawingRecipe)) {
            target.handleOutput(output, operations);
            return;
        }
        for (int n = 0; n < operations; n++) {
            var secondary = recover ? output.getMaxSecondaryOutput() : n == 0 ? output.getSecondaryOutput() : output.nextSecondaryOutput();
            target.handleOutput(new Cut(recipe, output, secondary), 1);
        }
    }

    private static final class Cut extends ChanceOutput {
        private final ChanceOutput original;
        private final ItemStack secondary;

        Cut(SawmillRecipe recipe, ChanceOutput original, ItemStack secondary) {
            recipe.super(0);
            this.original = original;
            this.secondary = secondary.copy();
        }

        @Override public ItemStack getMainOutput() { return original.getMainOutput(); }
        @Override public ItemStack getMaxSecondaryOutput() { return original.getMaxSecondaryOutput(); }
        @Override public ItemStack getSecondaryOutput() { return secondary.copy(); }
        @Override public ItemStack nextSecondaryOutput() { return secondary.copy(); }
    }
}
