package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.material.FoundationMaterials;
import dev.mekenthalpy.recipe.DynamoFuelRecipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FoundationIndustryTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "phase2", batch = "foundationIndustry", timeoutTicks = 460)
    public static void bothSlagFamiliesRunThroughNativeSmeltingCraftingAndStonecutting(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(MACHINE, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).get());
        TileEntityFactory<?> factory = test.getBlockEntity(MACHINE);
        var itemConfig = factory.getConfig().getConfig(TransmissionType.ITEM);
        var inputs = ((InventorySlotInfo) itemConfig.getSlotInfo(DataType.INPUT)).getSlots();
        var outputs = ((InventorySlotInfo) itemConfig.getSlotInfo(DataType.OUTPUT)).getSlots();
        var names = List.of("slag", "rich_slag");
        int cycle = factory.getTicksRequired();
        long pairBudget = 2L * factory.getEnergyContainer().getEnergyPerTick() * cycle;
        factory.getEnergyContainer().setEnergy(pairBudget);
        test.assertTrue(factory.getEnergyContainer().getEnergy() == pairBudget, "The native buffer must hold the measured cost of two operations");
        for (int line = 0; line < names.size(); line++) {
            inputs.get(line).setStack(material(names.get(line) + "_block"));
        }
        test.runAfterDelay(cycle + 4, () -> {
            test.assertTrue(factory.getEnergyContainer().getEnergy() == 0, "Polishing two blocks must charge exactly two native operations");
            for (int line = 0; line < names.size(); line++) {
                String base = names.get(line);
                var polished = outputs.get(line).getStack();
                test.assertTrue(ItemStack.matches(polished, material("polished_" + base)), "The actual powered line must polish its slag family");
                var stone = new SingleRecipeInput(polished);
                var cut = level.getRecipeManager().getRecipeFor(RecipeType.STONECUTTING, stone, level).orElseThrow().value();
                test.assertTrue(ItemStack.matches(cut.assemble(stone, level.registryAccess()), material("chiseled_" + base)),
                        "The stonecutter must yield exactly one chiseled block");
                var bricks = craft(test, 2, Collections.nCopies(4, polished));
                test.assertTrue(ItemStack.matches(bricks, material(base + "_bricks").copyWithCount(4)), "Four polished inputs must craft four bricks");
                for (String variant : List.of("polished_" + base, "chiseled_" + base, base + "_bricks", "cracked_" + base + "_bricks")) {
                    test.assertTrue(FoundationMaterials.block(variant).defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "New masonry must be harvestable by pickaxe");
                }
                outputs.get(line).setStack(ItemStack.EMPTY);
                inputs.get(line).setStack(bricks.copyWithCount(1));
            }
            factory.getEnergyContainer().setEnergy(pairBudget);
            test.runAfterDelay(cycle + 4, () -> {
                test.assertTrue(factory.getEnergyContainer().getEnergy() == 0
                                && ItemStack.matches(outputs.get(0).getStack(), material("cracked_slag_bricks"))
                                && ItemStack.matches(outputs.get(1).getStack(), material("cracked_rich_slag_bricks")),
                        "Both brick types must crack exactly once at the vanilla smelting fee");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "foundationIndustry", timeoutTicks = 60)
    public static void slagSuppliesAllConcreteColorsAndFeedsTheExistingFluidTransposer(GameTestHelper test) {
        var slag = material("slag");
        ItemStack blue = ItemStack.EMPTY;
        for (var color : DyeColor.values()) {
            var ingredients = new ArrayList<ItemStack>();
            ingredients.add(vanilla(color.getName() + "_dye"));
            ingredients.addAll(Collections.nCopies(4, new ItemStack(Items.SAND)));
            ingredients.addAll(Collections.nCopies(4, slag));
            var result = craft(test, 3, ingredients);
            test.assertTrue(ItemStack.matches(result, vanilla(color.getName() + "_concrete_powder").copyWithCount(8)),
                    "The four slag inputs must replace gravel for each real dye: " + color);
            if (color == DyeColor.BLUE) {
                blue = result.copyWithCount(1);
            }
        }
        test.setBlock(MACHINE, FluidTransposerBlocks.Variant.MACHINE.block());
        FluidTransposerTile transposer = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, transposer.getBlockPos(), RelativeSide.BACK.getDirection(transposer.getDirection()));
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, transposer.getBlockPos(), RelativeSide.LEFT.getDirection(transposer.getDirection()));
        test.assertTrue(fluid != null && items != null && fluid.fill(new FluidStack(Fluids.WATER, 1_000), FluidAction.EXECUTE) == 1_000
                        && items.insertItem(0, blue, false).isEmpty(), "The normal items and fluid ports must take the crafted product and water");
        transposer.energy().setEnergy(2_000);
        test.runAfterDelay(44, () -> {
            test.assertTrue(ItemStack.matches(transposer.getInventorySlots(null).get(1).getStack(), new ItemStack(Items.BLUE_CONCRETE))
                            && transposer.inputTank().isEmpty() && transposer.energy().getEnergy() == 0,
                    "The existing transposer must harden the new slag-based powder with its usual dose");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "foundationIndustry", timeoutTicks = 25)
    public static void solidAlloysAndOrganicBlocksUseTheirMaterialPropertiesInTheWorld(GameTestHelper test) {
        var level = test.getLevel();
        var source = test.absolutePos(MACHINE).above(140);
        var lamp = source.east();
        var lumium = source.south();
        var enderium = lumium.east(2);
        var sulfur = source.above(3);
        level.setBlockAndUpdate(lamp, Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(source, FoundationMaterials.block("signalum_block").defaultBlockState());
        level.setBlockAndUpdate(lumium, FoundationMaterials.block("lumium_block").defaultBlockState());
        level.setBlockAndUpdate(enderium, FoundationMaterials.block("enderium_block").defaultBlockState());
        var sulfurState = FoundationMaterials.block("sulfur_block").defaultBlockState();
        level.setBlockAndUpdate(sulfur, sulfurState);
        test.assertTrue(sulfurState.isFireSource(level, sulfur, Direction.UP) && !sulfurState.isFireSource(level, sulfur, Direction.EAST),
                "Packed sulfur supports a permanent fire on its top only");
        var undead = EntityType.ZOMBIE.create(level);
        var living = EntityType.COW.create(level);
        var enderman = EntityType.ENDERMAN.create(level);
        touch(undead, lumium);
        touch(living, lumium);
        touch(enderman, enderium);
        test.assertTrue(undead.isOnFire() && !living.isOnFire()
                        && NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(enderman, 2D, 80D, 2D)).isCanceled()
                        && !NeoForge.EVENT_BUS.post(new EntityTeleportEvent.TeleportCommand(enderman, 2D, 80D, 2D)).isCanceled(),
                "Actual solid alloy contact must ignite only undead or interrupt natural ender movement");

        var cargo = new ItemEntity(level, source.getX(), source.getY(), source.getZ(), new ItemStack(Items.STICK));
        for (String block : List.of("rubber_block", "cured_rubber_block")) {
            var pos = source.south(3);
            var material = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekenthalpy:" + block));
            level.setBlockAndUpdate(pos, material.defaultBlockState());
            cargo.setDeltaMovement(0.25, -1, -0.125);
            material.updateEntityAfterFallOn(level, cargo);
            test.assertTrue(cargo.getDeltaMovement().equals(new Vec3(0.25, 0.5, -0.125)), "Packed rubber must return vertical speed without changing horizontal motion");
            test.assertTrue(material.getJumpFactor() == 1.25F, "Both forms of rubber must enhance jumps");
        }
        for (String block : List.of("tar_block", "rosin_block")) {
            var material = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekenthalpy:" + block));
            test.assertTrue(material.getSpeedFactor() == 0.8F && material.getJumpFactor() == 0.8F, "Packed resin products must apply the specified drag");
        }
        test.runAfterDelay(6, () -> {
            test.assertTrue(level.getBlockState(lamp).getValue(BlockStateProperties.LIT)
                            && level.getBlockState(lumium).getLightEmission() == 15
                            && level.getBlockState(enderium).getLightEmission() == 3,
                    "Signalum must power a real adjacent lamp and both other alloys must use the advertised light values");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "foundationIndustry", timeoutTicks = 25)
    public static void compressedSolidFuelsKeepTheirIndustrialYield(GameTestHelper test) {
        var level = test.getLevel();
        for (var entry : List.of(new Fuel("rosin", 800), new Fuel("tar", 800), new Fuel("bitumen", 1_600), new Fuel("coal_coke", 3_200),
                new Fuel("rosin_block", 8_000), new Fuel("tar_block", 8_000), new Fuel("bitumen_block", 16_000),
                new Fuel("coal_coke_block", 32_000), new Fuel("sulfur_block", 12_000))) {
            var stack = material(entry.name());
            test.assertTrue(stack.getItem().getBurnTime(stack, RecipeType.SMELTING) == entry.ticks(), "Furnace burn time must match material: " + entry.name());
        }
        var charcoalBlock = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism:block_charcoal")));
        var coal = List.of("coal", "charcoal", "coal_coke");
        var compressed = List.of(new ItemStack(Items.COAL_BLOCK), charcoalBlock, material("coal_coke_block"));
        for (int i = 0; i < coal.size(); i++) {
            var recipe = fuel(test, coal.get(i) + "_block");
            test.assertTrue(recipe.matches(new SingleRecipeInput(compressed.get(i)), level)
                            && recipe.burnTicks() * recipe.energyPerTick() == 9 * totalFuel(fuel(test, coal.get(i))),
                    "Compression must preserve the total generating yield of nine pieces for " + coal.get(i));
        }
        test.assertTrue(fuel(test, "blaze_powder").matches(new SingleRecipeInput(new ItemStack(Items.BLAZE_POWDER)), level),
                "The registered solid fuel recipe must accept blaze powder");
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, dynamo.getBlockPos(), RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        test.assertTrue(input != null && input.insertItem(0, charcoalBlock, false).isEmpty(), "The real solid fuel port must consume the reused MEK charcoal block");
        test.runAfterDelay(6, () -> {
            int paid = 1_440 - dynamo.burnRemaining();
            test.assertTrue(paid > 0 && dynamo.getInventorySlots(null).getFirst().isEmpty() && dynamo.energy().getEnergy() == 40L * paid,
                    "An ignited block pays only for the energy actually generated");
            test.succeed();
        });
    }

    private static void touch(Entity entity, BlockPos block) {
        entity.setPos(block.getX() + 0.4, block.getY() + 1.05, block.getZ() + 0.5);
        entity.move(MoverType.SELF, new Vec3(0.1, -0.1, 0));
    }

    private static ItemStack craft(GameTestHelper test, int width, List<ItemStack> ingredients) {
        var level = test.getLevel();
        var input = CraftingInput.of(width, width, ingredients);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value().assemble(input, level.registryAccess());
    }

    private static DynamoFuelRecipe fuel(GameTestHelper test, String id) {
        return (DynamoFuelRecipe) test.getLevel().getRecipeManager().byKey(FoundationMaterials.id("combustion_fuel/" + id)).orElseThrow().value();
    }

    private static int totalFuel(DynamoFuelRecipe recipe) {
        return recipe.burnTicks() * recipe.energyPerTick();
    }

    private static ItemStack material(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(FoundationMaterials.id(id)));
    }

    private static ItemStack vanilla(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(id)));
    }

    private record Fuel(String name, int ticks) {
    }
}
