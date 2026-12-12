package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import java.util.List;
import mekanism.api.NBTConstants;
import mekanism.api.math.FloatingLong;
import mekanism.common.registries.MekanismGases;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AddonStorageRouteGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);
    private static final List<String> DEVICES = List.of("energy_cube", "fluid_tank", "chemical_tank", "bin");

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void ultimateStorageKeepsBothInstallerRoutes(GameTestHelper test) {
        paths(test, false);
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void ultimateStorageKeepsBothWorkbenchRoutes(GameTestHelper test) {
        paths(test, true);
    }

    private static void paths(GameTestHelper test, boolean crafting) {
        if (ModList.get().isLoaded("mekanism_extras")) {
            verifyPath(test, "mekanism_extras", List.of("absolute", "supreme", "cosmic", "infinite"), crafting);
        }
        if (ModList.get().isLoaded("evolvedmekanism")) {
            verifyPath(test, "evolvedmekanism", List.of("overclocked", "quantum", "dense", "multiversal"), crafting);
        }
        test.succeed();
    }

    private static void verifyPath(GameTestHelper test, String mod, List<String> tiers, boolean crafting) {
        for (String kind : DEVICES) {
            test.setBlock(POS, Blocks.AIR);
            var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS,
                    ResourceLocation.fromNamespaceAndPath("mekanism", "ultimate_" + kind));
            var parts = MekComponentHostGameTest.install(test, tile, kind.equals("energy_cube")).serializeNBT();
            for (String tier : tiers) {
                long stock = fill(tile, kind);
                String target = tier + "_" + kind;
                if (crafting) {
                    var carried = MekCarriedPartsGameTest.harvest(test, tile);
                    if (kind.equals("bin")) {
                        var original = carried.copy();
                        int capacity = MekCarriedParts.binCapacity(carried);
                        test.assertTrue(capacity == stock + 1, "Bin capacity expected " + (stock + 1) + " but got " + capacity);
                        test.assertTrue(ItemStack.matches(original, carried), "Reading capacity must preserve " + tile.getBlockState());
                    }
                    tile = MekCarriedPartsGameTest.craftAndPlace(test, tile, carried, mod + ":" + kind + "/" + tier);
                } else {
                    tile = MekAddonComponentHostGameTest.upgrade(test, tile, mod, tier + "_tier_installer", target);
                }
                test.assertTrue(tile.getBlockState().is(ForgeRegistries.BLOCKS.getValue(ResourceLocation.fromNamespaceAndPath(mod, target)))
                                && MachineParts.get(tile).serializeNBT().equals(parts),
                        "Reach the selected tier with the original Thermal components: " + mod + ":" + target);
                verifyStock(test, tile, kind, stock);
                if (tier.equals(tiers.get(tiers.size() - 1))) {
                    var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
                    test.assertTrue(MachineParts.get(restored).serializeNBT().equals(parts), "Read back the final components");
                    verifyStock(test, restored, kind, stock);
                    if (mod.equals("evolvedmekanism") && !crafting) {
                        rejectMissingDestination(test, tile);
                        verifyStock(test, tile, kind, stock);
                    }
                }
            }
        }
        System.out.println("MKE_STORAGE_ROUTE_OK " + mod + (crafting ? " workbench" : " installer") + " 4 families x 4 tiers");
    }

    private static long fill(TileEntityMekanism tile, String kind) {
        return switch (kind) {
            case "energy_cube" -> {
                var energy = tile.getEnergyContainers(null).get(0);
                long amount = Math.min(energy.getMaxEnergy().longValue() - 1, 2_300_000_123L);
                energy.setEnergy(FloatingLong.create(amount));
                yield amount;
            }
            case "fluid_tank" -> {
                var tank = tile.getFluidTanks(null).get(0);
                int amount = Math.min(tank.getCapacity() - 1, 1_900_000_123);
                var water = new FluidStack(Fluids.WATER, amount);
                water.getOrCreateTag().putString("sample", "tier transfer");
                tank.setStack(water);
                yield amount;
            }
            case "chemical_tank" -> {
                var tank = tile.getGasTanks(null).get(0);
                long amount = Math.min(tank.getCapacity() - 1, 2_300_000_123L);
                tank.setStack(MekanismGases.OXYGEN.getStack(amount));
                yield amount;
            }
            case "bin" -> {
                var slot = tile.getInventorySlots(null).get(0);
                int count = slot.getLimit(new ItemStack(Items.STONE)) - 1;
                slot.setStack(new ItemStack(Items.STONE, count));
                var tag = slot.serializeNBT();
                tag.put(NBTConstants.LOCK_STACK, new ItemStack(Items.STONE).serializeNBT());
                slot.deserializeNBT(tag);
                yield count;
            }
            default -> throw new IllegalArgumentException(kind);
        };
    }

    private static void verifyStock(GameTestHelper test, TileEntityMekanism tile, String kind, long stock) {
        boolean matches = switch (kind) {
            case "energy_cube" -> tile.getEnergyContainers(null).get(0).getEnergy().equals(FloatingLong.create(stock));
            case "fluid_tank" -> {
                var water = tile.getFluidTanks(null).get(0).getFluid();
                yield water.getFluid() == Fluids.WATER && water.getAmount() == stock && water.hasTag()
                        && water.getTag().getString("sample").equals("tier transfer");
            }
            case "chemical_tank" -> {
                var tank = tile.getGasTanks(null).get(0);
                yield tank.getType() == MekanismGases.OXYGEN.getChemical() && tank.getStored() == stock;
            }
            case "bin" -> {
                var slot = tile.getInventorySlots(null).get(0);
                yield slot.getStack().is(Items.STONE) && slot.getCount() == stock
                        && ItemStack.of(slot.serializeNBT().getCompound(NBTConstants.LOCK_STACK)).is(Items.STONE);
            }
            default -> false;
        };
        test.assertTrue(matches, "Keep type, tags and " + stock + " contents on " + tile.getBlockState());
    }

    private static void rejectMissingDestination(GameTestHelper test, TileEntityMekanism tile) {
        var player = RedstoneFactoryGameTest.nearby(test);
        var tool = CrossSmelterGameTest.part(ResourceLocation.parse("evolvedmekanism:creative_tier_installer"));
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var pos = tile.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var before = MachineParts.get(tile).serializeNBT();
        var result = tool.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        test.assertTrue(!result.consumesAction() && tool.getCount() == 1 && test.getLevel().getBlockEntity(pos) == tile
                        && MachineParts.get(tile).serializeNBT().equals(before),
                "End-of-line storage must leave the device, its parts and the installer in place");
    }
}
