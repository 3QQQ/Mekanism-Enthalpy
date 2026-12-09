package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.SolidProcessorBlocks.Variant;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.AdaptivePressingRecipes;
import dev.mekenthalpy.recipe.SolidProcessingRecipe;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class AdaptivePressingTest {
    @GameTest(template = "phase2", templateNamespace = "mekenthalpycreateqa", batch = "adaptivePacking")
    public static void redundantOperationsRemainReadableForPaidBatches(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getRecipeManager();
        var prefix = "adaptive/equivalent_press/";
        var catalog = AdaptivePressingRecipes.recipes(manager).stream()
                .filter(holder -> holder.id().getPath().startsWith(prefix))
                .collect(Collectors.toMap(holder -> holder.id().getPath().substring(prefix.length()), Function.identity()));
        test.assertTrue(catalog.size() == 4 && !catalog.get("a_feed").value().resumeOnly()
                        && catalog.get("b_duplicate").value().resumeOnly()
                        && !catalog.get("c_extended").value().resumeOnly() && !catalog.get("d_different_count").value().resumeOnly(),
                "Only the fully covered operation should stop accepting new batches");
        var old = (SolidProcessingRecipe) manager.byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpytest", prefix + "b_duplicate"))
                .orElseThrow().value();
        var codec = SolidProcessingRecipe.signatureCodecFor(SolidProcessingRecipe.Kind.PRESSING);
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        test.assertTrue(!old.resumeOnly() && codec.encodeStart(ops, old).getOrThrow()
                        .equals(codec.encodeStart(ops, catalog.get("b_duplicate").value()).getOrThrow()),
                "The duplicate keeps its exact paid recipe signature");
        test.succeed();
    }

    @GameTest(template = "phase2", templateNamespace = "mekenthalpycreateqa", batch = "adaptivePacking", timeoutTicks = 96)
    public static void reversibleCraftingRunsOncePerBatchOnSingleAndFactory(GameTestHelper test) {
        var level = test.getLevel();
        var ids = AdaptivePressingRecipes.recipes(level.getRecipeManager()).stream().map(holder -> holder.id().getPath()).toList();
        test.assertTrue(ids.contains("adaptive/press/pack_4/minecraft/nautilus_shell")
                        && ids.contains("adaptive/press/unpack/minecraft/heart_of_the_sea")
                        && ids.contains("adaptive/press/pack_9/minecraft/echo_shard")
                        && ids.contains("adaptive/press/unpack/minecraft/recovery_compass")
                        && !ids.contains("adaptive/press/pack_4/minecraft/prismarine_crystals")
                        && !ids.contains("adaptive/press/pack_4/minecraft/rabbit_foot")
                        && !ids.contains("adaptive/press/pack_9/minecraft/flint")
                        && !ids.contains("adaptive/press/unpack/minecraft/gravel"),
                "Derive only exact reversible pairs and reserve explicitly claimed molds");

        var singlePos = new BlockPos(1, 1, 1);
        var factoryPos = new BlockPos(3, 1, 1);
        test.setBlock(singlePos, Variant.PRESS.block());
        test.setBlock(factoryPos, Variant.BASIC_PRESSING.block());
        SolidProcessorTile single = test.getBlockEntity(singlePos);
        SolidProcessorTile factory = test.getBlockEntity(factoryPos);
        var one = single.getInventorySlots(null);
        var many = factory.getInventorySlots(null);
        var namedShell = new ItemStack(Items.NAUTILUS_SHELL, 4);
        namedShell.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this shell"));
        test.assertTrue(!one.getFirst().isItemValid(namedShell), "Adaptive compacting rejects modified items");

        var smallDie = EnthalpyItems.PACKING_2X2_DIE.toStack();
        smallDie.set(DataComponents.CUSTOM_NAME, Component.literal("Test die"));
        var largeDie = EnthalpyItems.PACKING_3X3_DIE.toStack();
        one.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 4));
        one.get(3).setStack(smallDie.copy());
        many.get(3).setStack(largeDie.copy());
        many.get(0).setStack(new ItemStack(Items.ECHO_SHARD, 9));
        many.get(4).setStack(new ItemStack(Items.ECHO_SHARD, 9));
        many.get(6).setStack(new ItemStack(Items.ECHO_SHARD, 8));
        single.energy().setEnergy(7 * 20);
        factory.energy().setEnergy(2 * 20 * 20);
        test.runAfterDelay(10, () -> {
            test.assertTrue(single.progressTicks(0) == 7 && single.energy().getEnergy() == 0
                            && one.get(1).isEmpty() && one.get(0).getCount() == 4,
                    "The first seven ticks must pay without consuming the inputs");
            var pos = test.absolutePos(singlePos);
            var restored = (SolidProcessorTile) BlockEntity.loadStatic(pos, single.getBlockState(),
                    single.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            test.assertTrue(restored != null && restored.progressTicks(0) == 7, "Keep the adaptive recipe signature through a save");
            level.setBlockEntity(restored);
            restored.energy().setEnergy(13 * 20);
            test.runAfterDelay(16, () -> {
                var inv = restored.getInventorySlots(null);
                test.assertTrue(inv.get(0).isEmpty() && ItemStack.matches(inv.get(1).getStack(), new ItemStack(Items.HEART_OF_THE_SEA))
                                && ItemStack.matches(smallDie, inv.get(3).getStack()) && restored.energy().getEnergy() == 0,
                        "Exactly one shell block must complete at 400 J with a reusable die");
                test.assertTrue(many.get(1).getStack().is(Items.RECOVERY_COMPASS) && many.get(5).getStack().is(Items.RECOVERY_COMPASS)
                                && many.get(0).isEmpty() && many.get(4).isEmpty() && many.get(6).getCount() == 8
                                && many.get(7).isEmpty() && ItemStack.matches(many.get(3).getStack(), largeDie)
                                && factory.energy().getEnergy() == 0,
                        "Both funded lines must pay and finish while the short line retains its inputs");
                inv.get(0).setStack(inv.get(1).getStack().copy());
                inv.get(1).setStack(ItemStack.EMPTY);
                var unpackDie = EnthalpyItems.UNPACKING_DIE.toStack();
                inv.get(3).setStack(unpackDie.copy());
                restored.energy().setEnergy(20 * 20);
                test.runAfterDelay(24, () -> {
                    test.assertTrue(ItemStack.matches(inv.get(1).getStack(), new ItemStack(Items.NAUTILUS_SHELL, 4))
                                    && inv.get(0).isEmpty() && ItemStack.matches(inv.get(3).getStack(), unpackDie)
                                    && restored.energy().getEnergy() == 0,
                            "Unpacking must return the original four shells and preserve the mold");
                    test.succeed();
                });
            });
        });
    }
}
