package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.menu.RockMelterMenu;
import dev.mekenthalpy.recipe.AdaptiveMetalworkingRecipes;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyforgeboundqa")
@PrefixGameTestTemplate(false)
public final class AdaptiveMetalworkingTest {
    private static final String PREFIX = "adaptive/metalworks/";
    private static final String PROVIDER = "productivemetalworks";

    @GameTest(template = "phase2", batch = "adaptiveMetalworking", timeoutTicks = 360)
    public static void nativeIronRunsThroughMelterPipeAndReusableCast(GameTestHelper test) {
        var manager = test.getLevel().getRecipeManager();
        var melting = AdaptiveMetalworkingRecipes.melting(manager);
        var casting = AdaptiveMetalworkingRecipes.casting(manager);
        if (!ModList.get().isLoaded(PROVIDER)) {
            test.assertTrue(melting.stream().noneMatch(holder -> holder.id().getPath().startsWith(PREFIX))
                            && casting.stream().noneMatch(holder -> holder.id().getPath().startsWith(PREFIX)),
                    "Foreign recipes must be optional");
            test.succeed();
            return;
        }
        test.assertTrue(melting.stream().anyMatch(holder -> holder.id().getPath().equals(PREFIX + "melting/productivemetalworks/melting/ingots/iron"))
                        && melting.stream().noneMatch(holder -> holder.id().getPath().endsWith("/melting/glass")
                                || holder.id().getPath().endsWith("/multiple_liquids") || holder.id().getPath().endsWith("/controlled_temperature")),
                "Import ordinary single-fluid melting and keep thermal or multi-fluid conditions intact");

        var facing = Direction.NORTH;
        var outputSide = RelativeSide.RIGHT.getDirection(facing);
        var start = new BlockPos(3, 1, 1);
        var pipePos = start.relative(outputSide);
        var target = pipePos.relative(outputSide);
        test.setBlock(start, RockMelterBlocks.Variant.MACHINE.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        test.setBlock(target, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, outputSide));
        test.setBlock(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get());
        RockMelterTile melter = test.getBlockEntity(start);
        if (ModList.get().isLoaded("forgebound")) {
            chooseMetalworks(test, melter);
        }
        TileEntityMechanicalPipe pipe = test.getBlockEntity(pipePos);
        ColdFormerTile former = test.getBlockEntity(target);
        pipe.getTransmitter().setConnectionTypeRaw(outputSide.getOpposite(), ConnectionType.PULL);
        var ingotCast = new ItemStack(BuiltInRegistries.ITEM.getOptional(id("ingot_cast")).orElseThrow());
        ingotCast.set(DataComponents.CUSTOM_NAME, Component.literal("Reuse this cast"));
        former.getInventorySlots(null).getFirst().setStack(ingotCast.copy());
        melter.getInventorySlots(null).get(1).setStack(new ItemStack(Items.IRON_INGOT));
        melter.energy().setEnergy(8_000);
        former.energy().setEnergy(1_250);

        test.startSequence().thenWaitUntil(() -> test.assertTrue(former.getInventorySlots(null).get(1).getStack().is(Items.IRON_INGOT),
                "Expected the native iron recipe through a pipe. Melter: " + melter.outputTank(0).getFluid()
                        + ", pipe: " + pipe.getTransmitter().getBufferWithFallback() + ", former: " + former.liquid().getFluid()))
                .thenExecute(() -> {
                    test.assertTrue(ItemStack.matches(former.getInventorySlots(null).getFirst().getStack(), ingotCast)
                                    && former.getInventorySlots(null).get(1).getCount() == 1 && former.liquid().isEmpty()
                                    && melter.getInventorySlots(null).get(1).isEmpty() && melter.outputTank(0).isEmpty()
                                    && pipe.getTransmitter().getBufferWithFallback().isEmpty()
                                    && melter.energy().getEnergy() == 0 && former.energy().getEnergy() == 0,
                            "One recovered ingot, an intact reusable cast and no extra fluid or energy after the round trip");
                }).thenSucceed();
    }

    @GameTest(template = "phase2", batch = "adaptiveMetalworking", timeoutTicks = 245)
    public static void meltingSourceChoiceAffectsOnlyNewBatchesAndSurvivesAnUpgrade(GameTestHelper test) {
        if (!ModList.get().isLoaded("forgebound") || !ModList.get().isLoaded(PROVIDER)) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, RockMelterBlocks.Variant.MACHINE.block());
        RockMelterTile machine = test.getBlockEntity(pos);
        machine.getInventorySlots(null).get(1).setStack(new ItemStack(Items.IRON_INGOT, 2));
        machine.energy().setEnergy(250);
        test.runAfterDelay(9, () -> {
            test.assertTrue(machine.progressTicks(0) == 5 && machine.energy().getEnergy() == 0
                            && !machine.prefersMetalworks(), "The original Forgebound priority must pay the first five ticks");
            chooseMetalworks(test, machine);
            var saved = machine.saveWithFullMetadata(level.registryAccess());
            var restored = (RockMelterTile) BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(), saved, level.registryAccess());
            test.assertTrue(restored != null && restored.prefersMetalworks() && restored.progressTicks(0) == 5,
                    "Read back the explicit source choice and the existing batch");
            var carried = new ItemStack(machine.getBlockState().getBlock());
            carried.applyComponents(restored.collectComponents());
            var upgrade = restored.getUpgradeData(level.registryAccess());
            test.setBlock(pos, RockMelterBlocks.Variant.BASIC.block());
            RockMelterTile factory = test.getBlockEntity(pos);
            factory.applyComponentsFromItemStack(carried);
            test.assertTrue(factory.prefersMetalworks(), "The source preference must also be carried by a machine item");
            factory.parseUpgradeData(level.registryAccess(), upgrade);
            test.assertTrue(factory.prefersMetalworks() && factory.progressTicks(0) == 5,
                    "Migrating to a three-line factory must preserve both the current batch and the new preference");
            factory.energy().setEnergy(2_500);
            test.runAfterDelay(55, () -> {
                var output = factory.outputPort();
                var forgeboundIron = new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("forgebound:molten_iron")), 144);
                test.assertTrue(FluidStack.matches(output.getFluid(), forgeboundIron) && factory.energy().getEnergy() == 0
                                && factory.getInventorySlots(null).get(1).getCount() == 1,
                        "Only the original paid iron should finish as 144 mB of Forgebound liquid");
                output.extract(144, Action.EXECUTE, AutomationType.INTERNAL);
                factory.energy().setEnergy(8_000);
                test.runAfterDelay(108, () -> {
                    test.assertTrue(FluidStack.matches(output.getFluid(), fluid("molten_iron", 90))
                                    && factory.energy().getEnergy() == 0 && factory.getInventorySlots(null).get(1).isEmpty(),
                            "The next ingot must pay the full Productive Metalworks cost and produce its own 90 mB");
                    test.succeed();
                });
            });
        });
    }

    private static void chooseMetalworks(GameTestHelper test, RockMelterTile tile) {
        var player = FakePlayerFactory.getMinecraft(test.getLevel());
        var pos = tile.getBlockPos();
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 1.5);
        var menu = new RockMelterMenu(RockMelterBlocks.MENU, 1, player.getInventory(), tile);
        player.containerMenu = menu;
        try {
            test.assertTrue(tile.canChooseMeltingSource() && menu.clickMenuButton(player, RockMelterMenu.TOGGLE_SOURCE)
                            && tile.prefersMetalworks(),
                    "The actual menu's source button must select Productive Metalworks");
        } finally {
            player.containerMenu = player.inventoryMenu;
        }
    }

    @GameTest(template = "phase2", batch = "adaptiveMetalworking", timeoutTicks = 140)
    public static void taggedFluidWaitsForExplicitAmountAndConsumableCastsRestore(GameTestHelper test) {
        if (!ModList.get().isLoaded(PROVIDER)) {
            test.succeed();
            return;
        }
        var iron = fluid("molten_iron", 90);
        var gold = fluid("molten_gold", 180);
        var level = test.getLevel();
        var ids = AdaptiveMetalworkingRecipes.casting(level.getRecipeManager()).stream().map(holder -> holder.id().getPath()).toList();
        test.assertTrue(ids.stream().anyMatch(path -> path.contains("/consumable_cast/") && path.endsWith("/molten_gold"))
                        && ids.stream().noneMatch(path -> path.contains("/consumable_cast/") && path.endsWith("/molten_iron")),
                "An explicit mold and fluid pair must reserve only its own tag member");

        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, ColdFormerBlocks.Variant.BASIC.block());
        ColdFormerTile tile = test.getBlockEntity(pos);
        tile.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.AMETHYST_SHARD, 2));
        tile.energy().setEnergy(350);
        test.assertTrue(tile.liquid().insert(iron, Action.EXECUTE, AutomationType.INTERNAL).isEmpty(), "Accept the explicit route's fluid");
        test.runAfterDelay(10, () -> {
            test.assertTrue(tile.liquid().getFluidAmount() == 90 && tile.energy().getEnergy() == 350
                            && tile.getInventorySlots(null).getFirst().getCount() == 2,
                    "The 90 mB fallback must not bypass an explicit 120 mB cost");
            tile.liquid().extract(90, Action.EXECUTE, AutomationType.INTERNAL);
            test.assertTrue(tile.liquid().insert(gold, Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                    "The other member of the tag remains available");
            test.runAfterDelay(10, () -> {
                int paid = tile.progressTicks(0) + tile.progressTicks(1) + tile.progressTicks(2);
                test.assertTrue(paid == 14 && tile.energy().getEnergy() == 0 && tile.liquid().getFluidAmount() == 180,
                        "Two partial casts each advance seven paid ticks");
                var absolute = test.absolutePos(pos);
                var restored = (ColdFormerTile) BlockEntity.loadStatic(absolute, tile.getBlockState(),
                        tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                test.assertTrue(restored != null && restored.progressTicks(0) + restored.progressTicks(1) + restored.progressTicks(2) == 14,
                        "Restore the paid progress for the generated recipe");
                level.setBlockEntity(restored);
                restored.energy().setEnergy(2 * 43 * 25);
                test.runAfterDelay(48, () -> {
                    var slots = restored.getInventorySlots(null);
                    var output = List.of(slots.get(1).getStack(), slots.get(3).getStack(), slots.get(4).getStack()).stream()
                            .filter(stack -> !stack.isEmpty()).toList();
                    test.assertTrue(output.size() == 2 && output.stream().allMatch(stack ->
                                            stack.is(Items.QUARTZ) && stack.getCount() == 2 && stack.has(DataComponents.CUSTOM_DATA))
                                    && slots.getFirst().isEmpty() && restored.liquid().isEmpty() && restored.energy().getEnergy() == 0,
                            "Two batches each consume 90 mB, 1250 J and one mold, and retain the source's two marked items");
                    test.succeed();
                });
            });
        });
    }

    private static FluidStack fluid(String path, int amount) {
        return new FluidStack(BuiltInRegistries.FLUID.getOptional(id(path)).orElseThrow(), amount);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(PROVIDER, path);
    }
}
