package dev.mekenthalpy.tests;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import dev.mekenthalpy.miner.ProspectorSurvey;
import dev.mekenthalpy.miner.ProspectorSurvey.Cell;
import dev.mekenthalpy.miner.ProspectorSurvey.Result;
import dev.mekenthalpy.miner.ProspectorSurvey.Trace;
import dev.mekenthalpy.miner.VeinAccessEvent;
import dev.mekenthalpy.miner.VeinSources;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyveinqa")
@PrefixGameTestTemplate(false)
public final class ProspectorProjectionTest {
    private static final ResourceLocation LEAD = ResourceLocation.parse("immersiveengineering:mineral/galena");
    private static final ResourceLocation GOLD = ResourceLocation.parse("immersiveengineering:mineral/auricupride");

    // Test the internal scanner without exposing a coordinate-taking scan API in the mod.
    @GameTest(template = "phase2", batch = "prospectorColumns", timeoutTicks = 100)
    public static void matchesNativeColumnsWhileRespectingProtectionAndRecheckingBinds(GameTestHelper test) {
        var level = test.getLevel();
        var owner = MinerOwner.create(test);
        var origin = new BlockPos(-64024, 75, -64024);
        owner.setPos(origin.getCenter());
        var all = ExcavatorHandler.getMineralVeinList().get(level.dimension());
        var before = List.copyOf(all);
        boolean loaded = level.hasChunkAt(origin);
        var hidden = origin.offset(-28, 0, -28);
        var boundary = origin.offset(-40, 0, 8);
        Consumer<VeinAccessEvent> deny = e -> {
            if (e.owner().equals(owner.getUUID()) && hidden.distSqr(e.target()) < 36) e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(deny);
        try {
            var lead = deposit(level, origin.offset(-4, 0, 0), LEAD, 10);
            var gold = deposit(level, origin.offset(6, 0, 0), GOLD, 10);
            var same = deposit(level, origin.offset(-1, 0, 0), LEAD, 6);
            deposit(level, hidden, GOLD, 5);
            deposit(level, boundary, LEAD, 8);
            var dry = deposit(level, origin.offset(14, 0, 18), GOLD, 4);
            int capacity = ExcavatorHandler.mineralVeinYield;
            if (capacity > 0) dry.setDepletion(capacity);
            ExcavatorHandler.resetCache();

            var type = Class.forName("dev.mekenthalpy.miner.ImmersiveSurvey");
            var constructor = type.getDeclaredConstructor(ServerLevel.class, BlockPos.class, int.class, int.class);
            constructor.setAccessible(true);
            var step = type.getDeclaredMethod("step", ServerPlayer.class, List.class, List.class);
            var matches = type.getDeclaredMethod("matches", ServerPlayer.class, Trace.class, Cell.class);
            step.setAccessible(true);
            matches.setAccessible(true);
            var survey = constructor.newInstance(level, origin, 3, 64);
            var bodies = new ArrayList<Cell>();
            var traces = new ArrayList<Trace>();
            boolean done = false;
            int pages = 0;
            Result map = null;
            while (!done && pages < 100) {
                int oldBodies = bodies.size(), oldPoints = traces.size();
                done = (boolean) step.invoke(survey, owner, bodies, traces);
                var page = new Result(1L, level.dimension().location(), VeinSources.IE, origin, 3, 64, true, false, false,
                        List.copyOf(bodies.subList(oldBodies, bodies.size())), List.copyOf(traces.subList(oldPoints, traces.size())),
                        done, pages++ == 0, "");
                var decoded = roundTrip(test, level, page);
                map = map == null ? decoded : map.append(decoded);
            }
            test.assertTrue(done && pages > 1 && map != null && map.complete() && map.cells().size() == 5,
                    "Two sites in a region, the cross-border seam and the dry body must be visible without exposing the protected one");
            var occupied = new BitSet(ProspectorSurvey.SPAN * ProspectorSurvey.SPAN);
            int target = -1;
            boolean west = false, east = false, exhausted = false;
            for (int i = 0; i < map.traces().size(); i++) {
                var trace = map.traces().get(i);
                var point = trace.point();
                test.assertTrue(!occupied.get(trace.pixel()) && hidden.distSqr(point) >= 36, "Duplicate pixel or protected sample");
                occupied.set(trace.pixel());
                var rows = ExcavatorHandler.getMineralWorldInfo(level, point).getAllVeins();
                var c = map.target(i);
                test.assertTrue(!rows.isEmpty() && rows.size() == trace.parts().size(), "Only real IE columns qualify");
                for (var share : c.shares()) {
                    int weight = rows.stream().filter(row -> row.getFirst().getMineralName().equals(share.id())).mapToInt(row -> row.getSecond()).sum();
                    test.assertTrue(share.weight() == weight, "Integer draw weights must agree with IE");
                }
                if (point.equals(origin)) target = i;
                if (boundary.distSqr(point) < 64) {
                    west |= point.getX() < boundary.getX();
                    east |= point.getX() >= boundary.getX();
                }
                exhausted |= c.remaining() == 0;
            }
            test.assertTrue(target >= 0 && east && west && (capacity <= 0 || exhausted) && map.target(target).shares().size() == 2,
                    "The current column, both sides of the boundary, merged equal names and exhausted sites must survive the wire format");
            var sample = map.traces().get(target);
            var cell = map.target(target);
            test.assertTrue((boolean) matches.invoke(survey, owner, sample, cell), "A fresh exact point should bind");
            Consumer<VeinAccessEvent> revoke = e -> {
                if (e.target().equals(origin)) e.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(revoke);
            try {
                test.assertTrue(!(boolean) matches.invoke(survey, owner, sample, cell), "A revoked claim must invalidate a displayed point");
            } finally {
                NeoForge.EVENT_BUS.unregister(revoke);
            }
            // Exercise both ends of the data pack's region_chunks setting, including
            // multiple pixels per block and the opposite (many blocks per pixel).
            for (int width : new int[]{16, 2048}) {
                var scaled = constructor.newInstance(level, origin, 5, width);
                var palette = new ArrayList<Cell>();
                var hits = new ArrayList<Trace>();
                int attempts = 100;
                while (!(boolean) step.invoke(scaled, owner, palette, hits) && --attempts > 0) {
                    // Complete only this small synthetic survey.
                }
                int min = (Math.floorDiv(origin.getX(), width) - 2) * width;
                test.assertTrue(attempts > 0 && hits.stream().anyMatch(t -> t.point().equals(origin))
                        && hits.stream().allMatch(t -> t.point().getX() >= min && t.point().getZ() >= min
                        && t.point().getX() < min + 5 * width && t.point().getZ() < min + 5 * width),
                        "A custom region width must keep the player's actual column and never extend past the scan");
            }
            // Both narrow arcs have just one block inside the 7 x 7 scan. A larger
            // deposit also covers each pixel centre, so midpoint-only scanning hides them.
            int start = (Math.floorDiv(origin.getX(), 64) - 3) * 64;
            int last = start + 7 * 64 - 1;
            deposit(level, new BlockPos(start + 230, 75, start + 3), LEAD, 20);
            deposit(level, new BlockPos(start + 230, 75, start - 9), GOLD, 10);
            deposit(level, new BlockPos(last - 3, 75, start + 180), LEAD, 20);
            deposit(level, new BlockPos(last + 9, 75, start + 180), GOLD, 10);
            var edgeSurvey = constructor.newInstance(level, origin, 7, 64);
            var edgePalette = new ArrayList<Cell>();
            var edgeHits = new ArrayList<Trace>();
            for (int i = 0; i < 100 && !(boolean) step.invoke(edgeSurvey, owner, edgePalette, edgeHits); i++) {
                // Drain the bounded scan.
            }
            test.assertTrue(edgeHits.stream().anyMatch(t -> t.point().getZ() == start && t.parts().size() == 2)
                    && edgeHits.stream().anyMatch(t -> t.point().getX() == last && t.parts().size() == 2),
                    "The first and last block of a scan must retain overlapping mineral arcs");
            all.remove(lead);
            deposit(level, origin.offset(4, 0, 0), LEAD, 10);
            ExcavatorHandler.resetCache();
            test.assertTrue(!(boolean) matches.invoke(survey, owner, sample, cell),
                    "A replaced deposit with the same mineral and equal weights must require a refresh");
            test.assertTrue(!loaded && !level.hasChunkAt(origin) && gold.getDepletion() == 0 && same.getDepletion() == 0,
                    "Surveying and rechecking must not load terrain or consume a bucket");
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        } finally {
            NeoForge.EVENT_BUS.unregister(deny);
            all.clear();
            all.addAll(before);
            ExcavatorHandler.resetCache();
        }
        test.succeed();
    }

    private static MineralVein deposit(ServerLevel level, BlockPos pos, ResourceLocation mineral, int radius) {
        var vein = new MineralVein(new ColumnPos(pos.getX(), pos.getZ()), mineral, radius);
        ExcavatorHandler.addVein(level.dimension(), vein);
        return vein;
    }

    @SuppressWarnings("unchecked")
    private static Result roundTrip(GameTestHelper test, ServerLevel level, Result page) throws ReflectiveOperationException {
        var field = Result.class.getDeclaredField("CODEC");
        field.setAccessible(true);
        var codec = (StreamCodec<RegistryFriendlyByteBuf, Result>) field.get(null);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            codec.encode(buffer, page);
            var decoded = codec.decode(buffer);
            test.assertTrue(decoded.equals(page) && buffer.readableBytes() == 0, "Survey network round-trip");
            return decoded;
        } finally {
            buffer.release();
        }
    }
}
