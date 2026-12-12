package dev.mekenthalpy.tests;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.FractionatorBlocks.Variant;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.recipe.FractionatingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mekanism.api.RelativeSide;
import mekanism.api.Upgrade;
import mekanism.api.recipes.FluidToFluidRecipe;
import mekanism.api.security.SecurityMode;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.WorldUtils;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FractionatorIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "phase2", batch = "fractionatingByproductAugments", timeoutTicks = 150)
    public static void bothFractionationAugmentsKeepPaidSamplesAndProtectFluidOutputs(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var server = level.getServer();
        var selected = List.copyOf(server.getPackRepository().getSelectedIds());
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("mke-fractionation-augments-qa");
        var data = pack.resolve("data/mekenthalpy/recipe/organics");
        Files.createDirectories(data);
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"pack":{"pack_format":48,"description":"Fractionation augment QA"}}
                """);
        Files.writeString(data.resolve("distill_crude_oil.json"), """
                {"type":"mekenthalpy:fractionating","input":{"tag":"c:crude_oil","amount":100},
                 "light":{"id":"mekenthalpy:light_oil","amount":60},"heavy":{"id":"mekenthalpy:heavy_oil","amount":40},
                 "residue":{"result":{"id":"mekenthalpy:bitumen","count":2},"chance_per_10000":9000},
                 "ticks":10,"energy_per_tick":50}
                """);
        Files.writeString(data.resolve("distill_light_oil.json"), """
                {"type":"mekenthalpy:fractionating","input":{"tag":"c:light_oil","amount":100},
                 "light":{"id":"mekenthalpy:refined_fuel","amount":100},
                 "residue":{"result":{"id":"mekanism:dust_sulfur"},"chance_per_10000":0},"ticks":10,"energy_per_tick":50}
                """);
        server.getPackRepository().reload();
        var withFixture = new ArrayList<>(selected);
        withFixture.add("file/mke-fractionation-augments-qa");
        server.reloadResources(withFixture).join();

        var machine = place(test, MACHINE, Variant.MACHINE);
        var bitumen = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekenthalpy:bitumen")).orElseThrow();
        test.assertTrue(MachineUpgrades.installComponent(machine, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(machine, 0, EnthalpyItems.BYPRODUCT_OVERFLOW_AUGMENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(machine, 1, EnthalpyItems.BYPRODUCT_ENRICHMENT_AUGMENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED, "Both standard augments must fit the stock machine");
        machine.getInventorySlots(null).get(1).setStack(new ItemStack(bitumen, 63));
        test.assertTrue(port(test, machine, RelativeSide.BACK).fill(EnthalpyFluids.CRUDE_OIL.asStack(100), FluidAction.EXECUTE) == 100,
                "Input the exact crude oil dose through the real fluid port");
        machine.energy().setEnergy(189);

        var disabled = place(test, new BlockPos(2, 1, 0), Variant.MACHINE);
        test.assertTrue(MachineUpgrades.installComponent(disabled, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(disabled, 0, EnthalpyItems.BYPRODUCT_ENRICHMENT_AUGMENT.toStack())
                        == MachineUpgrades.InstallResult.INSTALLED, "Install just enrichment on a machine with no enabled residue");
        disabled.getInventorySlots(null).get(1).setStack(new ItemStack(bitumen, 64));
        disabled.tank(0, 0).setStack(EnthalpyFluids.LIGHT_OIL.asStack(100));
        disabled.energy().setEnergy(630);

        test.runAfterDelay(6, () -> {
            var registries = level.registryAccess();
            var snapshot = machine.saveWithoutMetadata(registries);
            var sampled = snapshot.getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND).getCompound(0);
            test.assertTrue(machine.progress(0) == 3 && machine.energy().getEnergy() == 0
                            && sampled.getInt("enrichment_energy") == 12_500
                            && ItemStack.matches(ItemStack.parseOptional(registries, sampled.getCompound("residue")), new ItemStack(bitumen, 2)),
                    "A 90% chance at 1.15x must lock two residue items and the 1.25x cost");
            var player = nearbyPlayer(test, machine.getBlockPos());
            FractionatorTile factory;
            try {
                factory = upgrade(test, player, machine, MekanismItems.BASIC_TIER_INSTALLER.asStack());
            } finally {
                server.getPlayerList().remove(player);
            }
            var migrated = factory.saveWithoutMetadata(registries).getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND).getCompound(0);
            test.assertTrue(factory.lineCount() == 3 && factory.progress(0) == 3 && sampled.equals(migrated)
                            && MachineUpgrades.stats(factory).activeAugmentMask() == 3,
                    "Tier replacement must preserve the sampled stack, progress and both installed parts");
            var enrichment = MachineUpgrades.removeAugment(factory, 1);
            var overflow = MachineUpgrades.removeAugment(factory, 0);
            factory.energy().setEnergy(441);

            test.runAfterDelay(4, () -> {
                test.assertTrue(factory.progress(0) == 3 && factory.energy().getEnergy() == 441
                                && factory.tank(0, 0).getFluidAmount() == 100,
                        "Removing overflow must restore backpressure on the same partially paid residue");
                test.assertTrue(MachineUpgrades.installAugment(factory, 0, overflow) == MachineUpgrades.InstallResult.INSTALLED,
                        "Restore only overflow, and leave the enrichment removed");
                factory.fluidPort(0).setStack(EnthalpyFluids.CRUDE_OIL.asStack(200));
                int full = factory.fluidPort(1).getCapacity();
                factory.fluidPort(1).setStack(EnthalpyFluids.LIGHT_OIL.asStack(full));
                factory.energy().setEnergy(941);

                test.runAfterDelay(3, () -> {
                    test.assertTrue(factory.progress(0) == 3 && factory.progress(1) == 0 && factory.progress(2) == 0
                                    && factory.energy().getEnergy() == 941 && factory.fluidPort(2).isEmpty(),
                            "Overflow must respect a full shared product tank and retain the old paid sample");
                    test.assertTrue(port(test, factory, RelativeSide.LEFT).drain(120, FluidAction.EXECUTE).getAmount() == 120,
                            "Open exactly enough shared light tank capacity for two batches");
                    test.runAfterDelay(14, () -> {
                        try {
                            test.assertTrue(factory.energy().getEnergy() == 0 && factory.getInventorySlots(null).get(1).getCount() == 64,
                                    "Two resulting batches must pay exactly once and retain all residue that fits");
                            test.assertTrue(factory.fluidPort(0).isEmpty() && factory.fluidPort(1).getFluidAmount() == full
                                            && FluidStack.matches(factory.fluidPort(2).getFluid(), EnthalpyFluids.HEAVY_OIL.asStack(80)),
                                    "Both shared product tanks must settle exactly two batches");
                            test.assertTrue(disabled.energy().getEnergy() == 0 && disabled.tank(0, 0).isEmpty()
                                            && disabled.tank(0, 1).getFluidAmount() == 100
                                            && ItemStack.matches(disabled.getInventorySlots(null).get(1).getStack(), new ItemStack(bitumen, 64)),
                                    "Enrichment must not activate a disabled residue or require space for it");
                            verifyIndependentResidueOutputs(test, factory, bitumen, enrichment, selected);
                        } catch (RuntimeException | Error failure) {
                            server.reloadResources(selected).join();
                            throw failure;
                        }
                    });
                });
            });
        });
    }

    private static void verifyIndependentResidueOutputs(GameTestHelper test, FractionatorTile factory, Item bitumen,
                                                         ItemStack enrichment, List<String> originalPacks) {
        MachineUpgrades.removeAugment(factory, 0);
        test.assertTrue(MachineUpgrades.installAugment(factory, 1, enrichment) == MachineUpgrades.InstallResult.INSTALLED,
                "Lock the next batch to a guaranteed two-item residue");
        var level = test.getLevel();
        var front = RelativeSide.FRONT.getDirection(factory.getDirection());
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, factory.getBlockPos(), front);
        var slots = factory.getInventorySlots(front);
        test.assertTrue(output != null && output.getSlots() == 3 && slots.size() == 3,
                "The stock output face must expose a residue slot for each of the three lines");
        slots.get(0).setStack(new ItemStack(bitumen, 64));
        slots.get(1).setStack(new ItemStack(bitumen, 64));
        slots.get(2).setStack(ItemStack.EMPTY);
        test.assertTrue(port(test, factory, RelativeSide.LEFT).drain(60, FluidAction.EXECUTE).getAmount() == 60,
                "Leave room for the light product of one batch");
        factory.fluidPort(0).setStack(EnthalpyFluids.CRUDE_OIL.asStack(100));
        factory.energy().setEnergy(630);

        test.runAfterDelay(14, () -> {
            try {
                test.assertTrue(output.getStackInSlot(0).getCount() == 64 && output.getStackInSlot(1).getCount() == 64
                                && ItemStack.matches(output.extractItem(2, 64, false), new ItemStack(bitumen, 2)),
                        "A batch must use its own output slot even when the other two are full");
                test.assertTrue(factory.energy().getEnergy() == 0 && factory.fluidPort(0).isEmpty()
                                && factory.fluidPort(2).getFluidAmount() == 120,
                        "The available line must consume and bill exactly one additional batch");
            } finally {
                level.getServer().reloadResources(originalPacks).join();
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 400)
    public static void processesOneThroughNineLines(GameTestHelper test) {
        assertRecipeRules(test);
        List<FractionatorTile> machines = new ArrayList<>();
        List<Variant> variants = List.of(Variant.MACHINE, Variant.ADVANCED, Variant.ELITE, Variant.ULTIMATE);
        int[] expectedLines = {1, 5, 7, 9};
        for (int i = 0; i < variants.size(); i++) {
            var tile = place(test, new BlockPos(i % 2, 1, i / 2), variants.get(i));
            test.assertTrue(tile.lineCount() == expectedLines[i], "Incorrect lane count for " + variants.get(i));
            var power = test.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), Direction.UP);
            test.assertTrue(power != null, "Missing FE automation capability on the top face");
            int capacityFe = power.getMaxEnergyStored();
            test.assertTrue(capacityFe > 0 && power.receiveEnergy(capacityFe, false) == capacityFe
                    && tile.energy().getEnergy() == EnergyUnit.FORGE_ENERGY.convertFrom(capacityFe),
                    "FE insertion must account for the native Mekanism conversion rate");
            IFluidHandler input = port(test, tile, RelativeSide.BACK);
            int volume = 1_000 * tile.lineCount();
            test.assertTrue(input.fill(MekanismFluids.BRINE.asStack(volume), FluidAction.SIMULATE) == volume
                    && tile.tank(0, 0).isEmpty(), "Fluid simulation must be side effect free");
            test.assertTrue(input.fill(new FluidStack(Fluids.WATER, 1_000), FluidAction.EXECUTE) == 0, "Invalid feed should be rejected");
            test.assertTrue(input.fill(MekanismFluids.BRINE.asStack(volume), FluidAction.EXECUTE) == volume, "Input capability did not accept feed");
            test.assertTrue(input.getTanks() == 1 && tile.fluidPort(0).getFluidAmount() == volume,
                    "The shared port must hold the entire factory load");
            machines.add(tile);
        }

        test.runAfterDelay(86, () -> {
            for (var tile : machines) {
                assertProcessed(test, tile, tile.lineCount());
                test.assertTrue(tile.energy().getMaxEnergy() - tile.energy().getEnergy() == 3_200L * tile.lineCount(),
                        "Every successful batch must pay 3,200 J");
                IFluidHandler light = port(test, tile, RelativeSide.LEFT);
                IFluidHandler heavy = port(test, tile, RelativeSide.RIGHT);
                test.assertTrue(light.drain(750 * tile.lineCount(), FluidAction.EXECUTE).getAmount() == 750 * tile.lineCount(),
                        "Light outlet should aggregate completed water batches");
                var concentrate = heavy.drain(250 * tile.lineCount(), FluidAction.EXECUTE);
                test.assertTrue(concentrate.getFluid() == EnthalpyFluids.CONCENTRATED_BRINE.get()
                                && concentrate.getAmount() == 250 * tile.lineCount(),
                        "Heavy outlet should aggregate concentrate independently");
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "survivalFactoryProgression", timeoutTicks = 520)
    public static void survivalWorkbenchPartsReachNineLanesAtTheSamePerBatchCost(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(MACHINE);
        var table = pos.east(2);
        level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "mke_survival_qa"), false);
        var player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        NetworkRegistry.configureMockConnection(connection);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        try {
            // The fixture starts where Mekanism has produced basic steel and circuits.
            var empty = ItemStack.EMPTY;
            var steel = item("mekanism:ingot_steel");
            var glass = new ItemStack(Items.GLASS);
            var circuit = MekanismItems.BASIC_CONTROL_CIRCUIT.asStack();
            var casing = craft(test, player, table, "mekanism:steel_casing", 1,
                    steel, glass, steel, glass, item("mekanism:ingot_osmium"), glass, steel, glass, steel);
            var structural = craft(test, player, table, "mekanism:structural_glass", 4,
                    empty, steel, empty, steel, glass, steel, empty, steel, empty);
            var pipes = craft(test, player, table, "mekanism:basic_mechanical_pipe", 8,
                    steel, new ItemStack(Items.BUCKET), steel);
            ItemStack machineItem = craft(test, player, table, "mekenthalpy:fractionator", 1,
                    structural.split(1), pipes.split(1), structural.split(1), circuit, casing, circuit,
                    structural.split(1), pipes.split(1), structural.split(1));
            test.assertTrue(structural.isEmpty() && pipes.getCount() == 6, "Count the actual crafting batch surplus");

            player.setItemInHand(InteractionHand.MAIN_HAND, machineItem);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
            test.assertTrue(((BlockItem) machineItem.getItem()).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND,
                    machineItem, hit)).consumesAction() && machineItem.isEmpty(), "Place and spend the crafted machine in survival");
            var machine = (FractionatorTile) level.getBlockEntity(pos);
            var component = craft(test, player, table, "mekenthalpy:hardened_integral_component", 1,
                    empty, steel, empty, steel, circuit, steel, empty, steel, empty);
            var infused = MekanismItems.INFUSED_ALLOY.asStack();
            var energyUpgrade = craft(test, player, table, "mekanism:upgrade_energy", 1,
                    empty, glass, empty, infused, item("mekanism:dust_gold"), infused, empty, glass, empty);
            var copper = new ItemStack(Items.COPPER_INGOT);
            var redstone = new ItemStack(Items.REDSTONE);
            var augment = craft(test, player, table, "mekenthalpy:energy_efficiency_augment", 1,
                    empty, copper, empty, redstone, energyUpgrade, redstone, empty, copper, empty);
            test.assertTrue(port(test, machine, RelativeSide.BACK).fill(MekanismFluids.BRINE.asStack(1_000), FluidAction.EXECUTE) == 1_000,
                    "Supply the crafted machine through its normal fluid port");
            var charger = machine.getInventorySlots(null).getFirst();
            charger.setStack(redstone.copy());
            test.runAfterDelay(85, () -> {
                assertProcessed(test, machine, 1);
                test.assertTrue(charger.isEmpty() && machine.energy().getEnergy() == 6_800,
                        "One redstone supplies 10,000 J through the stock charger; the batch costs 3,200 J");
                drainBrineProducts(test, machine);
                test.assertTrue(MachineUpgrades.installComponent(machine, component) == MachineUpgrades.InstallResult.INSTALLED
                                && MachineUpgrades.installAugment(machine, 0, augment) == MachineUpgrades.InstallResult.INSTALLED,
                        "The crafted first-tier component and energy augment must fit");
                commissionNextTier(test, player, table, machine, 0);
            });
        } catch (RuntimeException | Error failure) {
            level.getServer().getPlayerList().remove(player);
            throw failure;
        }
    }

    private static void commissionNextTier(GameTestHelper test, ServerPlayer player, BlockPos table, FractionatorTile machine, int tier) {
        var installer = List.of("basic", "advanced", "elite", "ultimate").get(tier) + "_tier_installer";
        var alloy = item(List.of("minecraft:redstone", "mekanism:alloy_infused", "mekanism:alloy_reinforced", "mekanism:alloy_atomic").get(tier));
        var circuit = item("mekanism:" + List.of("basic", "advanced", "elite", "ultimate").get(tier) + "_control_circuit");
        var material = item(List.of("minecraft:iron_ingot", "mekanism:ingot_osmium", "minecraft:gold_ingot", "minecraft:diamond").get(tier));
        var part = craft(test, player, table, "mekanism:" + installer, 1,
                alloy, circuit, alloy, material, new ItemStack(Items.OAK_PLANKS), material, alloy, circuit, alloy);
        var factory = upgrade(test, player, machine, part);
        int lines = 3 + tier * 2;
        test.assertTrue(part.isEmpty() && factory.lineCount() == lines && MachineUpgrades.stats(factory).activeAugmentMask() == 1,
                "Survival installers must be spent and carry the active efficiency augment through each tier");
        test.assertTrue(port(test, factory, RelativeSide.BACK).fill(MekanismFluids.BRINE.asStack(1_000 * lines), FluidAction.EXECUTE) == 1_000 * lines,
                "One input connection must feed the full factory load");
        test.assertTrue(factory.fluidPort(0).getFluidAmount() == lines * 1_000, "Store the whole incoming load in the shared feed");
        factory.energy().setEnergy(2_560L * lines);
        test.runAfterDelay(85, () -> {
            assertProcessed(test, factory, lines);
            test.assertTrue(factory.energy().getEnergy() == 0, "Efficiency must preserve 2,560 J per batch at " + lines + " lines");
            drainBrineProducts(test, factory);
            if (lines == 9) {
                test.getLevel().getServer().getPlayerList().remove(player);
                LogUtils.getLogger().info("MKE_SURVIVAL_FACTORY_PROGRESSION_OK 1/3/5/7/9 lines; 25000 mB; 64640 J; all crafted installers consumed");
                test.succeed();
            } else {
                commissionNextTier(test, player, table, factory, tier + 1);
            }
        });
    }

    private static ItemStack craft(GameTestHelper test, ServerPlayer player, BlockPos table, String resultId, int count, ItemStack... ingredients) {
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(test.getLevel(), table));
        player.containerMenu = menu;
        for (int i = 0; i < ingredients.length; i++) menu.getSlot(i + 1).set(ingredients[i].copy());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var result = menu.getCarried();
        test.assertTrue(ItemStack.matches(result, item(resultId).copyWithCount(count)), "The survival workbench must craft " + resultId);
        for (int slot = 1; slot <= 9; slot++) {
            test.assertTrue(menu.getSlot(slot).getItem().isEmpty(), "Crafting must consume each supplied ingredient for " + resultId);
        }
        menu.setCarried(ItemStack.EMPTY);
        player.closeContainer();
        return result;
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }

    private static void drainBrineProducts(GameTestHelper test, FractionatorTile machine) {
        var light = port(test, machine, RelativeSide.LEFT).drain(750 * machine.lineCount(), FluidAction.EXECUTE);
        var heavy = port(test, machine, RelativeSide.RIGHT).drain(250 * machine.lineCount(), FluidAction.EXECUTE);
        test.assertTrue(light.getAmount() == 750 * machine.lineCount() && heavy.getAmount() == 250 * machine.lineCount(),
                "Use the shared output faces to recover both products from every line");
    }

    @GameTest(template = "phase2", timeoutTicks = 400)
    public static void fullSharedHeavyTankStopsProcessingAndCharging(GameTestHelper test) {
        FractionatorTile tile = place(test, MACHINE, Variant.BASIC);
        test.assertTrue(tile.lineCount() == 3, "A basic factory must have three lines");
        tile.fluidPort(2).setStack(EnthalpyFluids.CONCENTRATED_BRINE.asStack(tile.fluidPort(2).getCapacity()));
        long start = tile.energy().getMaxEnergy();
        tile.energy().setEnergy(start);
        test.assertTrue(port(test, tile, RelativeSide.BACK).fill(MekanismFluids.BRINE.asStack(3_000), FluidAction.EXECUTE) == 3_000,
                "Expected three feed batches through the input side");
        test.assertTrue(port(test, tile, RelativeSide.LEFT).fill(MekanismFluids.BRINE.asStack(1_000), FluidAction.EXECUTE) == 0,
                "An output port must refuse input");
        test.runAfterDelay(8, () -> {
            test.assertTrue(tile.fluidPort(0).getFluidAmount() == 3_000 && tile.fluidPort(1).isEmpty()
                            && tile.progress(0) == 0 && tile.progress(1) == 0 && tile.progress(2) == 0 && tile.energy().getEnergy() == start,
                    "The blocked shared outlet must preserve feed, light output, progress and the energy balance");
            tile.fluidPort(2).setStack(FluidStack.EMPTY);
            test.runAfterDelay(86, () -> {
                assertProcessed(test, tile, 3);
                test.assertTrue(start - tile.energy().getEnergy() == 9_600, "Unblocking the common outlet must complete three paid batches");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 125)
    public static void oneFeedBatchIsReservedOnceAndAnOldPaidLineResumes(GameTestHelper test) {
        FractionatorTile tile = place(test, MACHINE, Variant.BASIC);
        // A pre-port save could have this entire input stored on its third line.
        tile.tank(2, 0).setStack(MekanismFluids.BRINE.asStack(1_000));
        test.assertTrue(port(test, tile, RelativeSide.BACK).fill(EnthalpyFluids.CRUDE_OIL.asStack(1_000), FluidAction.EXECUTE) == 0,
                "Another liquid must wait until the current shared feed has cleared");
        tile.energy().setEnergy(160);
        test.runAfterDelay(8, () -> {
            int running = 0;
            for (int line = 0; line < tile.lineCount(); line++) {
                running += tile.progress(line) > 0 ? 1 : 0;
            }
            test.assertTrue(running == 1 && tile.energy().getEnergy() == 0 && tile.fluidPort(0).getFluidAmount() == 1_000,
                    "Only one line may reserve and pay for the same 1,000 mB");

            var level = test.getLevel();
            var registries = level.registryAccess();
            var tag = tile.saveWithFullMetadata(registries);
            var works = tag.getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND);
            var paid = works.stream().map(CompoundTag.class::cast).filter(work -> !work.isEmpty()).findFirst().orElseThrow();
            test.assertTrue(paid.getInt("ticks") == 4, "The sole reservation must get all four paid ticks");
            paid.remove("feed");
            for (int line = 0; line < tile.lineCount(); line++) {
                works.set(line, line == 2 ? paid : new CompoundTag());
            }
            var restored = (FractionatorTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tag, registries);
            restored.setLevel(level);
            level.setBlockEntity(restored);
            test.assertTrue(restored.progress(2) == 4 && restored.fluidPort(0).getFluidAmount() == 1_000,
                    "Read back the input and paid progress from the original lane");
            restored.energy().setEnergy(6_240);
            test.runAfterDelay(86, () -> {
                assertProcessed(test, restored, 1);
                test.assertTrue(restored.energy().getEnergy() == 3_200, "Only the remaining 76 ticks may draw energy after migration");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 500)
    public static void originalInstallerMigratesAllTiersWithFluidsAndProgress(GameTestHelper test) {
        FractionatorTile base = place(test, MACHINE, Variant.MACHINE);
        base.getComponent().addUpgrades(Upgrade.SPEED, 2);
        base.getComponent().addUpgrades(Upgrade.ENERGY, 1);
        test.assertTrue(MachineUpgrades.installComponent(base, new ItemStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()))
                == MachineUpgrades.InstallResult.INSTALLED, "Integral component should fit the new machine");
        test.assertTrue(MachineUpgrades.installAugment(base, 0, new ItemStack(EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.get()))
                == MachineUpgrades.InstallResult.INSTALLED, "Efficiency augment should fit the new machine");
        var fluidConfig = base.getConfig().getConfig(TransmissionType.FLUID);
        fluidConfig.setDataType(DataType.OUTPUT_2, RelativeSide.TOP);
        fluidConfig.setDataType(DataType.NONE, RelativeSide.LEFT);
        fluidConfig.setDataType(DataType.OUTPUT_1, RelativeSide.BOTTOM);
        var itemConfig = base.getConfig().getConfig(TransmissionType.ITEM);
        itemConfig.setDataType(DataType.NONE, RelativeSide.FRONT);
        itemConfig.setDataType(DataType.OUTPUT, RelativeSide.TOP);
        var energyConfig = base.getConfig().getConfig(TransmissionType.ENERGY);
        for (RelativeSide side : RelativeSide.values()) {
            energyConfig.setDataType(side == RelativeSide.LEFT ? DataType.INPUT : DataType.NONE, side);
        }
        base.tank(0, 1).setStack(new FluidStack(Fluids.WATER, 125));
        base.tank(0, 2).setStack(EnthalpyFluids.CONCENTRATED_BRINE.asStack(75));
        test.assertTrue(port(test, base, RelativeSide.BACK).fill(MekanismFluids.BRINE.asStack(1_000), FluidAction.EXECUTE) == 1_000,
                "Could not fill the single machine");
        base.energy().setEnergy(base.energy().getMaxEnergy());
        ServerPlayer player = nearbyPlayer(test, base.getBlockPos());
        base.setOwnerUUID(player.getUUID());
        base.getSecurity().setMode(SecurityMode.PRIVATE);
        test.runAfterDelay(8, () -> {
            try {
                int paidTicks = base.progress(0);
                long stored = base.energy().getEnergy();
                test.assertTrue(paidTicks > 0 && base.energy().getMaxEnergy() - stored == paidTicks * base.energyUsed(),
                        "Base machine should have actual paid progress");
                var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                        MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
                var machine = base;
                for (int i = 0; i < installers.size(); i++) {
                    ItemStack installer = new ItemStack(installers.get(i).get());
                    int expected = 3 + i * 2;
                    machine = upgrade(test, player, machine, installer);
                    test.assertTrue(machine.lineCount() == expected, "Unexpected target factory tier");
                    test.assertTrue(machine.progress(0) == paidTicks && machine.energy().getEnergy() == stored
                            && machine.tank(0, 0).getFluidAmount() == 1_000
                            && machine.tank(0, 1).getFluidAmount() == 125 && machine.tank(0, 2).getFluidAmount() == 75,
                            "The installer must keep all storage and the original paid progress");
                    test.assertTrue(machine.getComponent().getUpgrades(Upgrade.SPEED) == 2 && machine.getComponent().getUpgrades(Upgrade.ENERGY) == 1
                            && MachineUpgrades.stats(machine).activeAugmentMask() == 1 && machine.getOwnerUUID().equals(player.getUUID())
                            && machine.getSecurity().getMode() == SecurityMode.PRIVATE
                            && machine.getConfig().getConfig(TransmissionType.FLUID).getDataType(RelativeSide.TOP) == DataType.OUTPUT_2,
                            "Native upgrades, MKE parts, side setup or ownership were lost during replacement");
                    if (i == 0) {
                        machine.tank(2, 0).setStack(MekanismFluids.BRINE.asStack(500));
                    }
                    test.assertTrue(machine.tank(2, 0).getFluidAmount() == 500 && machine.tank(expected - 1, 1).isEmpty(),
                            "Existing higher lane input must survive later tier upgrades");
                    assertCustomSides(test, machine, "Tier upgrade");
                }
                assertRegionReadback(test, machine, stored, paidTicks);
                assertDismantleAndPlace(test, player, machine, stored);
                test.succeed();
            } finally {
                test.getLevel().getServer().getPlayerList().remove(player);
            }
        });
    }

    @GameTest(template = "phase2", batch = "fractionatingReload", timeoutTicks = 400)
    public static void recipeChangesInvalidateProgressWithoutCreatingFluid(GameTestHelper test) {
        FractionatorTile tile = place(test, MACHINE, Variant.MACHINE);
        tile.energy().setEnergy(4_000);
        port(test, tile, RelativeSide.BACK).fill(MekanismFluids.BRINE.asStack(1_000), FluidAction.EXECUTE);
        var server = test.getLevel().getServer();
        var original = List.copyOf(server.getPackRepository().getSelectedIds());
        test.runAfterDelay(10, () -> {
            test.assertTrue(tile.progress(0) > 0, "Default recipe must begin before reload");
            tile.energy().setEnergy(0);
            var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("mke-phase4-test");
            var replacement = pack.resolve("data/mekenthalpy/recipe/fractionating/brine.json");
            try {
                Files.createDirectories(replacement.getParent());
                Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Fractionation reload test\"}}");
                Files.writeString(replacement, """
                        {"type":"mekenthalpy:fractionating","input":{"tag":"c:brine","amount":1000},
                         "light":{"id":"minecraft:water","amount":700},"heavy":{"id":"mekenthalpy:concentrated_brine","amount":300},
                         "ticks":10,"energy_per_tick":50}
                        """);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
            server.getPackRepository().reload();
            var selected = new ArrayList<>(original);
            selected.add("file/mke-phase4-test");
            server.reloadResources(selected).join();
            test.runAfterDelay(4, () -> {
                test.assertTrue(tile.progress(0) == 0 && tile.tank(0, 0).getFluidAmount() == 1_000
                                && tile.tank(0, 1).isEmpty() && tile.tank(0, 2).isEmpty(),
                        "A changed recipe must clear old paid progress while preserving the entire feed");
                tile.energy().setEnergy(500);
                test.runAfterDelay(15, () -> {
                    try {
                        test.assertTrue(tile.energy().getEnergy() == 0 && tile.tank(0, 0).isEmpty()
                                        && tile.tank(0, 1).getFluidAmount() == 700 && tile.tank(0, 2).getFluidAmount() == 300,
                                "Replacement recipe must consume the full new energy bill and produce only its own fractions");
                    } finally {
                        server.reloadResources(original).join();
                    }
                    test.succeed();
                });
            });
        });
    }

    private static void assertRecipeRules(GameTestHelper test) {
        var registry = test.getLevel().getRecipeManager();
        test.assertTrue(registry.byKey(ResourceLocation.parse("mekenthalpy:fractionator")).isPresent(), "The machine must have a crafting recipe");
        var lithium = registry.byKey(ResourceLocation.parse("mekenthalpy:evaporating/concentrated_brine")).orElseThrow().value();
        test.assertTrue(lithium instanceof FluidToFluidRecipe recipe && recipe.getInput().test(EnthalpyFluids.CONCENTRATED_BRINE.asStack(5))
                        && recipe.getOutput(EnthalpyFluids.CONCENTRATED_BRINE.asStack(5)).getAmount() == 2,
                "The concentrated brine recipe must connect to native lithium production without increasing yield");
        var ops = test.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var invalid = JsonParser.parseString("""
                {"input":{"tag":"c:brine","amount":1},"light":{"id":"minecraft:water","amount":1},
                 "heavy":{"id":"mekenthalpy:concentrated_brine","amount":1},"ticks":1,"energy_per_tick":1}
                """);
        test.assertTrue(FractionatingRecipe.CODEC.codec().parse(ops, invalid).error().isPresent(), "Recipe loads must reject fluid multiplication");
        test.assertTrue(!EnthalpyFluids.CONCENTRATED_BRINE.getFluidType().canConvertToSource(EnthalpyFluids.CONCENTRATED_BRINE.asStack(1_000)),
                "Concentrated brine must not form renewable world sources");
    }

    private static FractionatorTile place(GameTestHelper test, BlockPos relative, Variant variant) {
        test.setBlock(relative, variant.block());
        return test.getBlockEntity(relative);
    }

    private static IFluidHandler port(GameTestHelper test, FractionatorTile tile, RelativeSide side) {
        IFluidHandler cap = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(cap != null, "Missing fluid capability on " + side);
        return cap;
    }

    private static void assertProcessed(GameTestHelper test, FractionatorTile tile, int batches) {
        test.assertTrue(tile.fluidPort(0).isEmpty() && FluidStack.matches(tile.fluidPort(1).getFluid(), new FluidStack(Fluids.WATER, 750 * batches))
                        && FluidStack.matches(tile.fluidPort(2).getFluid(), EnthalpyFluids.CONCENTRATED_BRINE.asStack(250 * batches)),
                "The shared tanks must account for every complete batch");
        for (int line = 0; line < tile.lineCount(); line++) {
            test.assertTrue(tile.progress(line) == 0, "Each completed line must reset its own progress");
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer nearbyPlayer(GameTestHelper test, BlockPos pos) {
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        return player;
    }

    private static FractionatorTile upgrade(GameTestHelper test, ServerPlayer player, FractionatorTile tile, ItemStack installer) {
        BlockPos pos = tile.getBlockPos();
        player.setItemInHand(InteractionHand.MAIN_HAND, installer);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        test.assertTrue(installer.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Mekanism's tier installer declined the next custom tier");
        test.assertTrue(tile.isRemoved(), "Old machine must be removed during tier conversion");
        return (FractionatorTile) test.getLevel().getBlockEntity(pos);
    }

    private static void assertRegionReadback(GameTestHelper test, FractionatorTile tile, long stored, int paidTicks) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        level.getChunkSource().save(true);
        CompoundTag chunk = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        CompoundTag saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream()
                .map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var copy = (FractionatorTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
        copy.setLevel(level);
        test.assertTrue(copy.lineCount() == 9 && copy.energy().getEnergy() == stored && copy.progress(0) == paidTicks
                        && copy.tank(0, 1).getFluidAmount() == 125 && copy.tank(2, 0).getFluidAmount() == 500
                        && MachineUpgrades.stats(copy).activeAugmentMask() == 1,
                "Region readback must preserve the factory layout and process state");
        assertCustomSides(test, copy, "Region readback");
    }

    private static void assertDismantleAndPlace(GameTestHelper test, ServerPlayer player, FractionatorTile tile, long stored) {
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var block = tile.getBlockState().getBlock();
        WorldUtils.dismantleBlock(tile.getBlockState(), level, pos, tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), drop -> drop.getItem().is(block.asItem()));
        test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "Dismantling must yield exactly one factory item");
        ItemStack machine = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        var ground = pos.below();
        level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, machine);
        var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
        test.assertTrue(((BlockItem) machine.getItem()).place(new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit))).consumesAction(),
                "The dismantled factory must be placeable");
        var placed = (FractionatorTile) level.getBlockEntity(pos);
        test.assertTrue(placed.tank(0, 0).getFluidAmount() == 1_000 && placed.tank(0, 1).getFluidAmount() == 125
                        && placed.tank(0, 2).getFluidAmount() == 75 && placed.tank(2, 0).getFluidAmount() == 500
                        && placed.energy().getEnergy() == stored && MachineUpgrades.stats(placed).activeAugmentMask() == 1,
                "Factory item must return its fluids, energy and installed parts without duplicates");
        assertCustomSides(test, placed, "Dismantling and placing");
        var front = RelativeSide.FRONT.getDirection(placed.getDirection());
        var closedOutput = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, front);
        test.assertTrue(closedOutput == null || closedOutput.getSlots() == 0, "The closed front face must not expose the residue slots");
        var top = RelativeSide.TOP.getDirection(placed.getDirection());
        var residuePort = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, top);
        test.assertTrue(residuePort != null && residuePort.getSlots() == 9, "The top face must own all nine residue outputs after placement");
        var left = RelativeSide.LEFT.getDirection(placed.getDirection());
        var closedFluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, left);
        test.assertTrue(closedFluid == null || closedFluid.getTanks() == 0, "The closed left face must not expose the light fraction");
        test.assertTrue(FluidStack.matches(port(test, placed, RelativeSide.BOTTOM).drain(125, FluidAction.SIMULATE),
                        new FluidStack(Fluids.WATER, 125)),
                "The bottom face must expose exactly the saved light fraction");
        LogUtils.getLogger().info("MKE_SIDE_CONFIG_ROUND_TRIP_OK disabled and redirected item, fluid and energy faces");
    }

    private static void assertCustomSides(GameTestHelper test, FractionatorTile tile, String operation) {
        var items = tile.getConfig().getConfig(TransmissionType.ITEM);
        test.assertTrue(items.getDataType(RelativeSide.FRONT) == DataType.NONE && items.getDataType(RelativeSide.TOP) == DataType.OUTPUT,
                operation + " must keep the front item port closed and the top item port as output");
        var fluids = tile.getConfig().getConfig(TransmissionType.FLUID);
        test.assertTrue(fluids.getDataType(RelativeSide.LEFT) == DataType.NONE
                        && fluids.getDataType(RelativeSide.BOTTOM) == DataType.OUTPUT_1
                        && fluids.getDataType(RelativeSide.TOP) == DataType.OUTPUT_2,
                operation + " must keep the left fluid port closed and both custom product outlets");
        var energy = tile.getConfig().getConfig(TransmissionType.ENERGY);
        for (RelativeSide side : RelativeSide.values()) {
            test.assertTrue(energy.getDataType(side) == (side == RelativeSide.LEFT ? DataType.INPUT : DataType.NONE),
                    operation + " must keep the saved power configuration on " + side);
        }
    }
}
