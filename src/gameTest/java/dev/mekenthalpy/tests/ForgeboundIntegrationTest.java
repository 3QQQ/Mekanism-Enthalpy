package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.recipe.ColdFormingRecipe;
import dev.mekenthalpy.recipe.RockMeltingRecipe;
import dev.mekenthalpy.recipe.SolidProcessingRecipe;
import dev.mekenthalpy.recipe.SolidProcessingRecipe.Kind;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpyforgeboundqa")
@PrefixGameTestTemplate(false)
public final class ForgeboundIntegrationTest {
    private static final String ROOT = "integration/forgebound/";
    private static final List<String> METALS = List.of("cobalt", "aluminum", "aluminum_brass", "alumite", "ardite", "bronze",
            "copper", "gold", "iron", "manyullyn", "pig_iron", "tin", "emerald");

    @GameTest(template = "phase2", batch = "forgeboundPartRecycling", timeoutTicks = 312)
    public static void recordedPartsRemeltPerColumnThenTravelThroughMekPipeForRecasting(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getRecipeManager();
        String prefix = ROOT + "rock_melting/generated/";
        var melts = manager.getAllRecipesFor(RockMeltingRecipe.TYPE.get());
        var imported = melts.stream().filter(holder -> holder.id().getPath().startsWith(prefix)).toList();
        if (!ModList.get().isLoaded("forgebound")) {
            test.assertTrue(imported.isEmpty(), "The crucible must work with no Forgebound runtime");
            test.succeed();
            return;
        }
        var casts = manager.getAllRecipesFor(ColdFormingRecipe.TYPE.get()).stream()
                .filter(holder -> holder.id().getPath().contains("/casting/workshop_part/"))
                .map(holder -> holder.value()).toList();
        var remelt = imported.stream().filter(holder -> holder.id().getPath().startsWith(prefix + "parts/"))
                .map(holder -> holder.value())
                .filter(candidate -> {
                    var sample = candidate.input().getItems()[0];
                    return melts.stream().filter(holder -> !holder.id().getPath().startsWith(prefix + "parts/"))
                            .noneMatch(holder -> holder.value().input().test(sample))
                            && casts.stream().anyMatch(cast -> matchesCasting(candidate, cast, sample));
                }).findFirst().orElseThrow();
        var sample = remelt.input().getItems()[0];
        var recast = casts.stream().filter(cast -> matchesCasting(remelt, cast, sample)).findFirst().orElseThrow();
        var output = remelt.output();
        int partial = output.getAmount() / 2;
        var fluidId = BuiltInRegistries.FLUID.getKey(output.getFluid()).toString();

        var origin = origin(test, 328);
        level.setBlockAndUpdate(origin, RockMelterBlocks.Variant.BASIC.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var melter = (RockMelterTile) level.getBlockEntity(origin);
        var input = items(test, melter, RelativeSide.LEFT);
        var shortReceipt = withReceipt(test, sample, fluidId, partial);
        var fullReceipt = withReceipt(test, sample, fluidId, output.getAmount());
        var mismatched = withReceipt(test, sample, "minecraft:water", output.getAmount());
        test.assertTrue(imported.size() > 180 && input.insertItem(2, sample, true).getCount() == 1
                        && input.insertItem(2, mismatched, true).getCount() == 1
                        && input.insertItem(0, shortReceipt, false).isEmpty() && input.insertItem(1, fullReceipt, false).isEmpty(),
                "The actual generated recipe must require a correct receipt before accepting the item");
        melter.energy().setEnergy(8L * remelt.energyPerTick());
        test.runAfterDelay(10, () -> {
            test.assertTrue(melter.energy().getEnergy() == 0 && melter.progressTicks(0) == 4 && melter.progressTicks(1) == 4
                            && melter.progressTicks(2) == 0 && melter.outputPort().isEmpty(),
                    "Two columns must each pay four ticks without consuming their inputs or producing premature output");
            var lookup = level.registryAccess();
            var restored = (RockMelterTile) BlockEntity.loadStatic(origin, melter.getBlockState(), melter.saveWithFullMetadata(lookup), lookup);
            restored.setLevel(level);
            level.setBlockEntity(restored);
            long unpaid = 2L * (remelt.ticks() - 4) * remelt.energyPerTick();
            restored.energy().setEnergy(unpaid);
            test.runAfterDelay(remelt.ticks() + 5, () -> {
                var stored = items(test, restored, RelativeSide.LEFT);
                test.assertTrue(restored.energy().getEnergy() == 0
                                && FluidStack.matches(restored.outputPort().getFluid(), output.copyWithAmount(partial + output.getAmount()))
                                && stored.getStackInSlot(0).isEmpty() && stored.getStackInSlot(1).isEmpty(),
                        "Both paid columns must settle their exact balance into the shared outlet and pay the remaining ticks only");
                var drained = restored.outputPort().extract(partial, Action.EXECUTE, AutomationType.MANUAL);
                test.assertTrue(FluidStack.matches(drained, output.copyWithAmount(partial)), "Drain the short receipt's exact volume before casting");
                var direction = RelativeSide.RIGHT.getDirection(restored.getDirection());
                var pipePos = origin.relative(direction);
                var formerPos = pipePos.relative(direction);
                level.setBlockAndUpdate(formerPos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
                var former = (ColdFormerTile) level.getBlockEntity(formerPos);
                var mold = recast.mold().orElseThrow().getItems()[0].copyWithCount(1);
                test.assertTrue(items(test, former, RelativeSide.LEFT).insertItem(0, mold, false).isEmpty(), "Insert the exact native stock mold");
                former.energy().setEnergy((long) recast.ticks() * recast.energyPerTick());
                level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
                var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
                pipe.getTransmitter().setConnectionTypeRaw(direction.getOpposite(), ConnectionType.PULL);
                test.runAfterDelay(recast.ticks() + 35, () -> {
                    var product = items(test, former, RelativeSide.FRONT).getStackInSlot(0);
                    var data = components(test, product);
                    test.assertTrue(data.getString("forgebound:part_definition")
                                    .equals(components(test, recast.output()).getString("forgebound:part_definition"))
                                    && data.getCompound("forgebound:cast_charge").getInt("amount") == output.getAmount()
                                    && restored.outputPort().isEmpty() && former.liquid().isEmpty()
                                    && pipe.getTransmitter().getBufferWithFallback().isEmpty() && former.energy().getEnergy() == 0,
                            "The measured molten stock must recast one payable component without fluid in transit or extra yield");
                    LogUtils.getLogger().info("MKE_FORGEBOUND_REMELT_QA: {} recipes, {} and {} mB distinct yields, native recast complete",
                            imported.size(), partial, output.getAmount());
                    test.succeed();
                });
            });
        });
    }

    private static boolean matchesCasting(RockMeltingRecipe remelt, ColdFormingRecipe cast, ItemStack sample) {
        return !cast.consumeMold() && cast.mold().isPresent() && remelt.input().test(cast.output())
                && cast.output().is(sample.getItem()) && cast.liquid().amount() == remelt.output().getAmount()
                && cast.liquid().test(remelt.output());
    }

    private static ItemStack withReceipt(GameTestHelper test, ItemStack part, String fluid, int amount) {
        var lookup = test.getLevel().registryAccess();
        var saved = (CompoundTag) part.save(lookup);
        var charge = new CompoundTag();
        charge.putString("fluid", fluid);
        charge.putInt("amount", amount);
        saved.getCompound("components").put("forgebound:cast_charge", charge);
        return ItemStack.parse(lookup, saved).orElseThrow();
    }

    @GameTest(template = "phase2", batch = "forgeboundEquipmentCasting", timeoutTicks = 225)
    public static void equipmentCastingKeepsPartDataAndUsesOneSharedConsumableMold(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getRecipeManager();
        String prefix = "cold_forming/generated/";
        var headId = recipe(prefix + "forgebound/metallurgy/casting_cobalt_pickaxe_head");
        var boltId = recipe(prefix + "forgebound/metallurgy/casting_copper_oak_bolt_core");
        var imported = manager.getAllRecipesFor(ColdFormingRecipe.TYPE.get()).stream()
                .filter(holder -> holder.id().getPath().startsWith(ROOT + prefix)).toList();
        if (!ModList.get().isLoaded("forgebound")) {
            test.assertTrue(imported.isEmpty(), "The ordinary MKE recipe manager must remain independent");
            test.succeed();
            return;
        }
        var head = (ColdFormingRecipe) manager.byKey(headId).orElseThrow().value();
        var bolt = (ColdFormingRecipe) manager.byKey(boltId).orElseThrow().value();
        test.assertTrue(imported.size() > 90 && !head.consumeMold() && bolt.consumeMold()
                        && head.liquid().amount() == 144 && bolt.liquid().amount() == 144
                        && !manager.byKey(recipe(prefix + "forgebound/metallurgy/casting_cobalt_ingot")).isPresent(),
                "Actual parts, consumable molds and extension recipes must be generated without duplicating the existing ingot route");

        var start = origin(test, 343);
        level.setBlockAndUpdate(start, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var headFormer = (ColdFormerTile) level.getBlockEntity(start);
        var sourcePos = start.south(2);
        level.setBlockAndUpdate(sourcePos, BuiltInRegistries.BLOCK.getOptional(id("forgebound:seared_tank")).orElseThrow().defaultBlockState());
        var source = level.getCapability(Capabilities.FluidHandler.BLOCK, sourcePos, Direction.NORTH);
        var cobalt = new FluidStack(BuiltInRegistries.FLUID.getOptional(id("forgebound:molten_cobalt")).orElseThrow(), 144);
        test.assertTrue(source != null && source.fill(cobalt, FluidAction.EXECUTE) == 144, "Use the actual Forgebound source tank");
        level.setBlockAndUpdate(start.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(start.south());
        pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
        var hardMold = stack("forgebound:pickaxe_head_cast", 1);
        test.assertTrue(items(test, headFormer, RelativeSide.LEFT).insertItem(0, hardMold, false).isEmpty(),
                "The cold former must accept the real reusable pickaxe mold");
        headFormer.energy().setEnergy(1_250);

        var stock = imported.stream().filter(holder -> holder.id().getPath().contains("/casting/workshop_part/")
                        && components(test, holder.value().output()).contains("forgebound:part_definition"))
                .map(holder -> holder.value()).findFirst().orElseThrow();
        var stockPos = start.east(6);
        level.setBlockAndUpdate(stockPos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var stockFormer = (ColdFormerTile) level.getBlockEntity(stockPos);
        var stockMold = stock.mold().orElseThrow().getItems()[0].copyWithCount(1);
        var stockFluid = stock.liquid().getFluids()[0];
        test.assertTrue(items(test, stockFormer, RelativeSide.LEFT).insertItem(0, stockMold, false).isEmpty()
                        && level.getCapability(Capabilities.FluidHandler.BLOCK, stockPos, Direction.SOUTH)
                                .fill(stockFluid, FluidAction.EXECUTE) == stockFluid.getAmount(),
                "The catalog must expose stock parts synthesized by Forgebound as well as authored recipes");
        stockFormer.energy().setEnergy((long) stock.ticks() * stock.energyPerTick());

        var factoryPos = start.east(3);
        level.setBlockAndUpdate(factoryPos, ColdFormerBlocks.Variant.BASIC.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var factory = (ColdFormerTile) level.getBlockEntity(factoryPos);
        var handle = stack("forgebound:oak_pickaxe_handle", 1);
        var copper = new FluidStack(BuiltInRegistries.FLUID.getOptional(id("forgebound:molten_copper")).orElseThrow(), 432);
        test.assertTrue(items(test, factory, RelativeSide.LEFT).insertItem(0, handle, false).isEmpty()
                        && level.getCapability(Capabilities.FluidHandler.BLOCK, factoryPos, Direction.SOUTH)
                                .fill(copper, FluidAction.EXECUTE) == 432,
                "Feed one native consumable handle and enough copper for three batches");
        factory.energy().setEnergy(7_500);
        test.runAfterDelay(15, () -> {
            var paid = java.util.stream.IntStream.range(0, factory.lineCount()).map(factory::progressTicks).toArray();
            long savedPower = factory.energy().getEnergy();
            test.assertTrue(java.util.Arrays.stream(paid).filter(progress -> progress > 0).count() == 1
                            && savedPower < 7_500, "Only one production column may reserve the single handle");
            factory.getInventorySlots(null).getFirst().setEmpty();
            test.runAfterDelay(6, () -> {
                var frozen = java.util.stream.IntStream.range(0, factory.lineCount()).map(factory::progressTicks).toArray();
                test.assertTrue(java.util.Arrays.equals(paid, frozen) && factory.energy().getEnergy() == savedPower,
                        "Removing a handle must pause the paid column without cancellation or additional energy");
                var lookup = level.registryAccess();
                var restored = (ColdFormerTile) BlockEntity.loadStatic(factoryPos, factory.getBlockState(),
                        factory.saveWithFullMetadata(lookup), lookup);
                restored.setLevel(level);
                level.setBlockEntity(restored);
                test.assertTrue(items(test, restored, RelativeSide.LEFT).insertItem(0, handle, false).isEmpty(),
                        "Resume the original paid batch after reading the equipment and restoring the required mold");
                test.runAfterDelay(157, () -> {
                    var product = items(test, headFormer, RelativeSide.FRONT).getStackInSlot(0);
                    var productData = components(test, product);
                    test.assertTrue(product.is(stack("forgebound:data_head", 1).getItem())
                                    && productData.getString("forgebound:part_definition").equals("forgebound:cobalt_pickaxe_head")
                                    && headFormer.energy().getEnergy() == 0
                                    && source.getFluidInTank(0).isEmpty() && headFormer.liquid().isEmpty()
                                    && items(test, headFormer, RelativeSide.LEFT).getStackInSlot(0).is(hardMold.getItem()),
                            "A real pickaxe head must keep its part data, pay 1250 J and retain the mold: " + productData
                                    + ", energy " + headFormer.energy().getEnergy() + ", feed " + source.getFluidInTank(0));
                    var stockProduct = items(test, stockFormer, RelativeSide.FRONT).getStackInSlot(0);
                    var stockData = components(test, stockProduct);
                    test.assertTrue(stockData.getString("forgebound:part_definition")
                                    .equals(components(test, stock.output()).getString("forgebound:part_definition"))
                                    && stockData.contains("forgebound:cast_charge") && stockFormer.energy().getEnergy() == 0,
                            "Generated stock must preserve its native part definition and corresponding remelting receipt: " + stockData);
                    var output = items(test, restored, RelativeSide.FRONT);
                    int count = 0;
                    for (int lane = 0; lane < output.getSlots(); lane++) {
                        var stack = output.getStackInSlot(lane);
                        if (!stack.isEmpty()) {
                            count += stack.getCount();
                            test.assertTrue(components(test, stack).getString("forgebound:part_definition")
                                            .equals("forgebound:copper_oak_bolt_core"), "Use the original Forgebound bolt definition");
                        }
                    }
                    test.assertTrue(count == 1 && restored.liquid().getFluidAmount() == 288 && restored.energy().getEnergy() == 3_750
                                    && restored.getInventorySlots(null).getFirst().isEmpty(),
                            "One consumed handle must produce one bolt, debit exactly 144 mB, and charge 3750 J once");
                    LogUtils.getLogger().info("MKE_FORGEBOUND_EQUIPMENT_QA: {} generated recipes, authentic head and one paid bolt", imported.size());
                    test.succeed();
                });
            });
        });
    }

    private static CompoundTag components(GameTestHelper test, ItemStack stack) {
        return ((CompoundTag) stack.save(test.getLevel().registryAccess())).getCompound("components");
    }

    @GameTest(template = "phase2", batch = "forgeboundIntegration", timeoutTicks = 98)
    public static void everyForgeboundPackMatchesNativeQuantitiesAndKeepsItsPaidProgress(GameTestHelper test) {
        String folder = ROOT + "press/";
        if (!ModList.get().isLoaded("forgebound")) {
            test.assertTrue(test.getLevel().getRecipeManager().getAllRecipesFor(Kind.PRESSING.type()).stream()
                            .noneMatch(entry -> entry.id().getPath().startsWith(folder)),
                    "The packing routes require the real Forgebound material registry");
            test.succeed();
            return;
        }
        PressCatalogTest.verifyNativePacking(test, folder, 8, 323);
    }

    @GameTest(template = "phase2", batch = "forgeboundIntegration", timeoutTicks = 75)
    public static void forgeboundTinKeepsItsNativeOutputAndAllowsOldPaidPackingToFinish(GameTestHelper test) {
        if (!ModList.get().isLoaded("forgebound")) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var first = new BlockPos(1, 1, 1);
        var second = new BlockPos(3, 1, 1);
        test.setBlock(first, SolidProcessorBlocks.Variant.PRESS.block());
        test.setBlock(second, SolidProcessorBlocks.Variant.PRESS.block());
        SolidProcessorTile fresh = test.getBlockEntity(first);
        SolidProcessorTile old = test.getBlockEntity(second);
        for (var press : List.of(fresh, old)) {
            var slots = press.getInventorySlots(null);
            slots.get(3).setStack(EnthalpyItems.PACKING_3X3_DIE.toStack());
            slots.get(1).setStack(stack("mekanism:block_tin", 1));
            slots.getFirst().setStack(stack("forgebound:tin_ingot", 9));
        }
        fresh.energy().setEnergy(400);
        old.energy().setEnergy(260);
        var legacyId = ResourceLocation.parse("mekenthalpy:pressing/foundation_packing/pack/tin");
        var original = (SolidProcessingRecipe) level.getRecipeManager().byKey(legacyId).orElseThrow().value();
        var registries = level.registryAccess();
        var tag = old.saveWithFullMetadata(registries);
        var work = new CompoundTag();
        work.putString("recipe", legacyId.toString());
        var codec = SolidProcessingRecipe.signatureCodecFor(Kind.PRESSING);
        work.putString("signature", codec.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), original).getOrThrow().toString());
        var paid = new CompoundTag();
        paid.putInt("progress", 7);
        paid.putInt("duration", 20);
        paid.putLong("fee", 20);
        var lines = new ListTag();
        lines.add(paid);
        work.put("lines", lines);
        tag.put("mekenthalpy_solid_processing_work", work);
        var restored = (SolidProcessorTile) BlockEntity.loadStatic(old.getBlockPos(), old.getBlockState(), tag, registries);
        level.setBlockEntity(restored);
        test.runAfterDelay(23, () -> {
            test.assertTrue(fresh.energy().getEnergy() == 400 && fresh.getInventorySlots(null).getFirst().getCount() == 9
                            && fresh.getInventorySlots(null).get(1).getStack().getCount() == 1,
                    "A mismatched output must stall a new native tin batch without choosing the fallback");
            test.assertTrue(restored.energy().getEnergy() == 0 && restored.getInventorySlots(null).getFirst().isEmpty()
                            && ItemStack.matches(restored.getInventorySlots(null).get(1).getStack(), stack("mekanism:block_tin", 2)),
                    "An old paid batch must finish under its original definition with exactly the remaining charge");
            fresh.getInventorySlots(null).get(1).setEmpty();
            test.runAfterDelay(23, () -> {
                test.assertTrue(fresh.energy().getEnergy() == 0 && fresh.getInventorySlots(null).getFirst().isEmpty()
                                && ItemStack.matches(fresh.getInventorySlots(null).get(1).getStack(), stack("forgebound:tin_block", 1)),
                        "Clearing the output must resume the native Forgebound route");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "forgeboundIntegration", timeoutTicks = 128)
    public static void actualForgeboundMoldsAndMetalsCastWithNativeLiquidVolumes(GameTestHelper test) {
        boolean enabled = ModList.get().isLoaded("forgebound");
        var level = test.getLevel();
        for (var name : METALS) {
            test.assertTrue(level.getRecipeManager().byKey(recipe("cold_forming/" + casting(name))).isPresent() == enabled,
                    "Every route must follow actual Forgebound availability: " + name);
        }
        if (!enabled) {
            test.succeed();
            return;
        }

        BlockPos origin = origin(test, 309);
        var tiles = new ArrayList<ColdFormerTile>();
        IFluidHandler source = null;
        for (int i = 0; i < METALS.size(); i++) {
            String metal = METALS.get(i);
            boolean gem = metal.equals("emerald");
            var pos = origin.offset(3 * (i % 4), 2 * (i / 8), 4 * ((i / 4) % 2));
            level.setBlockAndUpdate(pos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            var tile = (ColdFormerTile) level.getBlockEntity(pos);
            var mold = stack("forgebound:" + (gem ? "gem_cast" : "ingot_cast"), 1);
            int volume = gem ? 640 : 144;
            var content = new FluidStack(BuiltInRegistries.FLUID.getOptional(id("forgebound:molten_" + metal)).orElseThrow(), volume);
            test.assertTrue(items(test, tile, RelativeSide.LEFT).insertItem(0, mold, false).isEmpty(), "Use the real Forgebound mold");
            if (metal.equals("cobalt")) {
                var tankPos = pos.south(2);
                level.setBlockAndUpdate(tankPos, BuiltInRegistries.BLOCK.getOptional(id("forgebound:seared_tank")).orElseThrow().defaultBlockState());
                source = level.getCapability(Capabilities.FluidHandler.BLOCK, tankPos, Direction.NORTH);
                test.assertTrue(source != null && source.fill(content, FluidAction.EXECUTE) == volume,
                        "The actual Forgebound seared tank must accept the alloy");
                level.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
                var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pos.south());
                pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
            } else {
                var input = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.SOUTH);
                test.assertTrue(input != null && input.fill(content, FluidAction.EXECUTE) == volume,
                        "Fill the real native liquid input with the exact recipe amount");
            }
            var rule = (ColdFormingRecipe) level.getRecipeManager().byKey(recipe("cold_forming/" + casting(metal))).orElseThrow().value();
            test.assertTrue(rule.liquid().amount() == volume, "Use the existing Forgebound casting measure");
            tile.energy().setEnergy((long) rule.ticks() * rule.energyPerTick());
            tiles.add(tile);
        }
        var cobaltTank = source;
        test.runAfterDelay(105, () -> {
            for (int i = 0; i < METALS.size(); i++) {
                String metal = METALS.get(i);
                String namespace = List.of("copper", "gold", "iron", "emerald").contains(metal) ? "minecraft:" : "forgebound:";
                var tile = tiles.get(i);
                test.assertTrue(ItemStack.matches(items(test, tile, RelativeSide.FRONT).getStackInSlot(0), stack(namespace + casting(metal), 1))
                                && tile.liquid().isEmpty() && tile.energy().getEnergy() == 0
                                && tile.getInventorySlots(null).getFirst().getStack().is(stack("forgebound:"
                                        + (metal.equals("emerald") ? "gem_cast" : "ingot_cast"), 1).getItem()),
                        "Settle one output, its paid liquid and energy, and retain the mold: " + metal);
            }
            test.assertTrue(cobaltTank.getFluidInTank(0).isEmpty(), "The MEK mechanical pipe must deliver all 144 mB from Forgebound");
            LogUtils.getLogger().info("MKE_FORGEBOUND_QA: twelve ingots and one emerald completed, including Forgebound tank through MEK pipe");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "forgeboundIntegration", timeoutTicks = 115)
    public static void forgeboundOresAndFluxToolUseNativeMachinePorts(GameTestHelper test) {
        boolean enabled = ModList.get().isLoaded("forgebound");
        var level = test.getLevel();
        var metals = List.of("cobalt", "ardite");
        for (var material : metals) {
            test.assertTrue(level.getRecipeManager().byKey(recipe("smelter/" + material)).isPresent() == enabled,
                    "The dedicated ore routes only load with Forgebound");
        }
        if (!enabled) {
            test.succeed();
            return;
        }

        var pos = origin(test, 312);
        var reclaimers = new ArrayList<InductionReclaimerTile>();
        for (int i = 0; i < metals.size(); i++) {
            var location = pos.east(2 * i);
            level.setBlockAndUpdate(location, InductionReclaimerBlocks.BLOCK.get().defaultBlockState());
            var tile = (InductionReclaimerTile) level.getBlockEntity(location);
            test.assertTrue(items(test, tile, RelativeSide.LEFT).insertItem(0, stack("forgebound:" + metals.get(i) + "_ore", 1), false).isEmpty(),
                    "Load the actual ore through the MEK inventory port");
            tile.energy().setEnergy(6_400);
            reclaimers.add(tile);
        }

        var capacitor = InnovationItems.CAPACITOR.toStack();
        test.assertTrue(capacitor.is(TagKey.create(Registries.ITEM, id("forgebound:modifiers/flux_batteries")))
                        && capacitor.getCapability(Capabilities.EnergyStorage.ITEM).getMaxEnergyStored() > 0,
                "The Forgebound tool station's battery tag must accept the real FE capacitor");
        var battery = new CompoundTag();
        battery.putInt("capacity", 500);
        battery.putInt("charge", 0);
        var components = new CompoundTag();
        components.put("forgebound:flux_upgrade", battery);
        var tool = new CompoundTag();
        tool.putString("id", "forgebound:modular_pickaxe");
        tool.putInt("count", 1);
        tool.put("components", components);
        var pickaxe = ItemStack.parseOptional(level.registryAccess(), tool);
        var chargerPos = pos.east(4);
        level.setBlockAndUpdate(chargerPos, WorkbenchBlocks.Variant.CHARGER.block().defaultBlockState());
        var charger = (WorkbenchTile) level.getBlockEntity(chargerPos);
        test.assertTrue(!pickaxe.isEmpty() && items(test, charger, RelativeSide.LEFT).insertItem(0, pickaxe, false).isEmpty(),
                "The charging bench must admit a real Forgebound tool with its own Flux component");
        charger.energy().setEnergy(1_250);
        test.runAfterDelay(91, () -> {
            for (int i = 0; i < metals.size(); i++) {
                var tile = reclaimers.get(i);
                test.assertTrue(ItemStack.matches(items(test, tile, RelativeSide.FRONT).getStackInSlot(0),
                                stack("forgebound:" + metals.get(i) + "_ingot", 2))
                                && tile.energy().getEnergy() == 0 && items(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                        "Each ore must pay once for the same two ingots as the native melt-and-cast route");
            }
            var charged = items(test, charger, RelativeSide.BACK).extractItem(0, 1, false);
            test.assertTrue(!charged.isEmpty() && charged.getCapability(Capabilities.EnergyStorage.ITEM).getEnergyStored() == 500
                            && charger.energy().getEnergy() == 0,
                    "The real Forgebound tool must charge 500 FE for exactly 1250 J");
            LogUtils.getLogger().info("MKE_FORGEBOUND_QA: cobalt and ardite recoveries, capacitor tag, and 500 FE pickaxe charging completed");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "forgeboundSolidAlloys", timeoutTicks = 145)
    public static void solidAlloysUseActualForgeboundYieldsAndPreservePartiallyPaidIron(GameTestHelper test) {
        boolean enabled = ModList.get().isLoaded("forgebound");
        var level = test.getLevel();
        for (var metal : List.of("manyullyn", "pig_iron")) {
            test.assertTrue(level.getRecipeManager().byKey(recipe("smelter/" + metal)).isPresent() == enabled,
                    "Each route requires the actual Forgebound output");
        }
        if (!enabled) {
            test.succeed();
            return;
        }

        var origin = origin(test, 328);
        level.setBlockAndUpdate(origin, InductionReclaimerBlocks.Variant.MACHINE.block().defaultBlockState());
        level.setBlockAndUpdate(origin.east(2), InductionReclaimerBlocks.Variant.BASIC.block().defaultBlockState());
        var manyullyn = (InductionReclaimerTile) level.getBlockEntity(origin);
        var pigIron = (InductionReclaimerTile) level.getBlockEntity(origin.east(2));
        test.assertTrue(items(test, manyullyn, RelativeSide.LEFT).insertItem(0, stack("forgebound:cobalt_ingot", 1), false).isEmpty()
                        && items(test, manyullyn, RelativeSide.BACK).insertItem(0, stack("forgebound:ardite_ingot", 1), false).isEmpty()
                        && items(test, pigIron, RelativeSide.LEFT).insertItem(0, stack("minecraft:iron_ingot", 1), false).isEmpty()
                        && items(test, pigIron, RelativeSide.BACK).insertItem(0, stack("minecraft:emerald", 1), false).isEmpty()
                        && items(test, pigIron, RelativeSide.TOP).insertItem(0, stack("minecraft:rotten_flesh", 15), false).isEmpty(),
                "Both routes must admit their original solids, including the distinct pig iron additive port");
        manyullyn.energy().setEnergy(6_400);
        pigIron.energy().setEnergy(8_000);
        test.runAfterDelay(8, () -> {
            test.assertTrue(pigIron.progressTicks(0) == 0 && pigIron.energy().getEnergy() == 8_000
                            && items(test, pigIron, RelativeSide.TOP).insertItem(0, stack("minecraft:rotten_flesh", 1), false).isEmpty(),
                    "Pig iron must keep all resources until all sixteen portions of blood feed are available");
            test.runAfterDelay(10, () -> {
                int paid = pigIron.progressTicks(0);
                var registry = level.registryAccess();
                var position = pigIron.getBlockPos();
                var restored = (InductionReclaimerTile) BlockEntity.loadStatic(position, pigIron.getBlockState(),
                        pigIron.saveWithFullMetadata(registry), registry);
                restored.setLevel(level);
                level.setBlockEntity(restored);
                test.assertTrue(paid > 0 && restored.progressTicks(0) == paid && restored.energy().getEnergy() == 8_000 - 80L * paid
                                && items(test, restored, RelativeSide.TOP).getStackInSlot(0).getCount() == 16,
                        "Loading a paid factory batch must preserve all additive and remaining energy");
                test.runAfterDelay(105, () -> {
                    test.assertTrue(ItemStack.matches(items(test, manyullyn, RelativeSide.FRONT).getStackInSlot(0),
                                    stack("forgebound:manyullyn_ingot", 1))
                                    && ItemStack.matches(items(test, restored, RelativeSide.FRONT).getStackInSlot(0),
                                            stack("forgebound:pig_iron_ingot", 1))
                                    && manyullyn.energy().getEnergy() == 0 && restored.energy().getEnergy() == 0
                                    && items(test, restored, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                                    && items(test, restored, RelativeSide.BACK).getStackInSlot(0).isEmpty()
                                    && items(test, restored, RelativeSide.TOP).getStackInSlot(0).isEmpty()
                                    && items(test, manyullyn, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                                    && items(test, manyullyn, RelativeSide.BACK).getStackInSlot(0).isEmpty(),
                            "Each line must settle exactly one native ingot and pay only its remaining energy");
                    LogUtils.getLogger().info("MKE_FORGEBOUND_SOLID_ALLOY_QA: manyullyn and pig iron use original Forgebound yields");
                    test.succeed();
                });
            });
        });
    }

    private static String casting(String material) {
        return material.equals("emerald") ? material : material + "_ingot";
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 1, base.getY() + height, chunk.getMinBlockZ() + 1);
    }

    private static ResourceLocation recipe(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", ROOT + path);
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    private static ItemStack stack(String value, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id(value)).orElseThrow(), count);
    }

    private static IItemHandler items(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var cap = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(cap != null, "Expected a real MEK item port at " + side);
        return cap;
    }
}
