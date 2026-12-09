package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpycreateqa")
@PrefixGameTestTemplate(false)
public final class QuarkForestryIntegrationTest {
    private static final List<String> TREES = List.of("ancient", "blue_blossom", "lavender_blossom", "orange_blossom",
            "red_blossom", "yellow_blossom", "azalea", "flowering_azalea");
    private static final List<String> WOODS = List.of("ancient", "azalea", "blossom");

    @GameTest(template = "phase2", batch = "quarkForestry", timeoutTicks = 260)
    public static void growsAndSawsAllRealQuarkWoodFamilies(GameTestHelper test) {
        var level = test.getLevel();
        boolean loaded = ModList.get().isLoaded("quark");
        for (var tree : TREES) {
            test.assertTrue(level.getRecipeManager().byKey(id("cultivation", tree)).isPresent() == loaded,
                    "The Quark cultivation gate must agree with the real item registry for " + tree);
        }
        for (var wood : WOODS) {
            test.assertTrue(level.getRecipeManager().byKey(id("sawing", wood)).isPresent() == loaded,
                    "The Quark sawmill gate must agree with the real item registry for " + wood);
        }
        if (!loaded) {
            test.succeed();
            return;
        }
        var reference = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(reference);
        var center = new BlockPos(chunk.getMinBlockX() + 3, reference.getY() + 318, chunk.getMinBlockZ() + 5);
        var cutters = new ArrayList<TileEntityPrecisionSawmill>();
        for (int i = 0; i < WOODS.size(); i++) {
            String wood = WOODS.get(i);
            var pos = center.offset(i, 0, 2);
            level.setBlockAndUpdate(pos, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
            var saw = (TileEntityPrecisionSawmill) level.getBlockEntity(pos);
            saw.getInventorySlots(null).getFirst().setStack(stack("quark:stripped_" + wood + "_log", 1));
            var energy = saw.getEnergyContainer();
            energy.setEnergy((long) saw.getTicksRequired() * energy.getEnergyPerTick());
            cutters.add(saw);
        }
        var crops = new ArrayList<OrganicInfuserTile>();
        for (int i = 0; i < TREES.size(); i++) {
            String tree = TREES.get(i);
            boolean azalea = tree.endsWith("azalea");
            var pos = center.east(i);
            level.setBlockAndUpdate(pos, OrganicInfuserBlocks.Variant.MACHINE.block().defaultBlockState());
            var infuser = (OrganicInfuserTile) level.getBlockEntity(pos);
            infuser.getInventorySlots(null).get(0).setStack(stack(azalea ? "minecraft:" + tree : "quark:" + tree + "_sapling", 1));
            infuser.getInventorySlots(null).get(1).setStack(new ItemStack(Items.BONE_MEAL));
            infuser.liquid().setStack(new FluidStack(Fluids.WATER, 750));
            infuser.energy().setEnergy(80 * (azalea ? 79 : 72));
            crops.add(infuser);
        }
        test.runAfterDelay(95, () -> {
            for (int i = 0; i < crops.size(); i++) {
                String tree = TREES.get(i);
                boolean azalea = tree.endsWith("azalea");
                String wood = azalea ? "azalea" : tree.equals("ancient") ? "ancient" : "blossom";
                var machine = crops.get(i);
                var slots = machine.getInventorySlots(null);
                test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(2).getStack(), stack("quark:" + wood + "_log", 9))
                                && machine.liquid().isEmpty() && machine.energy().getEnergy() == 0,
                        "Expected nine Quark logs from " + tree + ", got " + slots.get(2).getStack());
            }
        });
        test.runAfterDelay(225, () -> {
            for (int i = 0; i < cutters.size(); i++) {
                String wood = WOODS.get(i);
                var saw = cutters.get(i);
                var slots = saw.getInventorySlots(null);
                int dust = slots.get(2).getStack().getCount();
                test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(1).getStack(), stack("quark:" + wood + "_planks", 6))
                                && slots.get(2).getStack().is(MekanismItems.SAWDUST.get()) && dust >= 1 && dust <= 2
                                && saw.getEnergyContainer().getEnergy() == 0, "Incorrect Quark wood settlement for " + wood);
            }
            LogUtils.getLogger().info("MKE_QUARK_QA: eight cultivation recipes and all three native sawmill families settled");
            test.succeed();
        });
    }

    private static ResourceLocation id(String group, String name) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", "integration/quark/" + group + "/" + name);
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }
}
