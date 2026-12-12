package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.BfrCacheStorage;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import mekanism.common.lib.multiblock.IMultiblock;
import mekanism.common.lib.multiblock.MultiblockCache;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekStructurePartsGameTest {
    @GameTest(template = "generator_parts", timeoutTicks = 240)
    public static void mekFormedGeneratorsShareAndSaveOneComponentSet(GameTestHelper test) throws ReflectiveOperationException {
        if (!ModList.get().isLoaded("mekanismgenerators")) {
            test.succeed();
            return;
        }
        var fixtures = new ArrayList<Fixture>();
        for (var family : Family.values()) {
            if (!ModList.get().isLoaded(family.namespace)) {
                continue;
            }
            var start = test.absolutePos(new BlockPos(1, 3 + 22 * fixtures.size(), 1));
            fixtures.add(build(test, family, start));
        }
        test.startSequence().thenWaitUntil(() -> {
            for (var fixture : fixtures) {
                test.assertTrue(fixture.getData().isFormed() && fixture.getData() == fixture.peer().getMultiblock(),
                        "Mekanism must form the actual structure and connect its port: " + fixture.family());
            }
        }).thenExecute(() -> fixtures.forEach(fixture -> verify(test, fixture))).thenExecute(() ->
                System.out.println("MKE_FORGE_STRUCTURE_PARTS_OK actual fission, fusion and turbine with shared saved parts")).thenSucceed();
    }

    private static Fixture build(GameTestHelper test, Family family, BlockPos start) throws ReflectiveOperationException {
        String builderClass = switch (family) {
            case NAQUADAH -> "com.jerry.mekanism_extras.common.command.ExtraBuilders$";
            case BFR -> "igentuman.bfr.common.registries.BfrBuilders$";
            default -> "mekanism.generators.common.registries.GeneratorsBuilders$";
        };
        var type = Class.forName(builderClass + family.builder);
        var builder = type.getConstructor().newInstance();
        var build = type.getDeclaredMethod("build", Level.class, BlockPos.class, boolean.class);
        build.setAccessible(true);
        var level = test.getLevel();
        build.invoke(builder, level, start, false);
        var peerPos = start.offset(family.peer);
        var port = ForgeRegistries.BLOCKS.getValue(ResourceLocation.fromNamespaceAndPath(family.namespace, family.port));
        level.setBlockAndUpdate(peerPos, port.defaultBlockState());
        return new Fixture(family, (IMultiblock<?>) level.getBlockEntity(start.offset(family.host)),
                (IMultiblock<?>) level.getBlockEntity(peerPos));
    }

    private static void verify(GameTestHelper test, Fixture fixture) {
        var machine = (BlockEntity) fixture.machine();
        var port = (BlockEntity) fixture.peer();
        var data = fixture.getData();
        var parts = MachineParts.get(machine);
        if (fixture.family() == Family.BFR || fixture.family() == Family.FUSION) {
            String expected = fixture.family() == Family.BFR ? BfrCacheStorage.NAME : "fusionreactor";
            test.assertTrue(fixture.machine().getManager().getNameLower().equals(expected),
                    "Better Fusion and native fusion use distinct saved-data names");
        }
        test.assertTrue(parts != null && parts == MachineParts.get(port), "Share one component inventory through both sides");

        BooleanSupplier nativeCapacity;
        if (fixture.family() == Family.FISSION) {
            var coolant = data.getFluidTanks(null).get(0);
            int base = coolant.getCapacity();
            nativeCapacity = () -> coolant.getCapacity() == base * 2;
        } else {
            var energy = data.getEnergyContainers(null).get(0);
            var base = energy.getMaxEnergy().copy();
            nativeCapacity = () -> energy.getMaxEnergy().equals(base.multiply(12));
        }
        test.assertTrue(parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT)), "Install official component in main casing");
        boolean power = fixture.family() != Family.FISSION;
        test.assertTrue(MachineParts.get(port).install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL)) == power,
                "Only power buffers accept the storage coil, through the same component inventory");
        test.assertTrue(nativeCapacity.getAsBoolean(), "The native shared capacity changes on the formed structure " + fixture.family());

        var cache = new MultiblockCache<MultiblockData>();
        var nbt = new CompoundTag();
        cache.sync(data);
        cache.save(nbt);
        test.assertTrue(nbt.getCompound("mekenthalpy:parts").contains("first"), "Components are written to the native structure cache");
        if (power) {
            test.assertTrue(!parts.remove(1).isEmpty(), "Take out the coil when the shared buffer is empty");
        }
        test.assertTrue(!parts.remove(0).isEmpty(), "Take out the component without any stored power or coolant");
        var restored = new MultiblockCache<MultiblockData>();
        restored.load(nbt);
        restored.apply(data);
        test.assertTrue(MekThermalPart.forStack(MachineParts.get(port).copyAt(0)) == MekThermalPart.HARDENED
                        && nativeCapacity.getAsBoolean(), "Cache reload reinstates shared parts and their capacity");
        System.out.println("MKE_FORGE_STRUCTURE_VERIFIED " + fixture.family());
    }

    private record Fixture(Family family, IMultiblock<?> machine, IMultiblock<?> peer) {
        MultiblockData getData() {
            return machine.getMultiblock();
        }
    }

    private enum Family {
        TURBINE("mekanismgenerators", "TurbineBuilder", "turbine_valve", BlockPos.ZERO, new BlockPos(8, 2, 0)),
        FISSION("mekanismgenerators", "FissionReactorBuilder", "fission_reactor_port", BlockPos.ZERO, new BlockPos(8, 2, 0)),
        FUSION("mekanismgenerators", "FusionReactorBuilder", "fusion_reactor_port", new BlockPos(2, 4, 2), new BlockPos(2, 1, 0)),
        NAQUADAH("mekanism_extras", "NaquadahReactorBuilder", "naquadah_reactor_port", new BlockPos(4, 8, 4), new BlockPos(4, 3, 0)),
        BFR("bfr", "FusionReactorBuilder", "fusion_reactor_port", new BlockPos(2, 4, 2), new BlockPos(2, 1, 0));

        private final String namespace;
        private final String builder;
        private final String port;
        private final BlockPos host;
        private final BlockPos peer;

        Family(String namespace, String builder, String port, BlockPos host, BlockPos peer) {
            this.namespace = namespace;
            this.builder = builder;
            this.port = port;
            this.host = host;
            this.peer = peer;
        }
    }
}

