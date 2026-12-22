package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import java.util.Arrays;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.SawmillRecipe.ChanceOutput;
import mekanism.api.recipes.basic.BasicSawmillRecipe;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntitySawingFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyindustryqa")
@PrefixGameTestTemplate(false)
public final class SawingBatchCompatibilityTest {
    @GameTest(template = "phase2")
    public static void mixedRollsRespectFactoryLaneSpaceAndPayment(GameTestHelper t) {
        var pos = t.absolutePos(new BlockPos(1, 2, 1)).above(7);
        var level = t.getLevel();
        level.setBlockAndUpdate(pos, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SAWING).get().defaultBlockState());
        var factory = (TileEntitySawingFactory) level.getBlockEntity(pos);
        var recipe = (SawmillRecipe) level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:reclaiming_sawing/bamboo_mosaic"))
              .orElseThrow().value();
        factory.getEnergyContainer().setEnergy(240);
        cut(t, factory, recipe, 0, 0, 2, 0, 2, 0);
        cut(t, factory, recipe, 1, 64);
        cut(t, factory, recipe, 2, 60, 0, 2);
        t.assertTrue(factory.getEnergyContainer().isEmpty(), "Six paid cuts at 40 J");
        LogUtils.getLogger().info("MKE_SAW_BATCH lanes=4/0/2 secondary_added=4/0/2 paid=240J");
        t.succeed();
    }

    private static void cut(GameTestHelper t, TileEntitySawingFactory factory, SawmillRecipe recipe,
          int lane, int startingDust, int... samples) {
        var slots = factory.getInventorySlots(null);
        var input = slots.get(3 * lane);
        var main = slots.get(3 * lane + 1);
        var secondary = slots.get(3 * lane + 2);
        input.setStack(new ItemStack(Items.BAMBOO_MOSAIC, 4));
        secondary.setStack(MekanismItems.SAWDUST.asStack(startingDust));
        var rolls = new Rolls(samples);
        // Substitute only the chance source so that the same mix of hits and misses is repeatable on both runtimes.
        var scripted = new BasicSawmillRecipe(recipe.getInput(), rolls.getMainOutput(), rolls.getMaxSecondaryOutput(), .5) {
            @Override public ChanceOutput getOutput(ItemStack stack) { return rolls; }
        };
        var cache = factory.createNewCachedRecipe(scripted, lane);
        long before = factory.getEnergyContainer().getEnergy();
        cache.setBaselineMaxOperations(() -> 4).setRequiredTicks(() -> 1)
              .setEnergyRequirements(() -> 40L, factory.getEnergyContainer()).process();
        t.assertTrue(rolls.used == samples.length && input.getStack().getCount() == 4 - samples.length
              && main.getStack().getCount() == samples.length && secondary.getStack().getCount() == startingDust + Arrays.stream(samples).sum()
              && before - factory.getEnergyContainer().getEnergy() == 40L * samples.length, "Sawing lane " + lane);
    }

    private static final class Rolls implements ChanceOutput {
        private final int[] samples;
        private int used;

        Rolls(int[] samples) { this.samples = samples; }
        @Override public ItemStack getMainOutput() { return new ItemStack(Items.BAMBOO_SLAB); }
        @Override public ItemStack getMaxSecondaryOutput() { return MekanismItems.SAWDUST.asStack(2); }
        @Override public ItemStack getSecondaryOutput() {
            // The old handler reads the first, already determined roll.
            if (used == 0) return nextSecondaryOutput();
            return MekanismItems.SAWDUST.asStack(samples[0]);
        }
        @Override public ItemStack nextSecondaryOutput() {
            if (used >= samples.length) throw new AssertionError("Rolled for an unpaid cut");
            return MekanismItems.SAWDUST.asStack(samples[used++]);
        }
    }
}
