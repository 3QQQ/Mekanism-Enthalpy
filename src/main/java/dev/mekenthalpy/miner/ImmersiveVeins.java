package dev.mekenthalpy.miner;

import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Optional IE 12.x bridge. Keep IE classes out of signatures and never generate a deposit or a chunk. */
final class ImmersiveVeins {
    private static boolean warned;
    private static final String ROOT = "blusunrize.immersiveengineering.";
    private static final String EXCAVATOR = ROOT + "api.excavator.";
    private static final String SAMPLE = ROOT + "common.items.CoresampleItem$";
    private static final ResourceLocation CORE = ResourceLocation.parse("immersiveengineering:coresample");

    private ImmersiveVeins() {}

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
                List<ItemStack> ores, List<ItemStack> results) {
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
        Draw draw() {
            var api = Access.INSTANCE;
            try {
                Object vein = api.random.invoke(null, level, pos);
                if (vein == null) throw new IllegalStateException("IE returned no vein for an active mineral site");
                if ((boolean) api.depleted.invoke(vein)) return null;
                Object mix = api.mineral.invoke(vein, level);
                ItemStack stack = (ItemStack) api.ore.invoke(mix, api.rng);
                if (stack.isEmpty() || api.rng.nextFloat() < api.failure.getFloat(mix)
                        || api.rng.nextDouble() < (double) api.loss.invoke(vein, pos)) {
                    stack = (ItemStack) api.spoil.invoke(mix, api.rng);
                }
                var delivered = stack;
                if (VeinRules.forbidden(delivered) || results.stream().noneMatch(s -> ItemStack.matches(s, delivered))) {
                    throw new IllegalStateException("Unrecognized IE mineral output");
                }
                return new Draw(vein, delivered.copy());
            } catch (ReflectiveOperationException | RuntimeException error) {
                throw new Unavailable(error);
            }
        }
    }

    record Draw(Object vein, ItemStack result) {
        void deplete() {
            try {
                Access.INSTANCE.debit.invoke(vein);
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
                            cost.ticks(), cost.joules(), 1, api.failure.getFloat(mix), List.copyOf(outputs)));
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                LogUtils.getLogger().warn("Skipping unavailable IE mineral preview {}", holder.id(), error);
            }
        }
        return cards;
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
            var ids = new ArrayList<String>();
            for (var row : rows) {
                Object vein = ((Pair<?, ?>) row).getFirst();
                var name = (ResourceLocation) api.name.invoke(vein);
                var center = (ColumnPos) api.position.invoke(vein);
                ids.add(name + "@" + center.x() + "," + center.z() + "/" + api.radius.invoke(vein));
                names.add(name);
                if ((boolean) api.depleted.invoke(vein)) continue;
                var mix = api.mineral.invoke(vein, level);
                api.append(ores, api.outputs.get(mix));
                api.append(spoils, api.spoils.get(mix));
                remaining += Math.max(0, (long) capacity - (int) api.used.invoke(vein));
            }
            var all = new ArrayList<>(ores);
            all.addAll(spoils);
            return new Site(level, pos.immutable(), ids.stream().sorted().collect(Collectors.joining(";")), Set.copyOf(names),
                    capacity <= 0 ? -1 : remaining, ores, all);
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new Unavailable(error);
        }
    }
}
