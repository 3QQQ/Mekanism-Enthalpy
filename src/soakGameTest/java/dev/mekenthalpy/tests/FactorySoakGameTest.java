package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import mekanism.api.Upgrade;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

/** Continuous, real server ticks. Only compiled for an explicit soak run. */
@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactorySoakGameTest {
    private static final int COPIES = 8;
    private static final int INTERVAL = 4;

    @GameTest(template = "empty", timeoutTicks = 144400)
    public static void sustainedUltimateFactories(GameTestHelper test) {
        int duration = Integer.getInteger("mekenthalpy.soakTicks", 72_000);
        test.onEachTick(start(test.getLevel(), test.absolutePos(BlockPos.ZERO), duration, test::succeed));
    }

    public static Runnable start(ServerLevel level, BlockPos origin, int duration, Runnable onComplete) {
        var rigs = new ArrayList<Rig>();
        var start = new BlockPos((origin.getX() & ~15) + 3, 240, (origin.getZ() & ~15) + 3);
        for (int x = 0; x < COPIES; x++) {
            for (int z = 0; z < 3; z++) {
                check(level.isEmptyBlock(start.offset(x, 0, z)), "The soak area must be empty");
            }
        }
        for (int copy = 0; copy < COPIES; copy++) {
            for (var variant : List.of(Variant.ULTIMATE, Variant.ULTIMATE_INDUCTION, Variant.ULTIMATE_CHILLING)) {
                var pos = start.offset(copy, 0, rigs.size() % 3);
                level.setBlockAndUpdate(pos, variant.block().defaultBlockState());
                rigs.add(new Rig((RedstoneFactoryTile) level.getBlockEntity(pos), copy % 2 == 1));
            }
        }
        int lanes = rigs.stream().mapToInt(r -> r.count.length).sum();
        System.out.printf("MKE_SOAK_START machines=%d lanes=%d target_ticks=%d%n", rigs.size(), lanes, duration);
        long[] timing = new long[duration];
        return new Runnable() {
            private int elapsed;
            private long last;
            private int warmup;

            @Override
            public void run() {
                long now = System.nanoTime();
                if (last == 0 && rigs.stream().allMatch(r -> r.tile.currentUse() == 0)) {
                    check(++warmup < 100, "Factories did not start");
                    return;
                }
                if (last != 0) {
                    timing[elapsed - 1] = now - last;
                }
                last = now;
                elapsed++;
                boolean finished = elapsed == duration;
                for (Rig rig : rigs) {
                    check(rig.tile.currentUse() > 0, "Idle factory " + rig.tile.getBlockPos() + " at " + elapsed);
                    if (elapsed % INTERVAL == 0 || finished) {
                        rig.verifyAndRefill(finished);
                    }
                }
                if (elapsed % 6000 == 0 || finished) {
                    long batches = rigs.stream().mapToLong(Rig::batches).sum();
                    long energy = rigs.stream().mapToLong(r -> r.supplied - r.tile.energy()).sum();
                    long water = rigs.stream().mapToLong(r -> r.water - r.waterRemaining()).sum();
                    long products = rigs.stream().mapToLong(r -> r.batches() * r.produced).sum();
                    System.out.printf(Locale.ROOT, "MKE_SOAK_BALANCE ticks=%d batches=%d items=%d water_mb=%d fe=%d avg_server_ms=%.3f%n",
                            elapsed, batches, products, water, energy, level.getServer().getAverageTickTime());
                }
                if (finished) {
                    Arrays.sort(timing, 0, elapsed - 1);
                    double mean = (double) Arrays.stream(timing).sum() / (elapsed - 1) / 1_000_000;
                    System.out.printf(Locale.ROOT, "MKE_SOAK_OK ticks=%d lanes=%d interval_mean_ms=%.3f p95_ms=%.3f max_ms=%.3f%n",
                            elapsed, lanes, mean, timing[(elapsed - 1) * 95 / 100] / 1e6, timing[elapsed - 2] / 1e6);
                    for (Rig rig : rigs) {
                        level.setBlockAndUpdate(rig.tile.getBlockPos(), Blocks.AIR.defaultBlockState());
                    }
                    onComplete.run();
                }
            }
        };
    }

    private static final class Rig {
        final RedstoneFactoryTile tile;
        final Variant variant;
        final IItemHandler slots;
        final IEnergyStorage power;
        final IFluidHandler tank;
        final List<ItemStack> feed;
        final Item product;
        final int produced;
        final int cost;
        final int waterCost;
        final long[] count;
        final long[] inserted;
        long water;
        long supplied;

        Rig(RedstoneFactoryTile tile, boolean efficient) {
            this.tile = tile;
            variant = tile.variant();
            slots = tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
            power = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
            tank = variant.hasFluidInput() ? tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(IllegalStateException::new) : null;
            count = new long[variant.lines()];
            var parts = MachineParts.get(tile);
            check(parts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), Upgrade.SPEED.getMax())), "Speed");
            if (efficient) {
                check(parts.install(1, new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), Upgrade.ENERGY.getMax())), "Energy");
            }
            ItemStack mold = ItemStack.EMPTY;
            int batchCost;
            if (variant == Variant.ULTIMATE) {
                feed = List.of(new ItemStack(Items.RAW_IRON));
                product = Items.IRON_INGOT;
                produced = 1;
                batchCost = RedstoneFactoryThermal.find(feed.get(0)).energy();
                waterCost = 0;
            } else if (variant == Variant.ULTIMATE_INDUCTION) {
                feed = List.of(new ItemStack(Items.REDSTONE, 4), new ItemStack(Items.COPPER_INGOT, 3), new ItemStack(thermal("silver_ingot")));
                product = thermal("signalum_ingot");
                produced = 4;
                batchCost = 12_000;
                waterCost = 0;
            } else {
                feed = List.of();
                mold = new ItemStack(thermal("chiller_ball_cast"));
                check(tile.insertCatalyst(mold.copy(), false).isEmpty(), "Shared mold");
                product = Items.SNOWBALL;
                var plan = RedstoneFactoryThermal.find(variant, feed, mold, new FluidStack(Fluids.WATER, 1000), null);
                produced = plan.products().get(0).stack().getCount();
                waterCost = plan.requiredFluid().getAmount();
                batchCost = 1000;
            }
            inserted = new long[variant.feedSlots()];
            cost = Math.max(1, (int) Math.ceil(batchCost / parts.factoryEnergyMultiplier()));
            verifyAndRefill(false);
        }

        void verifyAndRefill(boolean finished) {
            long pending = 0;
            for (int lane = 0; lane < count.length; lane++) {
                var output = slots.extractItem(variant.outputStart(lane), 64, false);
                if (!output.isEmpty()) {
                    check(output.is(product) && output.getCount() % produced == 0, "Unexpected output " + output);
                    count[lane] += output.getCount() / produced;
                }
                for (int extra = 1; extra < variant.outputsPerLine(); extra++) {
                    check(slots.getStackInSlot(variant.outputStart(lane) + extra).isEmpty(), "Unexpected secondary output");
                }
                for (int row = 0; row < feed.size(); row++) {
                    int index = row * count.length + lane;
                    var item = feed.get(row);
                    var actual = slots.getStackInSlot(index);
                    check(actual.isEmpty() || actual.is(item.getItem()), "Incorrect input item");
                    check(inserted[index] - actual.getCount() == count[lane] * item.getCount(), "Input ledger " + variant + " slot " + index);
                    if (!finished && actual.getCount() <= 32) {
                        int amount = 64 - actual.getCount();
                        check(slots.insertItem(index, item.copyWithCount(amount), false).isEmpty(), "Refill " + variant + " slot " + index);
                        inserted[index] += amount;
                    }
                }
                pending += tile.paid(lane);
                check(count[lane] == count[0] && tile.paid(lane) == tile.paid(0), "Lane starvation on " + variant + " lane " + lane);
                if (finished) {
                    check(count[lane] > 0, "No completed batch on " + variant + " lane " + lane);
                }
            }
            long batches = batches();
            check(supplied - tile.energy() == batches * cost + pending, "FE ledger on " + variant + " after " + batches + " batches");
            if (tank != null) {
                check(tile.catalystCount() == 1 && tile.catalystDisplay().is(thermal("chiller_ball_cast")), "Lost shared mold");
                check(water - waterRemaining() == batches * waterCost, "Water ledger after " + batches);
                if (!finished) {
                    water += tank.fill(new FluidStack(Fluids.WATER, tank.getTankCapacity(0)), IFluidHandler.FluidAction.EXECUTE);
                }
            }
            if (!finished) {
                supplied += power.receiveEnergy(power.getMaxEnergyStored(), false);
            }
        }

        long batches() {
            return Arrays.stream(count).sum();
        }

        int waterRemaining() {
            return tank == null ? 0 : tank.getFluidInTank(0).getAmount();
        }
    }

    private static Item thermal(String id) {
        return ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("thermal", id));
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException(message);
        }
    }
}
