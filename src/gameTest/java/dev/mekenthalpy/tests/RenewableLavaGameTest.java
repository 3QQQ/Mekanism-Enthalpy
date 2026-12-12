package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.factory.ThermalFactoryPlan;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RenewableLavaGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty")
    public static void guardOnlyRenewableLavaBatches(GameTestHelper test) {
        for (var tier : List.of(Variant.BASIC_MELTING, Variant.ADVANCED_MELTING, Variant.ELITE_MELTING, Variant.ULTIMATE_MELTING)) {
            for (var item : List.of(Items.STONE, Items.COBBLESTONE, Items.NETHERRACK, Items.MAGMA_BLOCK, Items.OBSIDIAN, Items.ICE)) {
                var feed = new ItemStack(item);
                var recipe = RedstoneFactoryThermal.find(tier, feed, ItemStack.EMPTY);
                long floor = RedstoneFactoryThermal.minimumMeltingCost(feed, recipe);
                if (item == Items.STONE || item == Items.COBBLESTONE) {
                    test.assertTrue(recipe.energy() == 200_000 && floor > 146_440 && floor < recipe.energy(),
                            "Cover the fully augmented dynamo and preserve undiscounted costs");
                } else {
                    test.assertTrue(floor == 0, "Retain ordinary melting costs for " + item);
                }
            }
        }
        var small = plan(new FluidStack(Fluids.LAVA, 125));
        var full = plan(new FluidStack(Fluids.LAVA, 1000));
        var stone = new ItemStack(Items.STONE);
        long partial = RedstoneFactoryThermal.minimumMeltingCost(stone, small);
        long bucket = RedstoneFactoryThermal.minimumMeltingCost(stone, full);
        test.assertTrue(partial * 8 >= bucket && partial * 8 < bucket + 8, "Scale partial buckets and round up");
        test.assertTrue(RedstoneFactoryThermal.minimumMeltingCost(stone, plan(new FluidStack(Fluids.WATER, 1000))) == 0,
                "A tagged input with a non-lava product has no minimum");
        System.out.println("MKE_LAVA_SCOPE_OK tiers=4 unchanged=netherrack,magma,obsidian,ice floor=" + bucket);
        test.succeed();
    }

    private static ThermalFactoryPlan plan(FluidStack product) {
        return new ThermalFactoryPlan(List.of(1), List.of(), 100, 0,
                new ThermalFactoryPlan.FluidBatch(FluidStack.EMPTY, List.of(product)), 0);
    }

    @GameTest(template = "empty", timeoutTicks = 800)
    public static void preserveOldPaymentAndGuardTheNextBatch(GameTestHelper test) {
        test.setBlock(POS, Variant.BASIC_MELTING.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var parts = MachineParts.get(tile);
        test.assertTrue(parts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8))
                && parts.install(1, new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), 8)), "Equip actual upgrades");
        var input = new ItemStack(Items.STONE, 2);
        var recipe = RedstoneFactoryThermal.find(tile.variant(), input, ItemStack.EMPTY);
        int budget = (int) RedstoneFactoryThermal.minimumMeltingCost(input, recipe);
        var inventory = tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        test.assertTrue(inventory.insertItem(0, input, false).isEmpty(), "Insert two stone");
        var power = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        power.receiveEnergy(5000, false);
        test.runAfterDelay(12, () -> {
            var save = tile.saveWithoutMetadata();
            var job = save.getList("paid_work", Tag.TAG_COMPOUND).getCompound(0);
            test.assertTrue(tile.paid(0) == 5000 && job.getInt("cost") == budget, "New jobs lock in the floor");
            job.putInt("cost", 20_000);
            tile.load(save);
            tile.setChanged();
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
            test.getLevel().setBlockEntity(restored);
            var charge = restored.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
            charge.receiveEnergy(15_000, false);
            test.runAfterDelay(202, () -> {
                var output = restored.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(IllegalStateException::new);
                test.assertTrue(restored.energy() == 0 && output.getFluidInTank(0).getAmount() == 1000,
                        "Finish a 1.0.0 batch for its remaining 15,000 FE");
                test.assertTrue(charge.receiveEnergy(budget - 1, false) == budget - 1, "Supply one FE short");
                test.runAfterDelay(265, () -> {
                    test.assertTrue(output.getFluidInTank(0).getAmount() == 1000 && restored.paid(0) == budget - 1,
                            "The next batch cannot use the legacy discount");
                    charge.receiveEnergy(1, false);
                    test.succeedWhen(() -> test.assertTrue(output.getFluidInTank(0).getAmount() == 2000 && restored.energy() == 0
                            && restored.paid(0) == 0, "Finish exactly once at the guarded cost"));
                });
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 1500)
    public static void thermalEfficiencyCannotUndercutTheGuard(GameTestHelper test) {
        test.setBlock(POS, Variant.ADVANCED_MELTING.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var augment = CrossSmelterGameTest.part(ResourceLocation.parse("thermal:machine_efficiency_augment"));
        tile.loadStockAugments(List.of(augment.copy(), augment.copy(), augment.copy(), augment.copy()));
        var parts = MachineParts.get(tile);
        test.assertTrue(parts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8))
                && parts.install(1, new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), 8)), "Stack both upgrade systems");
        var input = new ItemStack(Items.COBBLESTONE);
        var recipe = RedstoneFactoryThermal.find(tile.variant(), input, ItemStack.EMPTY);
        int cost = (int) RedstoneFactoryThermal.minimumMeltingCost(input, recipe);
        test.assertTrue(tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new)
                .insertItem(0, input, false).isEmpty(), "Cobblestone");
        tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(2000, false);
        test.runAfterDelay(25, () -> {
            var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
            test.getLevel().setBlockEntity(restored);
            test.assertTrue(restored.paid(0) == 2000 && restored.stockAugments().getItem(3).is(augment.getItem()),
                    "The guarded thermal recipe survives saving");
            restored.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(cost - 2000, false);
            test.succeedWhen(() -> test.assertTrue(restored.energy() == 0 && restored.paid(0) == 0
                            && restored.fluidStorage().contents().get(0).fluid().getAmount() == 1000,
                    "Exactly one bucket, with no extra energy returned"));
        });
    }
}
