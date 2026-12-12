package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.FactoryRecipeTransfer;
import dev.mekenthalpy.integration.thermal.WetSievingRecipe;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import io.netty.buffer.Unpooled;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.*;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WetSievingGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void wetSievePaysFortyTicksAndKeepsReservationDuringEveryUpgrade(GameTestHelper test) {
        test.setBlock(POS, Variant.WET_SIEVE.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var owner = nearby(test);
        var input = inventory(tile);
        test.assertTrue(tile.variant().lines() == 1 && input.insertItem(0, new ItemStack(Items.GRAVEL, 2), false).isEmpty(), "Single wet sieve input");
        var port = tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        test.assertTrue(port.fill(new FluidStack(Fluids.LAVA, 500), FluidAction.EXECUTE) == 0
                        && port.fill(new FluidStack(Fluids.WATER, 500), FluidAction.EXECUTE) == 500, "Accept wash water only");
        var energy = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new);
        energy.receiveEnergy(960, false);
        for (int tick = 0; tick < 10; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
        }
        test.assertTrue(tile.paid(0) == 240 && tile.energy() == 720, "Pay 24 FE for each of the first ten ticks");
        var next = Variant.WET_SIEVE;
        for (var installer : List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER)) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(installer.get()));
            test.assertTrue(useInstaller(owner, tile.getBlockPos()).consumesAction(), "Upgrade the wet sieve " + next);
            next = next.next();
            tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
            test.assertTrue(tile.variant() == next && tile.paid(0) == 240 && inventory(tile).getStackInSlot(0).getCount() == 2
                            && tile.fluidStorage().contents().get(0).fluid().getAmount() == 500 && tile.energy() == 720,
                    "Preserve paid work, input and wash water through " + next);
        }
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, tile);
        test.getLevel().setBlockEntity(restored);
        var result = inventory(restored);
        int out = Variant.ULTIMATE_SIEVING.outputStart(0);
        for (int tick = 0; tick < 30; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), restored.getBlockPos(), restored.getBlockState(), restored);
        }
        test.assertTrue(result.getStackInSlot(0).isEmpty() && result.getStackInSlot(out).is(Items.SAND)
                        && result.getStackInSlot(out + 1).is(Items.FLINT) && restored.energy() == 0
                        && restored.fluidStorage().contents().get(0).fluid().isEmpty(),
                "The original batch must finish exactly once using the other 720 FE and 500 mB");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 110)
    public static void recoveryUsesExactlyThreeHundredFiftyPerLaneAndBothOutputsMustFit(GameTestHelper test) {
        test.setBlock(POS, Variant.ULTIMATE_SIEVING.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var water = tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        var items = inventory(tile);
        var recovery = CrossSmelterGameTest.part(WetSievingRecipe.RECOVERY);
        test.assertTrue(tile.canModifyAugment(0, recovery), "The stock augmentation panel accepts wash recovery");
        tile.stockAugments().setItem(0, recovery);
        test.assertTrue(!tile.canModifyAugment(1, recovery.copy()), "Allow only one recovery augment");
        for (int lane = 0; lane < 9; lane++) {
            items.setStackInSlot(lane, new ItemStack(Items.GRAVEL, 2));
        }
        water.fill(new FluidStack(Fluids.WATER, 350 * 9), FluidAction.EXECUTE);
        var outlet = tile.variant().outputStart(0);
        items.setStackInSlot(outlet + 1, new ItemStack(Items.FLINT, 64));
        tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new).receiveEnergy(960 * 9, false);
        for (int tick = 0; tick < 41; tick++) {
            RedstoneFactoryTile.tick(test.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
        }
        test.assertTrue(tile.paid(0) == 0 && tile.energy() == 960 && water.getFluidInTank(0).getAmount() == 350
                        && items.getStackInSlot(0).getCount() == 2, "The blocked coarse output reserves its own lane, water and energy");
        items.setStackInSlot(outlet + 1, ItemStack.EMPTY);
        test.runAfterDelay(43, () -> {
            for (int lane = 0; lane < 9; lane++) {
                int index = tile.variant().outputStart(lane);
                test.assertTrue(items.getStackInSlot(lane).isEmpty() && items.getStackInSlot(index).is(Items.SAND)
                                && items.getStackInSlot(index + 1).is(Items.FLINT), "Two accessible output rows at lane " + lane);
            }
            test.assertTrue(tile.energy() == 0 && water.getFluidInTank(0).isEmpty(), "Nine lanes use exactly 3,150 mB and 8,640 FE");
            System.out.println("MKE_WET_SIEVING_OK lanes=9 water=3150 energy=8640");
            test.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void wetRecipeSyncAndJeiPreviewRespectRecoveryAndIngredientCount(GameTestHelper test) {
        var recipe = WetSievingRecipe.recipes().stream().filter(value -> value.getId().equals(
                ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "wet_sieving/gravel"))).findFirst().orElseThrow();
        var packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var codec = (net.minecraft.world.item.crafting.RecipeSerializer<WetSievingRecipe>) recipe.getSerializer();
            codec.toNetwork(packet, recipe);
            var synced = codec.fromNetwork(recipe.getId(), packet);
            test.assertTrue(synced != null && FactoryRecipeTransfer.fingerprint(synced).equals(FactoryRecipeTransfer.fingerprint(recipe))
                            && synced.count() == 2 && synced.liquid(true) == 350, "JEI and server must have the same recipe");
        } finally {
            packet.release();
        }
        test.setBlock(POS, Variant.BASIC_SIEVING.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var player = nearby(test);
        var menu = (RedstoneFactoryMenu) tile.createMenu(1, player.getInventory(), player);
        tile.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new)
                .fill(new FluidStack(Fluids.WATER, 350), FluidAction.EXECUTE);
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, recipe, true) == FactoryRecipeTransfer.Result.MISSING_FLUID,
                "A normal batch still needs 500 mB");
        tile.stockAugments().setItem(0, CrossSmelterGameTest.part(WetSievingRecipe.RECOVERY));
        player.getInventory().setItem(1, new ItemStack(Items.GRAVEL));
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, recipe, true) == FactoryRecipeTransfer.Result.MISSING_ITEMS,
                "One gravel is insufficient");
        player.getInventory().setItem(1, new ItemStack(Items.GRAVEL, 2));
        test.assertTrue(FactoryRecipeTransfer.preview(menu, player, recipe, true) == FactoryRecipeTransfer.Result.OK,
                "350 mB and two gravel with recovery are sufficient");
        test.succeed();
    }
}
