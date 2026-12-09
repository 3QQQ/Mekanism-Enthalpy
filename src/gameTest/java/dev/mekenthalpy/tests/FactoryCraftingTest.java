package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.api.security.SecurityMode;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.recipe.upgrade.MekanismShapedRecipe;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.WorldUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FactoryCraftingTest {
    private static final List<FactoryTier> TIERS = List.of(FactoryTier.BASIC, FactoryTier.ADVANCED, FactoryTier.ELITE, FactoryTier.ULTIMATE);

    @GameTest(template = "phase2", timeoutTicks = 40)
    public static void everyFactoryMatchesItsNativeUpgradeAndUnlocks(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
        int checked = 0;
        for (var holder : recipes) {
            var id = holder.id();
            if (!id.getNamespace().equals(Enthalpy.MOD_ID) || !id.getPath().startsWith("factory/")) {
                continue;
            }
            var stage = id.getPath().split("/")[1];
            var tier = TIERS.stream().filter(value -> value.name().equalsIgnoreCase(stage)).findFirst().orElseThrow();
            var recipe = holder.value();
            test.assertTrue(recipe instanceof MekanismShapedRecipe, "Use the native factory recipe serializer for " + id);
            var previous = recipe.getIngredients().get(4).getItems()[0];
            var grid = CraftingInput.of(3, 3, ingredients(tier, previous));
            var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            var result = recipe.assemble(grid, level.registryAccess());
            var priorBlock = ((BlockItem) previous.getItem()).getBlock();
            var upgrade = Attribute.getOrThrow(priorBlock.defaultBlockState(), AttributeUpgradeable.class);
            var upgraded = upgrade.upgradeResult(priorBlock.defaultBlockState(), tier.getBaseTier()).getBlock();
            test.assertTrue(found.id().equals(id) && ItemStack.matches(result, new ItemStack(upgraded)),
                    "The installed recipe must match precisely the stock tier installer target for " + id);
            test.assertTrue(level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "recipes/" + id.getPath())) != null,
                    "The recipe book must have an unlock for " + id);
            checked++;
        }
        test.assertTrue(checked == 52 && level.getRecipeManager().byKey(ResourceLocation.parse("mekanism:factory/basic/smelting")).isPresent(),
                "All 13 lines of MKE factory recipes and the stock Mekanism recipes must load together");
        LogUtils.getLogger().info("MKE_FACTORY_CRAFT_CATALOGUE_OK {} workbench recipes and unlocks", checked);
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 40)
    @SuppressWarnings("removal")
    public static void craftedFactoriesRestoreTheirCarriedStores(GameTestHelper test) {
        var level = test.getLevel();
        var relative = new BlockPos(1, 1, 1);
        var pos = test.absolutePos(relative);
        var table = pos.east(2);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        try {
            test.setBlock(relative, FractionatorBlocks.Variant.MACHINE.block());
            FractionatorTile machine = test.getBlockEntity(relative);
            machine.setOwnerUUID(player.getUUID());
            machine.getSecurity().setMode(SecurityMode.PRIVATE);
            machine.getConfig().getConfig(TransmissionType.FLUID).setDataType(DataType.OUTPUT_2, RelativeSide.TOP);
            machine.getComponent().addUpgrades(Upgrade.MUFFLING, 1);
            test.assertTrue(MachineUpgrades.installComponent(machine, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED
                            && MachineUpgrades.installAugment(machine, 0, EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.INSTALLED, "The source machine must contain both parts");
            machine.energy().setEnergy(58_000);
            machine.tank(0, 0).setStack(MekanismFluids.BRINE.asStack(25_000));
            machine.tank(0, 2).setStack(EnthalpyFluids.CONCENTRATED_BRINE.asStack(213));
            TIERS.forEach(tier -> {
                var source = (FractionatorTile) level.getBlockEntity(pos);
                source.getInventorySlots(null).get(1).setStack(new ItemStack(Items.IRON_NUGGET, 9));
                var output = craftCarried(test, player, table, source, tier);
                test.assertTrue(output.getCount() == 1, "A filled machine must produce exactly one factory");
                place(test, player, pos, output);
                var placed = (FractionatorTile) level.getBlockEntity(pos);
                test.assertTrue(placed.lineCount() == tier.processes && placed.energy().getEnergy() == 58_000
                                && player.getUUID().equals(placed.getOwnerUUID()) && placed.getSecurity().getMode() == SecurityMode.PRIVATE
                                && placed.getConfig().getConfig(TransmissionType.FLUID).getDataType(RelativeSide.TOP) == DataType.OUTPUT_2
                                && placed.getComponent().getUpgrades(Upgrade.MUFFLING) == 1
                                && MachineUpgrades.stats(placed).activeAugmentMask() == 1,
                        "Crafting must inherit native and custom machine components at every tier");
                test.assertTrue(placed.tank(0, 0).getFluidAmount() == 25_000 && placed.tank(0, 1).isEmpty()
                                && placed.tank(0, 2).getFluidAmount() == 213 && placed.tank(1, 0).isEmpty()
                                && placed.getInventorySlots(null).get(1).getCount() == 9,
                        "Carried chambers must return to their original roles and lines");
            });
            for (var sourceBlock : List.<Block>of(OrganicInfuserBlocks.Variant.MACHINE.block(),
                    InductionReclaimerBlocks.Variant.MACHINE.block(), InductionReclaimerBlocks.Variant.PULVERIZER.block(),
                    SolidProcessorBlocks.Variant.CENTRIFUGE.block())) {
                test.setBlock(relative, sourceBlock);
                TileEntityMekanism source = test.getBlockEntity(relative);
                var outputSlots = source.getInventorySlots(null);
                outputSlots.getLast().setStack(new ItemStack(Items.GOLD_INGOT, 17));
                var output = craftCarried(test, player, table, source, FactoryTier.BASIC);
                place(test, player, pos, output);
                var target = (TileEntityMekanism) level.getBlockEntity(pos);
                var slots = target.getInventorySlots(null);
                test.assertTrue(ItemStack.matches(slots.getLast().getStack(), new ItemStack(Items.GOLD_INGOT, 17))
                                && slots.stream().filter(slot -> !slot.isEmpty()).count() == 1,
                        "A shared output must move past newly added line slots exactly once: " + sourceBlock);
            }
            LogUtils.getLogger().info("MKE_FACTORY_CRAFT_CARRY_OK 4 successive workbench upgrades, 4 shared-tail layouts");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static ItemStack craftCarried(GameTestHelper test, ServerPlayer player, BlockPos table,
                                          TileEntityMekanism machine, FactoryTier tier) {
        var level = test.getLevel();
        var pos = machine.getBlockPos();
        WorldUtils.dismantleBlock(machine.getBlockState(), level, pos, machine, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1),
                entity -> entity.getItem().is(machine.getBlockState().getBlock().asItem()));
        test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "Dismantling must drop one complete machine");
        var inputs = ingredients(tier, drops.getFirst().getItem().copy());
        drops.getFirst().discard();
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, table));
        player.containerMenu = menu;
        for (int slot = 0; slot < inputs.size(); slot++) {
            menu.getSlot(slot + 1).set(inputs.get(slot));
        }
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var result = menu.getCarried();
        test.assertTrue(!result.isEmpty(), "The stock workbench must produce an upgrade for carried input at " + tier);
        for (int slot = 1; slot <= 9; slot++) {
            test.assertTrue(menu.getSlot(slot).getItem().isEmpty(), "The workbench must consume original machine and tier materials");
        }
        menu.setCarried(ItemStack.EMPTY);
        player.closeContainer();
        return result;
    }

    private static void place(GameTestHelper test, ServerPlayer player, BlockPos pos, ItemStack output) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        player.setItemInHand(InteractionHand.MAIN_HAND, output);
        test.assertTrue(((BlockItem) output.getItem()).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, output, hit)).consumesAction(),
                "The crafted result must place normally");
    }

    private static List<ItemStack> ingredients(FactoryTier tier, ItemStack previous) {
        int index = TIERS.indexOf(tier);
        String alloy = List.of("minecraft:redstone", "mekanism:alloy_infused", "mekanism:alloy_reinforced", "mekanism:alloy_atomic").get(index);
        String circuit = "mekanism:" + List.of("basic", "advanced", "elite", "ultimate").get(index) + "_control_circuit";
        String material = List.of("minecraft:iron_ingot", "mekanism:ingot_osmium", "minecraft:gold_ingot", "minecraft:diamond").get(index);
        var grid = new ArrayList<ItemStack>(9);
        for (String id : List.of(alloy, circuit, alloy, material, "minecraft:air", material, alloy, circuit, alloy)) {
            grid.add(new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow()));
        }
        grid.set(4, previous);
        return grid;
    }
}
