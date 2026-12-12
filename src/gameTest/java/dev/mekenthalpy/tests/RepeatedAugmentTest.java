package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyboostqa")
@PrefixGameTestTemplate(false)
public final class RepeatedAugmentTest {
    @GameTest(template = "phase2", batch = "repeatedAugments", timeoutTicks = 90)
    public static void repeatedAmplifiersAndEfficiencyKeepTheirExactCountAndPaidProfile(GameTestHelper test) {
        var fast = smelter(test, new BlockPos(0, 1, 0));
        var efficient = smelter(test, new BlockPos(2, 1, 0));
        long baseFee = fast.getEnergyContainer().getEnergyPerTick();
        int baseTicks = fast.getTicksRequired();
        test.assertTrue(MachineUpgrades.installComponent(fast, EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installComponent(efficient, EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "Both original tier components must install normally");
        for (int slot = 0; slot < 3; slot++) {
            fit(test, fast, slot, EnthalpyItems.MACHINE_SPEED_AUGMENT.toStack());
        }
        for (int slot = 0; slot < 4; slot++) {
            fit(test, efficient, slot, EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack());
        }
        var excess = EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack();
        test.assertTrue(MachineUpgrades.installAugment(efficient, 4, excess) == InstallResult.INSTALL_LIMIT && excess.getCount() == 1,
                "The fifth copy must be rejected even though a socket is available");
        var efficientStats = MachineUpgrades.stats(efficient);
        test.assertTrue(efficientStats.activeAugmentMask() == 15 && efficientStats.usageMultiplier().compareTo(new BigDecimal("0.4096")) == 0,
                "Four efficiency augments must each multiply the base charge by 0.8");
        var stats = MachineUpgrades.stats(fast);
        int duration = new BigDecimal("1.331").multiply(BigDecimal.valueOf(baseTicks))
                .divide(new BigDecimal("36.125"), 0, RoundingMode.UP).intValueExact();
        long fee = new BigDecimal("36.125").multiply(BigDecimal.valueOf(baseFee)).setScale(0, RoundingMode.UP).longValueExact();
        test.assertTrue(stats.activeAugmentMask() == 7 && fast.getTicksRequired() == duration
                        && fast.getEnergyContainer().getEnergyPerTick() == fee,
                "Three amplifiers must add power and multiply the cost per operation before applying the component");
        fast.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(Items.RAW_IRON));
        fast.getEnergyContainer().setEnergy(duration * fee);
        test.runAfterDelay(5, () -> {
            var level = test.getLevel();
            var returned = MachineUpgrades.removeAugment(fast, 1);
            test.assertTrue(returned.is(EnthalpyItems.MACHINE_SPEED_AUGMENT.get()) && returned.getCount() == 1,
                    "Removing a single copy must return exactly that one item");
            var restored = (TileEntityEnergizedSmelter) BlockEntity.loadStatic(fast.getBlockPos(), fast.getBlockState(),
                    fast.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.getOperatingTicks() > 0 && restored.getTicksRequired() == duration
                            && restored.getEnergyContainer().getEnergyPerTick() == fee,
                    "Reloading a partially paid recipe must retain the saved full power and charge");
            test.runAfterDelay(duration + 4, () -> {
                test.assertTrue(restored.getEnergyContainer().getEnergy() == 0 && restored.getInventorySlots(null).stream()
                                .filter(OutputInventorySlot.class::isInstance).anyMatch(slot -> slot.getStack().is(Items.IRON_INGOT) && slot.getCount() == 1)
                                && restored.getEnergyContainer().getEnergyPerTick() == baseFee * 17,
                        "One batch must settle once and the following batch must use the two remaining boosters");
                LogUtils.getLogger().info("MKE_REPEATED_MACHINE_OK 3 amplifiers, 4 efficiencies, {} ticks, {} J", duration, duration * fee);
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "repeatedAugments", timeoutTicks = 145)
    public static void repeatedProcessingAndGeneratorEffectsAccumulateAndKeepPaidFuel(GameTestHelper test) {
        var process = new BlockPos(0, 1, 0);
        var generator = new BlockPos(2, 1, 0);
        test.setBlock(process, OrganicInfuserBlocks.BLOCK.get());
        test.setBlock(generator, CombustionDynamoBlocks.Variant.SOLID.block());
        BlockEntity infuser = test.getBlockEntity(process);
        CombustionDynamoTile dynamo = test.getBlockEntity(generator);
        test.assertTrue(MachineUpgrades.installComponent(infuser, EnthalpyItems.ATOMIC_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installComponent(dynamo, EnthalpyItems.ATOMIC_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "Install the four-slot integral components");
        for (int slot = 0; slot < 2; slot++) {
            fit(test, infuser, slot, EnthalpyItems.BYPRODUCT_ENRICHMENT_AUGMENT.toStack());
            fit(test, infuser, slot + 2, EnthalpyItems.CATALYST_RECLAMATION_AUGMENT.toStack());
            fit(test, dynamo, slot, EnthalpyItems.REACTION_CHAMBER_AUGMENT.toStack());
            fit(test, dynamo, slot + 2, EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.toStack());
        }
        var processing = MachineUpgrades.stats(infuser);
        test.assertTrue(processing.enrichmentChance().apply(5_000) == 6_500 && processing.enrichmentEnergyMultiplier() == 15_625
                        && processing.catalystUseChance(5000) == 3200
                        && processing.catalystEnergyMultiplier() == 15625, "Both probability and charge must apply separately for every copy");
        var fuel = MachineUpgrades.stats(dynamo);
        test.assertTrue(fuel.generatorPower(40) == 120 && fuel.generatorBurnTicks(200) == 312
                        && fuel.generatorFuelEnergy(12_480) == 10_108, "Each generator part must apply to the nominal fuel budget");
        dynamo.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL));
        test.runAfterDelay(6, () -> {
            var level = test.getLevel();
            var saved = dynamo.saveWithFullMetadata(level.registryAccess());
            var restored = (CombustionDynamoTile) BlockEntity.loadStatic(dynamo.getBlockPos(), dynamo.getBlockState(), saved,
                    level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.burnRemaining() > 0
                            && MachineUpgrades.removeAugment(restored, 0).is(EnthalpyItems.REACTION_CHAMBER_AUGMENT.get()),
                    "A paid stack of burn modifiers must survive readback before equipment changes");
            test.runAfterDelay(95, () -> {
                test.assertTrue(restored.burnRemaining() == 0 && restored.getInventorySlots(null).getFirst().isEmpty()
                                && restored.energy().getEnergy() == 10_108,
                        "The already paid fuel must generate precisely its saved 10,108 J after the downgrade");
                LogUtils.getLogger().info("MKE_REPEATED_DYNAMO_OK {} J paid burn, 2 enrichment and 2 catalyst augments", restored.energy().getEnergy());
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "repeatedAugments")
    public static void portablePotionAugmentsMixAndSurviveItemReadback(GameTestHelper test) {
        var level = test.getLevel();
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var legacy = (CompoundTag) EquipmentAugment.CODEC.encodeStart(ops,
                new EquipmentAugment(EnthalpyItems.ALCHEMICAL_AMPLIFIER_AUGMENT.toStack(), 1, 1, false, 0, 1, 1)).getOrThrow();
        legacy.remove("potion_duration_multiplier");
        test.assertTrue(EquipmentAugment.CODEC.parse(ops, legacy).getOrThrow().potionDurationMultiplier() == 0.75,
                "A fitted amplifier saved before the duration penalty existed must acquire the complete default effect");
        var bottle = InnovationItems.INFUSER.toStack();
        var tool = InnovationItems.INFUSER.get();
        test.assertTrue(tool.installIntegral(level, bottle, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "Fit an integral to the portable infuser");
        for (int slot = 0; slot < 2; slot++) {
            test.assertTrue(MachineUpgrades.installEquipmentAugment(level, bottle, slot, EnthalpyItems.ALCHEMICAL_AMPLIFIER_AUGMENT.toStack())
                            == InstallResult.INSTALLED, "Both copies must fit into distinct portable sockets");
        }
        test.assertTrue(MachineUpgrades.installEquipmentAugment(level, bottle, 2, EnthalpyItems.ALCHEMICAL_EXTENDER_AUGMENT.toStack())
                        == InstallResult.INSTALLED && MachineUpgrades.installEquipmentAugment(level, bottle, 3,
                                EnthalpyItems.ALCHEMICAL_EXTENDER_AUGMENT.toStack()) == InstallResult.INVALID_SLOT,
                "A portable tool must hold three augments alongside its component");
        var loaded = InnovationEquipmentTest.reload(test, bottle);
        test.assertTrue(tool.augmentPart(loaded, 1).is(EnthalpyItems.ALCHEMICAL_AMPLIFIER_AUGMENT.get())
                        && tool.augmentPart(loaded, 2).is(EnthalpyItems.ALCHEMICAL_EXTENDER_AUGMENT.get()),
                "The added slots must be carried by the item through save and readback");
        var tank = loaded.getCapability(Capabilities.FluidHandler.ITEM);
        tank.fill(PotionFluid.dose(new PotionContents(Potions.SWIFTNESS), 250), FluidAction.EXECUTE);
        InnovationEquipmentTest.fill(loaded, 250);
        var player = InnovationEquipmentTest.player(test);
        try {
            var recipient = test.makeMockPlayer(GameType.SURVIVAL);
            test.assertTrue(tool.interactLivingEntity(loaded, player, recipient, InteractionHand.MAIN_HAND).consumesAction(), "Inject one full dose");
            var effect = recipient.getEffect(MobEffects.MOVEMENT_SPEED);
            int baseDuration = Potions.SWIFTNESS.value().getEffects().getFirst().getDuration();
            test.assertTrue(effect != null && effect.getAmplifier() == 2 && effect.getDuration() == 3 * baseDuration / 2
                            && tank.getFluidInTank(0).isEmpty() && InnovationEquipmentTest.energy(loaded) == 0,
                    "Both amplifiers and the extender must apply to the one paid dose");
            test.assertTrue(tool.removeAugment(loaded, 1) && tool.augmentPart(loaded, 1).isEmpty()
                            && !tool.augmentPart(loaded, 0).isEmpty() && !tool.augmentPart(loaded, 2).isEmpty(),
                    "Removing a middle socket must leave the other saved parts installed");
            LogUtils.getLogger().info("MKE_REPEATED_PORTABLE_OK speed III, 1.5x duration, 250 mB and 250 FE");
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static TileEntityEnergizedSmelter smelter(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, MekanismBlocks.ENERGIZED_SMELTER.get());
        return test.getBlockEntity(pos);
    }

    private static void fit(GameTestHelper test, BlockEntity tile, int slot, ItemStack part) {
        test.assertTrue(MachineUpgrades.installAugment(tile, slot, part) == InstallResult.INSTALLED && part.isEmpty(),
                "Consume exactly one valid augment for slot " + slot);
    }
}
