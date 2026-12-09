package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.portable.FlorbItem;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class PortableFluidsIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);

    @GameTest(template = "phase2", timeoutTicks = 125, batch = "redstoneLiquid")
    public static void redstoneMeltsAndPlacedFluidsHaveTheirNativeEffects(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(MACHINE, RockMelterBlocks.Variant.MACHINE.block());
        RockMelterTile melter = test.getBlockEntity(MACHINE);
        melter.getInventorySlots(null).get(1).setStack(new ItemStack(Items.REDSTONE));
        melter.energy().setEnergy(8_000);
        var redstone = test.absolutePos(MACHINE.above(2));
        var glowstone = redstone.west(2);
        var lamp = redstone.east();
        for (var direction : Direction.values()) {
            if (direction != Direction.EAST) {
                level.setBlockAndUpdate(redstone.relative(direction), Blocks.STONE.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(lamp, Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(redstone, EnthalpyFluids.REDSTONE.get().defaultFluidState().createLegacyBlock());
        level.setBlockAndUpdate(glowstone, EnthalpyFluids.GLOWSTONE.get().defaultFluidState().createLegacyBlock());
        test.assertTrue(level.getBlockState(lamp).getValue(BlockStateProperties.LIT),
                "Liquid redstone must power its neighboring lamp");
        test.assertTrue(level.getBlockState(glowstone).getLightEmission(level, glowstone) == 15,
                "Liquid glowstone must emit light level 15");
        level.removeBlock(redstone, false);
        level.removeBlock(glowstone, false);
        test.runAfterDelay(100, () -> {
            test.assertTrue(melter.outputTank(0).getFluid().is(EnthalpyFluids.REDSTONE.get())
                            && melter.outputTank(0).getFluidAmount() == 100
                            && melter.getInventorySlots(null).get(1).isEmpty() && melter.energy().getEnergy() == 0,
                    "The melter must spend 8,000 J and produce exactly 100 mB from one redstone dust");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "enderLiquid")
    public static void placedResonantEnderUsesTheLivingEntityTeleport(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(MACHINE);
        for (var floor : BlockPos.betweenClosed(origin.offset(-9, -1, -9), origin.offset(9, -1, 9))) {
            level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
        }
        var ender = EnthalpyFluids.ENDER.get().defaultFluidState().createLegacyBlock();
        level.setBlockAndUpdate(origin, ender);
        var pig = EntityType.PIG.create(level);
        pig.setPos(Vec3.atBottomCenterOf(origin));
        pig.getRandom().setSeed(3481);
        pig.tickCount = 25;
        test.assertTrue(level.addFreshEntity(pig), "The teleport requires a live entity");
        ender.entityInside(level, origin, pig);
        test.assertTrue(pig.blockPosition().distManhattan(origin) >= 4, "Contact with resonant ender must teleport a live entity");
        pig.discard();
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 115, batch = "syrupRefinery")
    public static void sapRefineryConservesVolumeAndItsSyrupCanBePackaged(GameTestHelper test) {
        test.setBlock(MACHINE, FractionatorBlocks.Variant.MACHINE.block());
        FractionatorTile refinery = test.getBlockEntity(MACHINE);
        refinery.tank(0, 0).setStack(new FluidStack(EnthalpyFluids.SAP.get(), 1_000));
        refinery.energy().setEnergy(4_000);
        test.runAfterDelay(98, () -> {
            test.assertTrue(refinery.tank(0, 0).isEmpty() && refinery.energy().getEnergy() == 0
                            && refinery.tank(0, 1).getFluid().is(EnthalpyFluids.SYRUP.get())
                            && refinery.tank(0, 1).getFluidAmount() == 250
                            && refinery.tank(0, 2).getFluid().is(Fluids.WATER) && refinery.tank(0, 2).getFluidAmount() == 750,
                    "One batch of SAP must become exactly 250 mB syrup and 750 mB water");
            test.assertTrue(PortableEquipment.SYRUP_BOTTLE.get().getDefaultInstance().get(DataComponents.FOOD)
                            .usingConvertsTo().orElseThrow().is(Items.GLASS_BOTTLE),
                    "Drinking syrup returns an empty glass bottle");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 270, batch = "liquidExperiencePipe")
    public static void aCentrifugeSendsExperienceThroughMekPipeForExactBottleRecovery(GameTestHelper test) {
        var world = test.getLevel();
        test.setBlock(MACHINE, SolidProcessorBlocks.Variant.CENTRIFUGE.block());
        SolidProcessorTile centrifuge = test.getBlockEntity(MACHINE);
        var origin = centrifuge.getBlockPos();
        var side = RelativeSide.BACK.getDirection(centrifuge.getDirection());
        var target = origin.relative(side, 2);
        world.setBlockAndUpdate(origin.relative(side), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        world.setBlockAndUpdate(target, FluidTransposerBlocks.Variant.MACHINE.block().defaultBlockState());
        var transposer = (FluidTransposerTile) world.getBlockEntity(target);
        var inlet = List.of(RelativeSide.values()).stream()
                .filter(port -> port.getDirection(transposer.getDirection()) == side.getOpposite()).findFirst().orElseThrow();
        transposer.getConfig().getConfig(TransmissionType.FLUID).setDataType(DataType.INPUT, inlet);
        transposer.getConfig().sideChanged(TransmissionType.FLUID, inlet);
        centrifuge.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        centrifuge.getInventorySlots(null).get(0).setStack(new ItemStack(Items.EXPERIENCE_BOTTLE));
        transposer.getInventorySlots(null).get(0).setStack(new ItemStack(Items.GLASS_BOTTLE));
        centrifuge.energy().setEnergy(2_500);
        test.runAfterDelay(120, () -> {
            test.assertTrue(centrifuge.getInventorySlots(null).get(1).getStack().is(Items.GLASS_BOTTLE)
                            && centrifuge.liquid().isEmpty() && centrifuge.energy().getEnergy() == 0
                            && transposer.inputTank().getFluid().is(ExperienceFluid.SOURCE.get())
                            && transposer.inputTank().getFluidAmount() == 250,
                    "A centrifuged XP bottle must send exactly 250 mB through the physical pipe");
            test.assertTrue(ExperienceFluid.SOURCE.get().defaultFluidState().createLegacyBlock().isAir(),
                    "Liquid XP must stay inside inventory and machine tanks");
            transposer.energy().setEnergy(2_000);
            test.runAfterDelay(74, () -> {
                test.assertTrue(transposer.getInventorySlots(null).get(1).getStack().is(Items.EXPERIENCE_BOTTLE)
                                && transposer.inputTank().isEmpty() && transposer.energy().getEnergy() == 0,
                        "Packaging must consume the same volume and return one bottle");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "florbTransfer")
    public static void florbTransfersOnlyFullBucketsAndKeepsFluidComponentsOnDisk(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(MACHINE);
        level.setBlockAndUpdate(pos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var port = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var contents = new FluidStack(EnthalpyFluids.SYRUP.get(), 1_000);
        contents.set(DataComponents.CUSTOM_NAME, Component.literal("Test syrup"));
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var shell = PortableEquipment.FLORB.get().getDefaultInstance();
        var tank = shell.getCapability(Capabilities.FluidHandler.ITEM);
        test.assertTrue(tank.fill(contents.copyWithAmount(999), FluidAction.EXECUTE) == 0
                        && tank.fill(new FluidStack(ExperienceFluid.SOURCE.get(), 1_000), FluidAction.EXECUTE) == 0,
                "A Florb only accepts one full bucket of world-placeable fluid");
        test.assertTrue(port.fill(contents, FluidAction.EXECUTE) == 1_000, "A MEK tank must accept component-tagged syrup");
        player.setItemInHand(InteractionHand.MAIN_HAND, shell);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        test.assertTrue(shell.getItem().onItemUseFirst(shell, context).consumesAction() && port.getFluidInTank(0).isEmpty(),
                "Taking one bucket from the real MEK tank must empty it");
        var registries = level.registryAccess();
        var saved = ItemStack.parse(registries, player.getMainHandItem().save(registries)).orElseThrow();
        var savedContents = FlorbItem.contents(saved);
        test.assertTrue(FluidStack.isSameFluidSameComponents(contents, savedContents) && savedContents.getAmount() == 1_000,
                "A filled shell must read back the same fluid, quantity and components, got " + saved.save(registries));
        player.setItemInHand(InteractionHand.MAIN_HAND, saved);
        test.assertTrue(saved.getItem().onItemUseFirst(saved, new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                        && FlorbItem.contents(player.getMainHandItem()).isEmpty() && port.getFluidInTank(0).getAmount() == 1_000,
                "One bucket must return to the same native tank without duplication");
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 100, batch = "florbProjectile")
    public static void aRealThrownFlorbPlacesOneSourceAndReturnsItsShell(GameTestHelper test) {
        throwFlorbAtWall(test, false);
    }

    @GameTest(template = "phase2", timeoutTicks = 100, batch = "florbBlocked")
    public static void aFlorbReturnsItsContentsIfTheTargetAlreadyHasAFluidSource(GameTestHelper test) {
        throwFlorbAtWall(test, true);
    }

    private static void throwFlorbAtWall(GameTestHelper test, boolean blocked) {
        var level = test.getLevel();
        var origin = test.absolutePos(MACHINE);
        var chunk = new ChunkPos(origin);
        // Isolate the shot and the recovered shell from projectiles and flowing liquids in nearby ground-level fixtures.
        var start = new BlockPos(chunk.getMinBlockX() + 6, origin.getY() + (blocked ? 165 : 150), chunk.getMinBlockZ() + 5);
        var wall = start.south(3);
        var target = wall.north().above();
        for (var floor : BlockPos.betweenClosed(start.below().west(), wall.below().east())) {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        }
        for (int y = 0; y <= 3; y++) {
            level.setBlockAndUpdate(wall.above(y), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
        if (blocked) {
            level.setBlockAndUpdate(target, Fluids.WATER.defaultFluidState().createLegacyBlock());
        }
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(start));
        player.setYRot(0);
        player.setXRot(0);
        var shell = PortableEquipment.FLORB.get().getDefaultInstance();
        shell.getCapability(Capabilities.FluidHandler.ITEM).fill(new FluidStack(EnthalpyFluids.SYRUP.get(), 1_000), FluidAction.EXECUTE);
        player.setItemInHand(InteractionHand.MAIN_HAND, shell);
        test.assertTrue(shell.getItem().use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction() && shell.isEmpty(),
                "The survival throw must launch an entity and remove exactly one shell");
        var area = new AABB(Vec3.atLowerCornerOf(start.below().north().west()), Vec3.atLowerCornerOf(wall.above(4).south(2).east(2)));
        var flying = level.getEntities(PortableEquipment.THROWN_FLORB.get(), area, entity -> true).getFirst();
        var saved = flying.saveWithoutId(new CompoundTag());
        var restored = PortableEquipment.THROWN_FLORB.get().create(level);
        restored.load(saved);
        test.assertTrue(FlorbItem.contents(restored.getItem()).getAmount() == 1_000
                        && FlorbItem.contents(restored.getItem()).is(EnthalpyFluids.SYRUP.get()),
                "A flying shell must serialize the bucket it is carrying");
        test.succeedWhen(() -> {
            var drops = level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(PortableEquipment.FLORB.get()));
            var expected = blocked ? Fluids.WATER : EnthalpyFluids.SYRUP.get();
            test.assertTrue(level.getFluidState(target).isSource() && level.getFluidState(target).is(expected) && drops.size() == 1,
                    "Expected one source at " + target + " and one shell, found " + level.getFluidState(target) + " and " + drops
                            + ". Projectile stopped at " + flying.position());
            var recovered = FlorbItem.contents(drops.getFirst().getItem());
            test.assertTrue(blocked ? recovered.is(EnthalpyFluids.SYRUP.get()) && recovered.getAmount() == 1_000 : recovered.isEmpty(),
                    "The shell must keep exactly one bucket only when placement is blocked, recovered " + recovered
                            + " at " + drops.getFirst().position() + " for " + target + ". Projectile stopped at " + flying.position());
        });
    }
}
