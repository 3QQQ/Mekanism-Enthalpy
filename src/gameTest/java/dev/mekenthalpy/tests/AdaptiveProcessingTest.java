package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.recipe.AdaptiveProcessingRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class AdaptiveProcessingTest {
    @GameTest(template = "phase2", templateNamespace = "mekenthalpycreateqa", batch = "adaptiveRecipes", timeoutTicks = 100)
    public static void factoryPreservesNativeCountsAndHonorsExplicitClaims(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Variant.BASIC_PULVERIZING.block());
        InductionReclaimerTile tile = test.getBlockEntity(pos);
        var slots = tile.getInventorySlots(null);
        var fallback = AdaptiveProcessingRecipes.recipes(test.getLevel().getRecipeManager(), true).stream()
                .filter(holder -> holder.id().getPath().equals("adaptive/crushing/mekenthalpytest/adaptive/crushing"))
                .findFirst().orElseThrow().value();
        test.assertTrue(fallback.scrap().count() == 2 && !fallback.scrap().ingredient().test(new ItemStack(Items.HEAVY_CORE)),
                "An explicit recipe reserves just its member of the source tag, including when its input count is short");
        var exact = AdaptiveProcessingRecipes.recipes(test.getLevel().getRecipeManager(), true).stream()
                .filter(holder -> holder.id().getPath().equals("adaptive/crushing/mekenthalpytest/adaptive/component_crushing"))
                .findFirst().orElseThrow().value().scrap();
        var marked = new ItemStack(Items.RECOVERY_COMPASS);
        var data = new net.minecraft.nbt.CompoundTag();
        data.putString("approved", "adaptive");
        marked.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data));
        test.assertTrue(exact.test(marked) && !exact.test(new ItemStack(Items.RECOVERY_COMPASS)),
                "Only the marked compass should match the component-sensitive source");
        slots.get(0).setStack(new ItemStack(Items.HEART_OF_THE_SEA, 2));
        slots.get(5).setStack(new ItemStack(Items.HEAVY_CORE, 3));
        slots.get(9).setStack(new ItemStack(Items.HEAVY_CORE, 2));
        long fee = (long) fallback.ticks() * fallback.energyPerTick() + 5 * 17;
        tile.energy().setEnergy(fee);
        test.runAfterDelay(fallback.ticks() + 4, () -> {
            var out = slots.get(2).getStack();
            test.assertTrue(out.is(Items.AMETHYST_SHARD) && out.getCount() == 3 && out.has(DataComponents.CUSTOM_DATA)
                            && slots.get(7).getStack().is(Items.EMERALD) && slots.get(11).isEmpty()
                            && slots.get(0).isEmpty() && slots.get(5).isEmpty() && slots.get(9).getCount() == 2
                            && tile.energy().getEnergy() == 0,
                    "Each factory line must charge its exact fee and retain the source output components");
            test.succeed();
        });
    }
}
