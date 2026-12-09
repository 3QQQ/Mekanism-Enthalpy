package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.mixin.ExperienceOrbAccessor;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ExperienceCrystalTest {
    @GameTest(template = "phase2")
    public static void craftStoreAndWithdrawExactlyAcrossVanillaLevelBands(GameTestHelper test) {
        var level = test.getLevel();
        var lumium = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mekenthalpy", "lumium_ingot")));
        var amethyst = new ItemStack(Items.AMETHYST_SHARD);
        var empty = ItemStack.EMPTY;
        var grid = CraftingInput.of(3, 3, List.of(empty, amethyst, empty, lumium, new ItemStack(Items.EMERALD), lumium, empty, amethyst, empty));
        var crystal = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value().assemble(grid, level.registryAccess());
        test.assertTrue(crystal.is(PortableEquipment.EXPERIENCE_CRYSTAL.get()) && crystal.getMaxStackSize() == 1,
                "The normal workbench must craft a single portable crystal");

        var player = InnovationEquipmentTest.player(test);
        try {
            for (int[] tier : List.of(new int[] {15, 35}, new int[] {30, 107})) {
                int startingLevel = tier[0];
                int previousCost = tier[1];
                player.setExperienceLevels(startingLevel);
                player.setExperiencePoints(3);
                player.setItemInHand(InteractionHand.MAIN_HAND, crystal);
                var item = crystal.getItem();
                player.setShiftKeyDown(false);
                item.use(level, player, InteractionHand.MAIN_HAND);
                test.assertTrue(player.experienceLevel == startingLevel && player.experienceProgress == 0 && storedVolume(crystal) == 60,
                        "First store only progress in the current level");
                item.use(level, player, InteractionHand.MAIN_HAND);
                test.assertTrue(player.experienceLevel == startingLevel - 1 && player.experienceProgress == 0
                                && storedVolume(crystal) == (previousCost + 3) * 20,
                        "At a level boundary, store the exact previous experience band cost");
                var saved = ItemStack.parse(level.registryAccess(), crystal.save(level.registryAccess())).orElseThrow();
                player.setItemInHand(InteractionHand.MAIN_HAND, saved);
                player.setShiftKeyDown(true);
                item.use(level, player, InteractionHand.MAIN_HAND);
                test.assertTrue(player.experienceLevel == startingLevel && player.experienceProgress == 0 && storedVolume(saved) == 60,
                        "Restore exactly one whole level from the serialized crystal");
                item.use(level, player, InteractionHand.MAIN_HAND);
                test.assertTrue(player.experienceLevel == startingLevel && storedVolume(saved) == 0
                                && Math.round(player.experienceProgress * player.getXpNeededForNextLevel()) == 3,
                        "The last withdrawal must restore the precise partial level");
                crystal = saved;
            }
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "phase2")
    public static void automaticCollectionLeavesMendingAndMergedOrbAccountingIntact(GameTestHelper test) {
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var crystal = PortableEquipment.EXPERIENCE_CRYSTAL.toStack();
            var capacity = crystal.getCapability(Capabilities.FluidHandler.ITEM);
            int start = 199_940;
            test.assertTrue(capacity != null && capacity.fill(new FluidStack(ExperienceFluid.SOURCE.get(), start), FluidAction.EXECUTE) == start,
                    "Prepare three points of space in the actual container");
            player.setItemInHand(InteractionHand.OFF_HAND, crystal);
            player.setShiftKeyDown(true);
            crystal.getItem().use(level, player, InteractionHand.OFF_HAND);
            player.setShiftKeyDown(false);
            var loaded = ItemStack.parse(level.registryAccess(), crystal.save(level.registryAccess())).orElseThrow();
            player.setItemInHand(InteractionHand.OFF_HAND, loaded);
            var tool = new ItemStack(Items.IRON_PICKAXE);
            tool.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MENDING), 1);
            tool.setDamageValue(10);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var orb = new ExperienceOrb(level, player.getX(), player.getY(), player.getZ(), 9);
            var merged = (ExperienceOrbAccessor) orb;
            merged.mekenthalpy$setCount(2);
            level.addFreshEntity(orb);
            orb.playerTouch(player);
            test.assertTrue(tool.getDamageValue() == 0 && storedVolume(loaded) == 200_000 && player.totalExperience == 1
                            && merged.mekenthalpy$getCount() == 1 && orb.getValue() == 9 && orb.isAlive(),
                    "Only the first orb share is consumed, with five for Mending, three for the crystal, and one for the player");
            player.takeXpDelay = 0;
            orb.playerTouch(player);
            test.assertTrue(storedVolume(loaded) == 200_000 && player.totalExperience == 10 && orb.isRemoved(),
                    "A full crystal lets the final entire share reach the player");
            var drained = loaded.getCapability(Capabilities.FluidHandler.ITEM).drain(40, FluidAction.EXECUTE);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setShiftKeyDown(true);
            loaded.getItem().use(level, player, InteractionHand.OFF_HAND);
            player.setShiftKeyDown(false);
            var next = new ExperienceOrb(level, player.getX(), player.getY(), player.getZ(), 2);
            level.addFreshEntity(next);
            player.takeXpDelay = 0;
            next.playerTouch(player);
            test.assertTrue(drained.getAmount() == 40 && storedVolume(loaded) == 199_960
                    && player.totalExperience == 12 && next.isRemoved(), "Turning off collection returns the entire new orb to vanilla");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static int storedVolume(ItemStack stack) {
        return stack.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount();
    }
}
