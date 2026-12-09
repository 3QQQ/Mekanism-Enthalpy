package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import java.util.List;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityItemStackToItemStackFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class EnrichmentFallbackTest {
    @GameTest(template = "phase2", batch = "enrichmentFallbacks", timeoutTicks = 220)
    public static void aComponentRecipeClaimsOnlyItsMatchingOreStack(GameTestHelper test) {
        var level = test.getLevel();
        var plain = new ItemStack(Items.ECHO_SHARD);
        var marked = plain.copy();
        var data = new CompoundTag();
        data.putString("enrichment_priority", "marked");
        marked.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        var ore = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "deepslate_cinnabar_ore")));
        var type = MekanismRecipeType.ENRICHING.get();
        var fallbackId = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "foundation/cinnabar/ore_to_mineral");
        var markedId = ResourceLocation.fromNamespaceAndPath("mekenthalpytest", "enrichment_priority/marked_echo");
        for (var input : List.of(plain, ore)) {
            var matches = type.getRecipes(level).stream().filter(holder -> holder.value().getInput().test(input)).toList();
            test.assertTrue(matches.size() == 1 && matches.getFirst().id().equals(fallbackId),
                    "The Foundation recipe must continue to cover ordinary stacks");
        }
        var special = type.getRecipes(level).stream().filter(holder -> holder.value().getInput().test(marked)).toList();
        test.assertTrue(special.size() == 1 && special.getFirst().id().equals(markedId), "The marked item must have only the dedicated route");

        var site = new BlockPos(1, 1, 1);
        test.setBlock(site, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.ENRICHING).get());
        TileEntityItemStackToItemStackFactory factory = test.getBlockEntity(site);
        var slots = factory.getInventorySlots(null);
        var material = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "cinnabar"));
        slots.get(0).setStack(plain);
        slots.get(2).setStack(marked);
        slots.get(4).setStack(ore);
        long fee = (long) factory.getTicksRequired() * factory.getEnergyContainer().getEnergyPerTick();
        factory.getEnergyContainer().setEnergy(3 * fee);
        test.runAfterDelay(208, () -> {
            test.assertTrue(ItemStack.matches(slots.get(1).getStack(), new ItemStack(material, 2))
                            && ItemStack.matches(slots.get(3).getStack(), new ItemStack(Items.LAPIS_LAZULI, 4))
                            && ItemStack.matches(slots.get(5).getStack(), new ItemStack(material, 2))
                            && slots.get(0).isEmpty() && slots.get(2).isEmpty() && slots.get(4).isEmpty()
                            && factory.getEnergyContainer().getEnergy() == 0,
                    "The three enrichment lines must finish once with their own matched outputs");
            test.succeed();
        });
    }
}
