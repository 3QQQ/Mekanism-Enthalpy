package dev.mekenthalpy.miner;

import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import dev.mekenthalpy.api.mining.VeinSource;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Optional IE 12.x bridge. Keep IE classes out of signatures and never generate a deposit or a chunk. */
final class ImmersiveVeins implements VeinSource {
    private static boolean warned;
    private static final String ROOT = "blusunrize.immersiveengineering.";
    private static final String EXCAVATOR = ROOT + "api.excavator.";
    private static final String SAMPLE = ROOT + "common.items.CoresampleItem$";
    private static final ResourceLocation CORE = ResourceLocation.parse("immersiveengineering:coresample");

    @Override
    public ResourceLocation costId() {
        return VeinSources.IE;
    }

    @Override
    public boolean available(ServerLevel level) {
        return ModList.get().isLoaded("immersiveengineering") && Access.INSTANCE != null;
    }

    /** A single pass over known IE deposits, never 4,096 point queries or world generation.
     * Use the closest point of each deposit's centre inside this region. Only actual IE
     * columns qualify. Prefer a live deposit, then stable distance and coordinate order. */
    @Override
    @SuppressWarnings("unchecked")
    public BlockPos locate(ServerLevel level, BlockPos origin, int width) {
        var api = Access.INSTANCE;
        if (api == null) throw new Unavailable(new IllegalStateException("IE mineral provider missing"));
        int minX = Math.floorDiv(origin.getX(), width) * width;
        int minZ = Math.floorDiv(origin.getZ(), width) * width;
        int maxX = minX + width - 1, maxZ = minZ + width - 1;
        BlockPos best = null;
        boolean exhausted = false;
        long bestDistance = Long.MAX_VALUE;
        try {
            // Exact columns take precedence, including overlaps. Moving an existing point to a
            // nearby vein centre would change IE's mix, failure rate and depletion account.
            if (!((List<?>) api.all.invoke(api.info.invoke(null, level, origin))).isEmpty()) return origin;
            var known = (Multimap<ResourceKey<Level>, ?>) api.veins.invoke(null);
            synchronized (known) {
                for (var vein : known.get(level.dimension())) {
                    var centre = (ColumnPos) api.position.invoke(vein);
                    int x = Math.clamp(centre.x(), minX, maxX);
                    int z = Math.clamp(centre.z(), minZ, maxZ);
                    long dx = (long) centre.x() - x, dz = (long) centre.z() - z;
                    long radius = (int) api.radius.invoke(vein);
                    if (radius <= 0 || dx * dx + dz * dz >= radius * radius || api.mineral.invoke(vein, level) == null) continue;
                    boolean empty = (boolean) api.depleted.invoke(vein);
                    long a = 2L * centre.x() - minX - maxX, b = 2L * centre.z() - minZ - maxZ;
                    long distance = a * a + b * b;
                    if (best == null || exhausted && !empty || exhausted == empty && (distance < bestDistance
                            || distance == bestDistance && (x < best.getX() || x == best.getX() && z < best.getZ()))) {
                        best = new BlockPos(x, origin.getY(), z);
                        bestDistance = distance;
                        exhausted = empty;
                    }
                }
            }
            return best;
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new Unavailable(error);
        }
    }

    @Override
    public Site lookup(ServerLevel level, BlockPos column) {
        return query(level, column);
    }

    static final class Unavailable extends RuntimeException {
        Unavailable(Throwable cause) {
            super(cause);
            if (!warned) {
                warned = true;
                LogUtils.getLogger().warn("IE mineral access unavailable. Pausing virtual mining without changing provider.", cause);
            }
        }
    }

    private static final class Access {
        private static final Access INSTANCE = load();

        private static Access load() {
            try {
                return ModList.get().isLoaded("immersiveengineering") ? new Access() : null;
            } catch (ReflectiveOperationException | LinkageError e) {
                LogUtils.getLogger().warn("Incompatible IE mineral API", e);
                return null;
            }
        }

        final Class<?> handler = Class.forName(EXCAVATOR + "ExcavatorHandler");
        final Class<?> vein = Class.forName(EXCAVATOR + "MineralVein");
        final Class<?> mix = Class.forName(EXCAVATOR + "MineralMix");
        final Method veins = handler.getMethod("getMineralVeinList");
        final Method info = handler.getMethod("getMineralWorldInfo", Level.class, BlockPos.class);
        final Method all = Class.forName(EXCAVATOR + "MineralWorldInfo").getMethod("getAllVeins");
        final Method random = handler.getMethod("getRandomMineral", Level.class, BlockPos.class);
        final Method name = vein.getMethod("getMineralName");
        final Method position = vein.getMethod("getPos");
        final Method radius = vein.getMethod("getRadius");
        final Method mineral = vein.getMethod("getMineral", Level.class);
        final Method depleted = vein.getMethod("isDepleted");
        final Method debit = vein.getMethod("deplete");
        final Method used = vein.getMethod("getDepletion");
        final Method loss = vein.getMethod("getFailChance", BlockPos.class);
        final Method ore = mix.getMethod("getRandomOre", Random.class);
        final Method spoil = mix.getMethod("getRandomSpoil", Random.class);
        final Field failure = mix.getField("failChance");
        final Field outputs = mix.getField("outputs");
        final Field spoils = mix.getField("spoils");
        final Field capacity = handler.getField("mineralVeinYield");
        final Method stack = Class.forName(ROOT + "api.crafting.StackWithChance").getMethod("stack");
        final Method chance = stack.getDeclaringClass().getMethod("chance");
        final Method get = Class.forName(ROOT + "api.crafting.TagOutput").getMethod("get");
        final Random rng = (Random) Class.forName(ROOT + "api.ApiUtils").getField("RANDOM").get(null);
        final Supplier<?> component = (Supplier<?>) Class.forName(ROOT + "common.register.IEDataComponents").getField("CORESAMPLE").get(null);
        final Method samplePosition = Class.forName(SAMPLE + "ItemData").getMethod("position");
        final Method samples = Class.forName(SAMPLE + "ItemData").getMethod("veins");
        final Method sampleDimension = Class.forName(SAMPLE + "SamplePosition").getMethod("dimension");
        final Method sampleX = Class.forName(SAMPLE + "SamplePosition").getMethod("x");
        final Method sampleZ = Class.forName(SAMPLE + "SamplePosition").getMethod("z");
        final Method sampleMineral = Class.forName(SAMPLE + "VeinSample").getMethod("mineral");

        Access() throws ReflectiveOperationException {}

        void append(List<ItemStack> into, Object pool) throws ReflectiveOperationException {
            for (Object output : (List<?>) pool) {
                var item = (ItemStack) get.invoke(stack.invoke(output));
                if (item.isEmpty()) throw new IllegalStateException("Empty IE mineral output");
                into.add(item.copy());
            }
        }
    }

    record Site(ServerLevel level, BlockPos pos, String fingerprint, Set<ResourceLocation> names, long remaining,
                List<ItemStack> ores, List<List<ItemStack>> outcomes, List<ItemStack> contractResults,
                List<MineralShare> minerals) implements VeinSource.Site {
        @Override
        public ResourceLocation mineralId() {
            return minerals.getFirst().id();
        }

        boolean matches(ItemStack sample) {
            if (!BuiltInRegistries.ITEM.getKey(sample.getItem()).equals(CORE)) return false;
            var api = Access.INSTANCE;
            try {
                var data = sample.get((DataComponentType<?>) api.component.get());
                if (data == null) return false;
                Object location = api.samplePosition.invoke(data);
                if (!level.dimension().equals(api.sampleDimension.invoke(location)) || (int) api.sampleX.invoke(location) != pos.getX()
                        || (int) api.sampleZ.invoke(location) != pos.getZ()) return false;
                Set<ResourceLocation> sampled = new HashSet<>();
                for (Object part : (List<?>) api.samples.invoke(data)) sampled.add((ResourceLocation) api.sampleMineral.invoke(part));
                return !sampled.isEmpty() && sampled.equals(names);
            } catch (ReflectiveOperationException | RuntimeException error) {
                throw new Unavailable(error);
            }
        }

        /** Preflight every possible result before this point. Draw once, including an exhausted overlap. */
        @Override
        public Draw draw() {
            var api = Access.INSTANCE;
            try {
                Object vein = api.random.invoke(null, level, pos);
                if (vein == null) throw new IllegalStateException("IE returned no vein for an active mineral site");
                if ((boolean) api.depleted.invoke(vein)) return null;
                Object mix = api.mineral.invoke(vein, level);
                ItemStack stack = (ItemStack) api.ore.invoke(mix, api.rng);
                // Like IE's excavator, an empty ore roll leaves the bucket empty. Only a failed
                // non-empty ore roll requests spoil. Both failure tests use IE's float RNG.
                if (!stack.isEmpty() && (api.rng.nextFloat() < api.failure.getFloat(mix)
                        || api.rng.nextFloat() < (double) api.loss.invoke(vein, pos))) {
                    stack = (ItemStack) api.spoil.invoke(mix, api.rng);
                }
                return new Draw(vein, stack.isEmpty() ? List.of() : List.of(stack.copy()));
            } catch (ReflectiveOperationException | RuntimeException error) {
                throw new Unavailable(error);
            }
        }
    }

    record Draw(Object vein, List<ItemStack> delivery) implements VeinSource.Draw {
        @Override
        public boolean deplete() {
            try {
                if ((boolean) Access.INSTANCE.depleted.invoke(vein)) return false;
                Access.INSTANCE.debit.invoke(vein);
                return true;
            } catch (ReflectiveOperationException error) {
                throw new Unavailable(error);
            }
        }
    }

    static List<VeinCatalogue.Card> recipes(ServerLevel level, VeinRules.Cost cost) {
        var api = Access.INSTANCE;
        if (api == null) return List.of();
        var cards = new ArrayList<VeinCatalogue.Card>();
        for (var holder : level.getRecipeManager().getRecipes()) {
            var mix = holder.value();
            if (!api.mix.isInstance(mix)) continue;
            try {
                var outputs = new ArrayList<VeinCatalogue.Yield>();
                for (boolean spoil : new boolean[]{false, true}) {
                    var pool = (List<?>) (spoil ? api.spoils : api.outputs).get(mix);
                    for (var result : pool) {
                        var stack = (ItemStack) api.get.invoke(api.stack.invoke(result));
                        double chance = ((Number) api.chance.invoke(result)).doubleValue();
                        outputs.add(new VeinCatalogue.Yield(stack.copy(), false, chance, spoil));
                    }
                }
                if (!outputs.isEmpty() && outputs.stream().noneMatch(o -> VeinRules.forbidden(o.stack()))) {
                    cards.add(new VeinCatalogue.Card(holder.id(), "", holder.id().getPath(), true, false, false,
                            cost.displayTicks(), cost.joules(), 1, api.failure.getFloat(mix), List.copyOf(outputs)));
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                LogUtils.getLogger().warn("Skipping unavailable IE mineral preview {}", holder.id(), error);
            }
        }
        return cards;
    }

    // Take a read-only snapshot. Asking IE for an info object for every screen pixel would
    // populate its global column cache and repeatedly traverse the whole dimension.
    @SuppressWarnings("unchecked")
    static List<ImmersiveSurvey.Body> bodies(ServerLevel level, int x0, int z0, int span) {
        var api = Access.INSTANCE;
        if (api == null) throw new Unavailable(new IllegalStateException("IE mineral provider missing"));
        try {
            var known = (Multimap<ResourceKey<Level>, ?>) api.veins.invoke(null);
            var bodies = new ArrayList<ImmersiveSurvey.Body>();
            int capacity = api.capacity.getInt(null);
            synchronized (known) {
                for (var vein : known.get(level.dimension())) {
                    var center = (ColumnPos) api.position.invoke(vein);
                    int radius = (int) api.radius.invoke(vein);
                    long dx = (long) center.x() - Math.clamp(center.x(), x0, x0 + span - 1);
                    long dz = (long) center.z() - Math.clamp(center.z(), z0, z0 + span - 1);
                    if (radius <= 0 || dx * dx + dz * dz >= (long) radius * radius) continue;
                    var mix = api.mineral.invoke(vein, level);
                    var name = (ResourceLocation) api.name.invoke(vein);
                    var ores = new ArrayList<ItemStack>();
                    var spoils = new ArrayList<ItemStack>();
                    if (mix != null) {
                        api.append(ores, api.outputs.get(mix));
                        api.append(spoils, api.spoils.get(mix));
                    }
                    long stock = stock(api, capacity, vein);
                    boolean blocked = stock != 0 && (ores.stream().anyMatch(VeinRules::forbidden)
                            || spoils.stream().anyMatch(VeinRules::forbidden));
                    var products = ores.stream().limit(27).map(stack -> new ProspectorSurvey.Output(
                            BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount(), stack.getCount(), false, false)).toList();
                    bodies.add(new ImmersiveSurvey.Body(center.x(), center.z(), radius, mix == null ? null : name,
                            stock, products, blocked));
                }
            }
            return bodies;
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new Unavailable(error);
        }
    }

    private static long stock(Access api, int capacity, Object vein) throws ReflectiveOperationException {
        if (capacity <= 0) return -1;
        return (boolean) api.depleted.invoke(vein) ? 0 : Math.max(0, (long) capacity - (int) api.used.invoke(vein));
    }

    static Site query(ServerLevel level, BlockPos pos) {
        var api = Access.INSTANCE;
        if (api == null) throw new Unavailable(new IllegalStateException("IE mineral provider missing"));
        try {
            var rows = (List<?>) api.all.invoke(api.info.invoke(null, level, pos));
            if (rows.isEmpty()) return null;
            int capacity = api.capacity.getInt(null);
            long remaining = 0;
            var ores = new ArrayList<ItemStack>();
            var spoils = new ArrayList<ItemStack>();
            var names = new HashSet<ResourceLocation>();
            var shares = new HashMap<ResourceLocation, MineralShare>();
            var everyOre = new ArrayList<ItemStack>();
            var everySpoil = new ArrayList<ItemStack>();
            var ids = new ArrayList<String>();
            for (var row : rows) {
                Object vein = ((Pair<?, ?>) row).getFirst();
                var name = (ResourceLocation) api.name.invoke(vein);
                var center = (ColumnPos) api.position.invoke(vein);
                ids.add(name + "@" + center.x() + "," + center.z() + "/" + api.radius.invoke(vein));
                names.add(name);
                int weight = (int) ((Pair<?, ?>) row).getSecond();
                long stock = stock(api, capacity, vein);
                shares.merge(name, new MineralShare(name, weight, stock), (a, b) ->
                        new MineralShare(name, a.weight() + b.weight(), capacity <= 0 ? -1 : a.remaining() + b.remaining()));
                var mix = api.mineral.invoke(vein, level);
                int oreStart = everyOre.size(), spoilStart = everySpoil.size();
                api.append(everyOre, api.outputs.get(mix));
                api.append(everySpoil, api.spoils.get(mix));
                if (stock == 0) continue;
                ores.addAll(everyOre.subList(oreStart, everyOre.size()));
                spoils.addAll(everySpoil.subList(spoilStart, everySpoil.size()));
                remaining += Math.max(0, stock);
            }
            var all = new ArrayList<>(ores);
            all.addAll(spoils);
            everyOre.addAll(everySpoil);
            var minerals = shares.values().stream().sorted(Comparator.comparingInt(MineralShare::weight).reversed()
                    .thenComparing(MineralShare::id)).toList();
            return new Site(level, pos.immutable(), ids.stream().sorted().collect(Collectors.joining(";")), Set.copyOf(names),
                    capacity <= 0 ? -1 : remaining, ores, all.stream().map(List::of).toList(), everyOre, minerals);
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new Unavailable(error);
        }
    }
}
