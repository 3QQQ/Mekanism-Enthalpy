package dev.mekenthalpy.tests;

import dev.mekenthalpy.duct.DuctCover;
import dev.mekenthalpy.duct.DuctCoverRecipe;
import dev.mekenthalpy.duct.Ducts;
import dev.mekenthalpy.machine.AutomationBlocks;
import dev.mekenthalpy.machine.AutomationTile;
import java.util.List;
import mekanism.common.attachments.FormulaAttachment;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyductqa")
@PrefixGameTestTemplate(false)
public final class DuctCoverCraftingTest {
    private static NonNullList<ItemStack> grid(ItemStack core) {
        var grid = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i : new int[]{1, 3, 5, 7}) grid.set(i, Ducts.COVER.toStack());
        grid.set(4, core);
        return grid;
    }

    @GameTest(template = "phase2")
    public static void oneRecipeReadsVanillaAndModdedMaterials(GameTestHelper t) {
        var level = t.getLevel();
        var registry = level.registryAccess();
        var manager = level.getRecipeManager();
        var rule = (DuctCoverRecipe) manager.byKey(DuctCoverRecipe.ID).orElseThrow().value();
        var alloyGlass = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("mekenthalpy:signalum_glass")).orElseThrow();
        for (var block : List.of(Blocks.STONE_BRICKS, Blocks.OAK_LOG, Blocks.GRASS_BLOCK, Blocks.GLASS,
              Blocks.CYAN_STAINED_GLASS, MekanismBlocks.BRONZE_BLOCK.get(), alloyGlass)) {
            var input = CraftingInput.of(3, 3, grid(new ItemStack(block)));
            var match = manager.getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
            t.assertTrue(match.id().equals(DuctCoverRecipe.ID), "One registered rule for " + block);
            var output = match.value().assemble(input, registry);
            t.assertTrue(output.getCount() == 4 && output.is(Ducts.COVER.get()) && DuctCover.material(output).is(block)
                  && match.value().getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "Material and cost " + block);
        }
        var named = new ItemStack(Blocks.STONE);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this"));
        for (var core : List.of(named, new ItemStack(Items.DIAMOND), new ItemStack(Items.WATER_BUCKET),
              new ItemStack(Blocks.STONE_SLAB), new ItemStack(Blocks.GLASS_PANE), new ItemStack(Blocks.CHEST),
              new ItemStack(Blocks.FURNACE), Ducts.ITEM.toStack())) {
            var input = CraftingInput.of(3, 3, grid(core));
            t.assertTrue(!rule.matches(input, level) && rule.assemble(input, registry).isEmpty(), "Excluded " + core);
        }
        var parts = grid(new ItemStack(Blocks.BRICKS));
        parts.set(7, ItemStack.EMPTY);
        t.assertFalse(rule.matches(CraftingInput.of(3, 3, parts), level), "Missing blank");
        parts.set(0, Ducts.COVER.toStack());
        t.assertFalse(rule.matches(CraftingInput.of(3, 3, parts), level), "Misplaced blank");
        parts.set(7, Ducts.COVER.toStack());
        t.assertFalse(rule.matches(CraftingInput.of(3, 3, parts), level), "Extra ingredient");
        parts.set(0, ItemStack.EMPTY);
        parts.set(1, DuctCover.withMaterial(Blocks.BRICKS));
        t.assertFalse(rule.matches(CraftingInput.of(3, 3, parts), level), "Finished cover as a blank");
        var decoratedBlank = Ducts.COVER.toStack();
        decoratedBlank.set(DataComponents.CUSTOM_NAME, Component.literal("Spare panels"));
        parts.set(1, decoratedBlank);
        t.assertTrue(rule.matches(CraftingInput.of(3, 3, parts), level), "A name is not a material binding");
        var missing = new net.minecraft.nbt.CompoundTag();
        missing.putString("mekenthalpy_cover_material", "missingmod:limestone");
        var orphan = Ducts.COVER.toStack();
        orphan.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(missing));
        parts.set(1, orphan);
        t.assertTrue(!rule.matches(CraftingInput.of(3, 3, parts), level)
              && ResourceLocation.parse("missingmod:limestone").equals(DuctCover.materialId(orphan)), "Missing material is retained, not a blank");
        t.assertFalse(rule.canCraftInDimensions(2, 2), "Personal crafting grid");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void twoCrafterPulsesPayTwoCoresAndEightBlanks(GameTestHelper t) {
        var level = t.getLevel();
        var pos = t.absolutePos(new BlockPos(1, 2, 1)).above(7);
        level.setBlockAndUpdate(pos.north(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.ORIENTATION, FrontAndTop.NORTH_UP));
        var crafter = (CrafterBlockEntity) level.getBlockEntity(pos);
        var out = (BarrelBlockEntity) level.getBlockEntity(pos.north());
        var stacks = grid(new ItemStack(Blocks.CYAN_STAINED_GLASS));
        for (int i = 0; i < stacks.size(); i++) if (!stacks.get(i).isEmpty()) crafter.setItem(i, stacks.get(i).copyWithCount(2));
        level.setBlockAndUpdate(pos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        t.runAfterDelay(9, () -> {
            t.assertTrue(out.getItem(0).getCount() == 4 && DuctCover.material(out.getItem(0)).is(Blocks.CYAN_STAINED_GLASS), "First pulse");
            for (int i = 0; i < stacks.size(); i++) t.assertTrue(ItemStack.matches(stacks.get(i), crafter.getItem(i)), "First payment slot " + i);
            level.removeBlock(pos.south(), false);
            t.runAfterDelay(3, () -> {
                level.setBlockAndUpdate(pos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                t.runAfterDelay(9, () -> {
                    t.assertTrue(crafter.isEmpty() && out.getItem(0).getCount() == 8 && out.getItem(1).isEmpty(), "Second payment");
                    t.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2")
    public static void encodedCoverFormulaUsesTheActualCore(GameTestHelper t) {
        var level = t.getLevel();
        var pos = t.absolutePos(new BlockPos(1, 2, 1)).above(7);
        level.setBlockAndUpdate(pos, AutomationBlocks.Variant.FABRICATOR.block().defaultBlockState());
        var machine = (AutomationTile) level.getBlockEntity(pos);
        var slots = machine.getInventorySlots(null);
        var stacks = grid(new ItemStack(Blocks.OAK_PLANKS));
        var card = MekanismItems.CRAFTING_FORMULA.asStack();
        card.set(MekanismDataComponents.FORMULA_HOLDER, new FormulaAttachment(stacks, false));
        slots.get(9).setStack(card);
        slots.get(0).setStack(Ducts.COVER.toStack(4));
        slots.get(1).setStack(new ItemStack(Blocks.OAK_PLANKS));
        machine.energy().setEnergy(3200);
        t.succeedWhen(() -> t.assertTrue(slots.get(0).isEmpty() && slots.get(1).isEmpty() && !slots.get(9).isEmpty()
              && ItemStack.matches(slots.get(10).getStack(), DuctCover.withMaterial(Blocks.OAK_PLANKS).copyWithCount(4))
              && slots.get(11).isEmpty() && machine.energy().isEmpty(), "Exact inputs, template, energy and four covers"));
    }

    private DuctCoverCraftingTest() {}
}
