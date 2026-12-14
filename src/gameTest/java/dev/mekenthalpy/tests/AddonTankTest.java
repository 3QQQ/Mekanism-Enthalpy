package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.IMekanismChemicalHandler;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.fluid.IMekanismFluidHandler;
import mekanism.api.math.MathUtils;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.interfaces.ISideConfiguration;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class AddonTankTest {
    private static final BlockPos STORAGE = new BlockPos(2, 1, 5);
    private static final List<Branch> BRANCHES = List.of(new Branch("mekanism", List.of("basic", "advanced", "elite", "ultimate")),
            new Branch("mekanism_extras", List.of("absolute", "supreme", "cosmic", "infinite")),
            new Branch("evolvedmekanism", List.of("overclocked", "quantum", "dense", "multiversal")));

    private record Branch(String namespace, List<String> tiers) {
        String id(String tier, String suffix) { return namespace + ":" + tier + "_" + suffix; }
    }

    private enum Medium {
        FLUID("fluid_tank"), CHEMICAL("chemical_tank");

        private final String tank;
        Medium(String tank) { this.tank = tank; }

        private ItemStack augment() {
            return (this == FLUID ? EnthalpyItems.FLUID_CAPACITY_AUGMENT : EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT).toStack();
        }

        private long capacity(long base, int times) {
            return Math.min(this == FLUID ? Integer.MAX_VALUE : Long.MAX_VALUE, MathUtils.multiplyClamped(base, times));
        }

        private Contents on(TileEntityMekanism tile) {
            return this == FLUID ? new Contents(tile.getFluidTanks(null).getFirst(), null) : new Contents(null, tile.getChemicalTanks(null).getFirst());
        }

        private Contents on(ItemStack stack) {
            if (this == FLUID) {
                var handler = (IMekanismFluidHandler) stack.getCapability(Capabilities.FluidHandler.ITEM);
                if (handler == null) throw new IllegalStateException("Missing fluid capability on " + stack);
                return new Contents(handler.getFluidTank(0, null), null);
            }
            var handler = (IMekanismChemicalHandler) stack.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.item());
            if (handler == null) throw new IllegalStateException("Missing chemical capability on " + stack);
            return new Contents(null, handler.getChemicalTank(0, null));
        }
    }

    private record Contents(IExtendedFluidTank fluid, IChemicalTank chemical) {
        long capacity() { return fluid != null ? fluid.getCapacity() : chemical.getCapacity(); }
        long stored() { return fluid != null ? fluid.getFluidAmount() : chemical.getStored(); }

        FluidStack lava(int amount) {
            var stack = new FluidStack(Fluids.LAVA, amount);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Tank QA"));
            return stack;
        }

        long insert(long amount, Action action) {
            return insert(amount, action, AutomationType.EXTERNAL);
        }

        long insert(long amount, Action action, AutomationType access) {
            if (fluid != null) return amount - fluid.insert(lava(Math.toIntExact(amount)), action, access).getAmount();
            return amount - chemical.insert(MekanismChemicals.OXYGEN.asStack(amount), action, access).getAmount();
        }

        long extract(long amount, Action action) {
            return fluid != null ? fluid.extract(Math.toIntExact(amount), action, AutomationType.MANUAL).getAmount()
                    : chemical.extract(amount, action, AutomationType.MANUAL).getAmount();
        }

        long shrink(long amount, Action action) {
            return fluid != null ? fluid.shrinkStack(Math.toIntExact(amount), action) : chemical.shrinkStack(amount, action);
        }

        void verify(GameTestHelper test, long amount, String context) {
            boolean same = amount == 0 || (fluid != null ? FluidStack.isSameFluidSameComponents(fluid.getFluid(), lava(1))
                    : chemical.getStack().is(MekanismChemicals.OXYGEN.get()));
            test.assertTrue(same && stored() == amount, context + " expected=" + amount + " actual=" + stored() + " capacity=" + capacity());
        }
    }

    @GameTest(template = "power", batch = "storageCapacity")
    public static void standaloneTanksUseTypedCapacityAndConserveOverflow(GameTestHelper test) {
        var level = test.getLevel();
        for (var medium : Medium.values()) {
            for (var branch : BRANCHES) {
                if (!ModList.get().isLoaded(branch.namespace())) continue;
                for (var tier : branch.tiers()) {
                    String id = branch.id(tier, medium.tank);
                    TileEntityMekanism tile = place(test, STORAGE, id);
                    var contents = medium.on(tile);
                    long base = contents.capacity();
                    test.assertTrue(base > 0 && MekanismMachineSupport.supports(tile) && new ItemStack(tile.getBlockState().getBlock()).is(Holding.CONTAINERS), id + " must support finite storage");
                    long fitted = medium.capacity(base, 3);
                    boolean capped = medium.capacity(base, 2) == fitted;
                    if (capped) {
                        var augment = medium.augment();
                        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                                && MachineUpgrades.installAugment(tile, 0, augment) == InstallResult.CAPACITY_LIMIT
                                && augment.getCount() == 1 && MachineUpgrades.augment(tile, 0).isEmpty(),
                                "Do not consume a part that cannot increase capacity: " + id);
                        var heldTank = new ItemStack(tile.getBlockState().getBlock());
                        test.assertTrue(MachineUpgrades.installCarriedPart(level, heldTank, -1, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                                && MachineUpgrades.installCarriedPart(level, heldTank, 0, augment) == InstallResult.CAPACITY_LIMIT
                                && augment.getCount() == 1, "Carried tank must report the same limit");
                        MachineUpgrades.removeComponent(tile);
                        // Simulate a previous save or a tier upgrade from a smaller tank. Keep the original removal/overflow assertions.
                        var lower = place(test, STORAGE.east(), "mekanism:basic_" + medium.tank);
                        equip(test, lower, medium);
                        MachineUpgrades.moveInstalledParts(lower, tile);
                    } else {
                        equip(test, tile, medium);
                    }
                    var preview = MachineAugmentPreview.capture(tile);
                    test.assertTrue(preview.standbyMask() == (capped ? 1 : 0) && preview.activeMask() == (capped ? 0 : 1),
                            "Only capacity increases count as active: " + id);
                    test.assertTrue(contents.capacity() == fitted && preview.mode() == MachineAugmentPreview.Mode.STORAGE_TANK
                                    && preview.capacity() == (int) Math.round(1_000D * fitted / base), "Installed tank limit and preview disagree on " + id);
                    var other = medium == Medium.FLUID ? Medium.CHEMICAL : Medium.FLUID;
                    test.assertTrue(MachineUpgrades.installAugment(tile, 1, other.augment()) == InstallResult.WRONG_MACHINE, "Reject the other medium on " + id);
                    long stock = fitted - 17;
                    test.assertTrue(contents.insert(stock, Action.SIMULATE) == stock && contents.stored() == 0 && contents.insert(stock, Action.EXECUTE) == stock,
                            "The real tank must accept its configured extended stock: " + id);
                    var persisted = (TileEntityMekanism) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                    level.setBlockEntity(persisted);
                    var restored = medium.on(persisted);
                    restored.verify(test, stock, "Block save/read " + id);
                    test.assertTrue(restored.capacity() == fitted && MachineUpgrades.removeAugment(persisted, 0).is(medium.augment().getItem())
                            && MachineUpgrades.removeComponent(persisted).is(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.get()), "Return the installed parts on " + id);
                    test.assertTrue(restored.capacity() == base && stock > base && restored.insert(41, Action.EXECUTE) == 0
                                    && restored.extract(13, Action.SIMULATE) == 13 && restored.shrink(13, Action.SIMULATE) == 13
                                    && restored.stored() == stock && restored.extract(7, Action.EXECUTE) == 7 && restored.shrink(6, Action.EXECUTE) == 6,
                            "A downgraded tank must reject new stock and deduct exactly the requested drain on " + id);
                    restored.verify(test, stock - 13, "Downgraded contents " + id);
                    LogUtils.getLogger().info("MKE_TANK_CAPACITY_OK {} base={} fitted={} retained={}", id, base, fitted, stock - 13);
                }
            }
            var creative = place(test, STORAGE, "mekanism:creative_" + medium.tank);
            test.assertTrue(!MekanismMachineSupport.supports(creative) && !new ItemStack(creative.getBlockState().getBlock()).is(Holding.CONTAINERS),
                    "The creative tank must keep its native behavior");
        }
        var longStorage = new ItemStack(MekanismBlocks.BASIC_CHEMICAL_TANK.get());
        longStorage.enchant(HoldingTest.enchantment(test), 4);
        long large = 9_007_199_254_740_993L;
        test.assertTrue(Holding.capacity(longStorage, large) == large * 3
                        && Holding.capacity(longStorage, Long.MAX_VALUE / 2 + 1) == Long.MAX_VALUE,
                "Large chemical capacities must use the exact long amount and saturate at Long.MAX_VALUE");
        test.succeed();
    }

    @GameTest(template = "power", batch = "storageCrafting")
    public static void installersAndWorkbenchPreserveFilledTanks(GameTestHelper test) {
        var player = InnovationEquipmentTest.player(test);
        try {
            var operator = test.makeMockPlayer(GameType.SURVIVAL);
            operator.setUUID(player.getUUID());
            for (var medium : Medium.values()) {
                for (var branch : BRANCHES) {
                    if (!ModList.get().isLoaded(branch.namespace())) continue;
                    upgradeChain(test, player, operator, branch, medium, true);
                    upgradeChain(test, player, operator, branch, medium, false);
                }
            }
            test.succeed();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static void upgradeChain(GameTestHelper test, ServerPlayer player, Player operator, Branch branch, Medium medium, boolean installer) {
        var level = test.getLevel();
        boolean baseGame = branch.namespace().equals("mekanism");
        String initialId = "mekanism:" + (baseGame ? "basic_" : "ultimate_") + medium.tank;
        var initial = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(initialId)).orElseThrow().getDefaultInstance();
        long base = medium.on(initial).capacity();
        var holding = HoldingTest.enchantment(test);
        var held = NativeStorageHoldingTest.anvil(test, player, holding, initial);
        test.assertTrue(MachineUpgrades.installCarriedPart(level, held, -1, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installCarriedPart(level, held, 0, medium.augment()) == InstallResult.INSTALLED
                        && medium.on(held).capacity() == medium.capacity(base, 9), "The bench must equip the held tank with its real typed capacity");
        long stock = medium.on(held).capacity() - 37;
        test.assertTrue(medium.on(held).insert(stock, Action.EXECUTE, AutomationType.MANUAL) == stock, "Fill the held tank past its tier's stock limit");
        test.assertTrue(MachineUpgrades.removeCarriedPart(level, held, 0).is(medium.augment().getItem()) && medium.on(held).capacity() == medium.capacity(base, 6)
                        && medium.on(held).insert(17, Action.EXECUTE) == 0 && medium.on(held).shrink(9, Action.EXECUTE) == 9,
                "Removing a carried augment must recalculate the remaining integral and preserve the excess");
        stock -= 9;
        medium.on(held).verify(test, stock, "Portable over-capacity withdrawal");
        test.assertTrue(MachineUpgrades.installCarriedPart(level, held, 0, medium.augment()) == InstallResult.INSTALLED, "Reinstall the recovered capacity part");
        var pos = test.absolutePos(STORAGE);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, held);
        medium.on(tile).verify(test, stock, "First placement");

        for (String tier : branch.tiers()) {
            if (baseGame && tier.equals("basic")) continue;
            String target = branch.id(tier, medium.tank);
            if (installer) {
                var tool = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(branch.id(tier, "tier_installer"))).orElseThrow().getDefaultInstance();
                tile = (TileEntityMekanism) NativeStorageHoldingTest.upgrade(test, operator, pos, tool);
                test.assertTrue(operator.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(), "The survival installer must be consumed");
            } else {
                var drop = NativeStorageHoldingTest.dismantle(test, tile);
                medium.on(drop).verify(test, stock, "Real loot before crafting " + target);
                var result = craft(test, branch.namespace(), medium.tank, tier, drop);
                test.assertTrue(!result.isEmpty() && EnchantmentHelper.getItemEnchantmentLevel(holding, result) == 4,
                        "The real workbench must transfer Holding and preserve its valid output: " + target);
                medium.on(result).verify(test, stock, "Crafted " + target);
                tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, result);
            }
            var expectedItem = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(target)).orElseThrow().getDefaultInstance();
            var restored = (TileEntityMekanism) BlockEntity.loadStatic(pos, tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            level.setBlockEntity(restored);
            tile = restored;
            var contents = medium.on(tile);
            test.assertTrue(tile.getBlockState().getBlock().asItem() == expectedItem.getItem() && contents.capacity() == medium.capacity(medium.on(expectedItem).capacity(), 9)
                            && MachineUpgrades.component(tile).is(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.get()) && MachineUpgrades.augment(tile, 0).is(medium.augment().getItem()),
                    "Restore exact parts, enchantment and tier capacity: " + target);
            contents.verify(test, stock, "Restored " + target);
            long high = medium == Medium.CHEMICAL ? 2_300_000_123L : 1_900_000_123L;
            if (stock < high && high <= contents.capacity()) {
                test.assertTrue(contents.insert(high - stock, Action.EXECUTE) == high - stock, "The higher tier must accept the additional measured supply");
                stock = high;
            }
        }
        if (installer && branch.namespace().equals("evolvedmekanism")) {
            var tool = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("evolvedmekanism:creative_tier_installer")).orElseThrow().getDefaultInstance();
            operator.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var result = tool.useOn(new UseOnContext(operator, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
            test.assertTrue(!result.consumesAction() && operator.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1 && level.getBlockEntity(pos) == tile,
                    "An incompatible creative installer must leave the original fitted tank and installer in place");
        }
        var finalDrop = NativeStorageHoldingTest.dismantle(test, tile);
        medium.on(finalDrop).verify(test, stock, "Final carried amount");
        if (branch.namespace().equals("evolvedmekanism")) {
            test.assertTrue(craft(test, branch.namespace(), medium.tank, "creative", finalDrop).isEmpty(), "A creative conversion must not consume fitted parts");
            test.assertTrue(!craft(test, branch.namespace(), medium.tank, "creative", finalDrop.getItem().getDefaultInstance()).isEmpty(),
                    "The same creative recipe must accept a plain multiversal tank");
        }
        LogUtils.getLogger().info("MKE_TANK_UPGRADE_OK branch={} kind={} path={} amount={} holding=4", branch.namespace(), medium,
                installer ? "installer" : "crafting", stock);
    }

    static ItemStack craft(GameTestHelper test, String namespace, String tank, String tier, ItemStack source) {
        var level = test.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath(namespace, tank + "/" + tier);
        var recipe = (CraftingRecipe) level.getRecipeManager().byKey(id).orElseThrow(() -> new IllegalStateException("Missing recipe " + id)).value();
        var ingredients = new ArrayList<ItemStack>();
        for (var ingredient : recipe.getIngredients()) ingredients.add(ingredient.getItems()[0].copy());
        ingredients.set(4, source);
        var grid = CraftingInput.of(3, 3, ingredients);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(holder -> holder.value().assemble(grid, level.registryAccess())).orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "power", batch = "storagePipes", timeoutTicks = 150)
    public static void actualMekanismPipesResumeOnlyWhenTheTargetHasSpace(GameTestHelper test) {
        var rigs = new ArrayList<PipeRig>();
        var level = test.getLevel();
        for (var medium : Medium.values()) {
            var pos = new BlockPos(1, 1, medium == Medium.FLUID ? 6 : 12);
            String id = (ModList.get().isLoaded("mekanism_extras") ? "mekanism_extras:absolute_" : "mekanism:advanced_") + medium.tank;
            var sourceTile = place(test, pos, "mekanism:basic_" + medium.tank);
            var targetTile = place(test, pos.east(2), id);
            equip(test, targetTile, medium);
            var source = medium.on(sourceTile);
            var target = medium.on(targetTile);
            long cap = target.capacity();
            test.assertTrue(source.insert(4_000, Action.EXECUTE) == 4_000 && target.insert(cap - 41, Action.EXECUTE) == cap - 41, "Prepare two real transport endpoints");
            var pipePos = test.absolutePos(pos.east());
            LongSupplier inPipe;
            if (medium == Medium.FLUID) {
                level.setBlockAndUpdate(pipePos, MekanismBlocks.ULTIMATE_MECHANICAL_PIPE.get().defaultBlockState());
                var pipe = ((TileEntityMechanicalPipe) level.getBlockEntity(pipePos)).getTransmitter();
                pipe.setConnectionTypeRaw(Direction.WEST, ConnectionType.PULL);
                pipe.onModeChange(Direction.WEST);
                pipe.refreshConnections();
                inPipe = () -> pipe.getBufferWithFallback().getAmount();
            } else {
                for (var tile : List.of(sourceTile, targetTile)) {
                    var config = ((ISideConfiguration) tile).getConfig().getConfig(TransmissionType.CHEMICAL);
                    for (var side : RelativeSide.values()) config.setDataType(tile == sourceTile ? DataType.OUTPUT : DataType.INPUT, side);
                    config.setEjecting(false);
                }
                level.setBlockAndUpdate(pipePos, MekanismBlocks.ULTIMATE_PRESSURIZED_TUBE.get().defaultBlockState());
                var pipe = ((TileEntityPressurizedTube) level.getBlockEntity(pipePos)).getTransmitter();
                pipe.setConnectionTypeRaw(Direction.WEST, ConnectionType.PULL);
                pipe.onModeChange(Direction.WEST);
                pipe.refreshConnections();
                inPipe = () -> pipe.getBufferWithFallback().getAmount();
            }
            rigs.add(new PipeRig(medium, targetTile, source, target, inPipe, cap));
        }
        test.startSequence().thenExecuteAfter(35, () -> {
            for (var rig : rigs) {
                rig.check(test, rig.cap, 0);
                MachineUpgrades.removeAugment(rig.targetTile, 0);
                test.assertTrue(rig.target.extract(97, Action.EXECUTE) == 97, "The overfilled target must release exactly 97");
            }
        }).thenExecuteAfter(25, () -> {
            for (var rig : rigs) {
                rig.check(test, rig.cap - 97, 97);
                test.assertTrue(MachineUpgrades.installAugment(rig.targetTile, 0, rig.medium.augment()) == InstallResult.INSTALLED, "Restore the original receiving capacity");
            }
        }).thenExecuteAfter(35, () -> {
            for (var rig : rigs) {
                rig.check(test, rig.cap, 97);
                LogUtils.getLogger().info("MKE_TANK_PIPE_OK {} target={} withdrawn=97 remaining_upstream={}", rig.medium, rig.cap, rig.source.stored() + rig.inPipe.getAsLong());
            }
        }).thenSucceed();
    }

    private record PipeRig(Medium medium, TileEntityMekanism targetTile, Contents source, Contents target, LongSupplier inPipe, long cap) {
        void check(GameTestHelper test, long wanted, long removed) {
            target.verify(test, wanted, "Actual pipe destination");
            test.assertTrue(source.stored() + inPipe.getAsLong() + target.stored() + removed == cap - 41 + 4_000,
                    "The source, network, target and manual withdrawal must balance");
        }
    }

    private static void equip(GameTestHelper test, TileEntityMekanism tile, Medium medium) {
        test.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(tile, 0, medium.augment()) == InstallResult.INSTALLED,
                "Install the matching component and capacity augment on " + tile.getBlockState());
    }

    private static TileEntityMekanism place(GameTestHelper test, BlockPos pos, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        test.setBlock(pos, Blocks.AIR);
        test.setBlock(pos, block);
        return test.getBlockEntity(pos);
    }
}
