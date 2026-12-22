package dev.mekenthalpy.tests;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.moakiee.ae2lt.packaged.blockentity.PackagedPatternProviderBlockEntity;
import com.moakiee.ae2lt.packaged.logic.multiblock.MultiblockAdapterRegistry;
import com.moakiee.ae2lt.packaged.patternprovider.StablePatternProviderBlockEntity.ReturnMode;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class PackagedProcessingTest {
    private static final ResourceLocation CORE = ResourceLocation.parse("mekenthalpy:processing_packaged_core");

    private static BlockState provider(boolean extended) {
        var id = extended ? "ae2ltpp:extended_packaged_pattern_provider" : "ae2ltpp:packaged_pattern_provider";
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow().defaultBlockState();
    }

    @GameTest(template = "phase2", batch = "packagedStandard", timeoutTicks = 650)
    public static void normalProviderReturnsOnlyMud(GameTestHelper test) {
        craft(test, false);
    }

    @GameTest(template = "phase2", batch = "packagedExtended", timeoutTicks = 650)
    public static void extendedProviderReturnsOnlyMud(GameTestHelper test) {
        craft(test, true);
    }

    @GameTest(template = "phase2", batch = "packagedAccess")
    public static void aCoreAndTheActualInputFaceAreBothRequired(GameTestHelper test) {
        var pos = new BlockPos(0, 1, 0);
        test.setBlock(pos.above(), FluidTransposerBlocks.Variant.MACHINE.block());
        test.setBlock(pos, provider(false));
        var level = test.getLevel();
        FluidTransposerTile machine = test.getBlockEntity(pos.above());
        PackagedPatternProviderBlockEntity pp = test.getBlockEntity(pos);
        var input = AEItemKey.of(Items.DIRT);
        var recipe = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(input, 1)),
                List.of(new GenericStack(AEItemKey.of(Items.MUD), 1)));
        var pattern = PatternDetailsHelper.decodePattern(recipe, level);
        var target = machine.getBlockPos();
        var adapter = MultiblockAdapterRegistry.find(level, target, machine);
        test.assertTrue(adapter != null && pattern != null, "Missing packaged adapter or AE pattern");
        var binding = adapter.bind(level, target, pattern);
        test.assertTrue(binding != null && !adapter.recognizesMain(level, pp.getBlockPos(), pp), "Unrelated machines must be ignored");
        var source = IActionSource.ofMachine(pp);
        var feed = new KeyCounter();
        feed.add(input, 1);
        test.runAfterDelay(10, () -> {
            test.assertTrue(adapter.planWithBinding(level, target, pattern, new KeyCounter[]{feed}, binding.handle(), source) == null,
                    "Without the installed core no insertion plan may be created");
            var core = BuiltInRegistries.ITEM.getOptional(CORE).orElseThrow().getDefaultInstance();
            test.assertTrue(pp.getAdapterInv().insertItem(0, core, false).isEmpty(), "Core slot refused item");
            var side = RelativeSide.fromDirections(machine.getDirection(), Direction.DOWN);
            var config = machine.getConfig().getConfig(TransmissionType.ITEM);
            config.setDataType(DataType.OUTPUT, side);
            machine.getConfig().sideChanged(TransmissionType.ITEM, side);
            var plan = adapter.planWithBinding(level, target, pattern, new KeyCounter[]{feed}, binding.handle(), source);
            test.assertTrue(plan != null && plan.targets().size() == 1 && plan.targets().getFirst().face() == Direction.DOWN,
                    "The only candidate is the face adjacent to the provider");
            var result = com.moakiee.ae2lt.packaged.logic.multiblock.DispatchExecutor.execute(plan, source,
                    unused -> test.fail("A rejected simulation must not transfer materials"));
            test.assertTrue(!result.success() && machine.getInventorySlots(null).stream().allMatch(slot -> slot.isEmpty()),
                    "An output-only face must reject input without changing inventory");
            test.succeed();
        });
    }

    private static void craft(GameTestHelper test, boolean extended) {
        // Leave MKE auto-ejection off to exercise the provider's real output filter.
        Ae2GroupedInputTest.craftMud(test, provider(extended), false, be -> {
            var pp = (PackagedPatternProviderBlockEntity) be;
            var core = BuiltInRegistries.ITEM.getOptional(CORE).orElseThrow().getDefaultInstance();
            test.assertTrue(test.getLevel().getRecipeManager().byKey(CORE).isPresent(), "Missing conditional core recipe");
            test.assertTrue(pp.getAdapterInv().insertItem(0, core, false).isEmpty()
                    && pp.getInstalledAdapterStack().is(core.getItem()), "Cannot insert the MKE core");
            pp.setReturnMode(ReturnMode.AUTO);
        });
    }

    @GameTest(template = "phase2", batch = "packagedArcane", timeoutTicks = 120)
    public static void arcaneProviderDeliversBookMaterialAndExperienceThroughOneFace(GameTestHelper test) {
        var pos = new BlockPos(0, 1, 0);
        test.setBlock(pos.above(), dev.mekenthalpy.machine.AutomationBlocks.Variant.ARCANE.block());
        test.setBlock(pos, provider(false));
        var level = test.getLevel();
        dev.mekenthalpy.machine.AutomationTile machine = test.getBlockEntity(pos.above());
        PackagedPatternProviderBlockEntity pp = test.getBlockEntity(pos);
        var recipe = (dev.mekenthalpy.recipe.ArcaneRecipe) level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:arcane_infusing/holding")).orElseThrow().value();
        var reagent = recipe.reagent().ingredient().getItems()[0];
        var book = AEItemKey.of(Items.BOOK);
        var material = AEItemKey.of(reagent);
        var fluid = appeng.api.stacks.AEFluidKey.of(recipe.liquid());
        var product = AEItemKey.of(recipe.result());
        var encoded = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(book, 1),
              new GenericStack(material, recipe.reagent().count()), new GenericStack(fluid, recipe.liquid().getAmount())),
              List.of(new GenericStack(product, 1)));
        var pattern = PatternDetailsHelper.decodePattern(encoded, level);
        var adapter = MultiblockAdapterRegistry.find(level, machine.getBlockPos(), machine);
        test.assertTrue(adapter != null && pattern != null, "Arcane core binding");
        var binding = adapter.bind(level, machine.getBlockPos(), pattern);
        test.assertTrue(binding != null, "Arcane recipe must bind");
        var side = RelativeSide.fromDirections(machine.getDirection(), Direction.DOWN);
        machine.getConfig().getConfig(TransmissionType.ITEM).setDataType(DataType.INPUT_OUTPUT, side);
        machine.getConfig().sideChanged(TransmissionType.ITEM, side);
        machine.getConfig().getConfig(TransmissionType.ITEM).setEjecting(false);
        machine.getConfig().getConfig(TransmissionType.FLUID).setDataType(DataType.INPUT, side);
        machine.getConfig().sideChanged(TransmissionType.FLUID, side);
        machine.energy().setEnergy(150000);
        var core = BuiltInRegistries.ITEM.getOptional(CORE).orElseThrow().getDefaultInstance();
        test.assertTrue(pp.getAdapterInv().insertItem(0, core, false).isEmpty(), "Core insertion");
        test.runAfterDelay(10, () -> {
            var source = IActionSource.ofMachine(pp);
            var b = new KeyCounter(); b.add(book, 1);
            var m = new KeyCounter(); m.add(material, recipe.reagent().count());
            var f = new KeyCounter(); f.add(fluid, recipe.liquid().getAmount());
            var plan = adapter.planWithBinding(level, machine.getBlockPos(), pattern, new KeyCounter[]{b,m,f}, binding.handle(), source);
            test.assertTrue(plan != null && plan.targets().size() == 1, "Arcane combined input plan");
            var dispatched = com.moakiee.ae2lt.packaged.logic.multiblock.DispatchExecutor.execute(plan, source, unused -> {});
            test.assertTrue(dispatched.success(), "Arcane dispatch failed");
            test.runAfterDelay(8, () -> {
                var output = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, machine.getBlockPos(), Direction.DOWN);
                test.assertTrue(output != null && net.minecraft.world.item.ItemStack.matches(output.extractItem(2,1,false), recipe.result())
                      && machine.energy().getEnergy() == 34800 && machine.tank().isEmpty(), "Arcane result or payment");
                test.succeed();
            });
        });
    }
}
