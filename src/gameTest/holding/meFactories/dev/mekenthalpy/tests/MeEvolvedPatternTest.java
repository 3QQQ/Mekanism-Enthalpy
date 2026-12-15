package dev.mekenthalpy.tests;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import java.util.List;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class MeEvolvedPatternTest {
    private static final BlockPos POS = new BlockPos(2, 2, 2);

    @GameTest(template = "phase2", batch = "meEvolved")
    public static void oneInventoryAcrossReloadAndExtraction(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        var pattern = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.IRON_NUGGET), 9)));
        for (String name : List.of("me_alloyer", "me_chemixer", "me_solidification_chamber", "me_thermalizer")) {
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("mekenergistics:" + name));
            if (block.isEmpty()) continue;
            test.setBlock(POS, block.get());
            TileEntityMekanism machine = test.getBlockEntity(POS);
            var slots = ((MeAeMachine) machine).getPatternSlots();
            test.assertTrue(slots.size() > 1 && machine.getInventorySlots(null).containsAll(slots), "Detached provider slots " + name);
            slots.getFirst().setStack(pattern.copy());
            slots.getLast().setStack(pattern.copy());
            var saved = machine.saveWithoutMetadata(registries);
            test.getLevel().removeBlockEntity(machine.getBlockPos());
            test.setBlock(POS, Blocks.AIR);
            test.setBlock(POS, block.get());
            TileEntityMekanism restored = test.getBlockEntity(POS);
            restored.loadWithComponents(saved, registries);
            var after = ((MeAeMachine) restored).getPatternSlots();
            test.assertTrue(ItemStack.matches(after.getFirst().getStack(), pattern) && ItemStack.matches(after.getLast().getStack(), pattern),
                    "Pattern missing after reload " + name);
            after.getFirst().setStack(ItemStack.EMPTY);
            test.assertTrue(restored.getInventorySlots(null).stream().filter(slot -> ItemStack.matches(slot.getStack(), pattern)).count() == 1,
                    "Removed pattern stayed in native inventory " + name);
            var removed = restored.saveWithoutMetadata(registries);
            restored.loadWithComponents(removed, registries);
            test.assertTrue(after.getFirst().isEmpty() && ItemStack.matches(after.getLast().getStack(), pattern),
                    "Removed pattern came back " + name);
            test.getLevel().removeBlockEntity(restored.getBlockPos());
            test.setBlock(POS, Blocks.AIR);
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "meEvolved")
    public static void retainedMoldAcceptsTwoFluidsInEitherOrder(GameTestHelper test) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("mekenergistics:me_solidification_chamber"));
        if (block.isPresent()) {
            var mold = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("evolvedmekanism:mold_ingot")).orElseThrow();
            var iron = AEFluidKey.of(BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse("evolvedmekanism:molten_iron")).orElseThrow());
            var oxygen = AEFluidKey.of(BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse("mekanism:oxygen")).orElseThrow());
            for (int scenario = 0; scenario < 3; scenario++) {
                test.setBlock(POS, block.get());
                TileEntityMekanism tile = test.getBlockEntity(POS);
                var slot = tile.getInventorySlots(null).getFirst();
                var ports = ((MeAeMachine) tile).getPatternInputLayout();
                if (scenario != 2) slot.setStack(new ItemStack(mold));
                KeyCounter[] inputs = switch (scenario) {
                    case 0 -> new KeyCounter[]{input(iron, 90), input(oxygen, 90)};
                    case 1 -> new KeyCounter[]{input(oxygen, 90), input(iron, 90)};
                    default -> new KeyCounter[]{input(AEItemKey.of(mold), 1), input(iron, 90), input(oxygen, 90)};
                };
                var tanks = tile.getFluidTanks(null);
                test.assertTrue(ports.maxAcceptedCopies(inputs) > 0 && tanks.getFirst().isEmpty() && tanks.getLast().isEmpty(),
                        "Solidifier simulation failed or changed the tanks " + scenario);
                test.assertTrue(ports.route(inputs) && slot.getStack().is(mold) && slot.getCount() == 1
                        && iron.equals(AEFluidKey.of(tanks.getFirst().getFluid())) && tanks.getFirst().getFluidAmount() == 90
                        && oxygen.equals(AEFluidKey.of(tanks.getLast().getFluid())) && tanks.getLast().getFluidAmount() == 90,
                        "Solidifier routed inputs incorrectly " + scenario);
                test.getLevel().removeBlockEntity(tile.getBlockPos());
                test.setBlock(POS, Blocks.AIR);
            }
        }
        test.succeed();
    }

    private static KeyCounter input(AEKey key, int amount) {
        var counter = new KeyCounter();
        counter.add(key, amount);
        return counter;
    }
}
