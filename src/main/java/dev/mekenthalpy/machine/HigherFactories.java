package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeEnergy;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.blocktype.BlockType;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType.BlockEntitySupplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

/** Each installed addon contributes an independent branch above the same ultimate machine. */
public final class HigherFactories {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final Map<ResourceLocation, List<BlockRegistryObject<?, ?>>> FAMILIES = new HashMap<>();
    private static final List<Link> LINKS = new ArrayList<>();
    private static final String EXTRAS = "mekanism_extras";
    private static final String EVOLVED = "evolvedmekanism";

    public enum Tier {
        ABSOLUTE(EXTRAS, 11), SUPREME(EXTRAS, 13), COSMIC(EXTRAS, 15), INFINITE(EXTRAS, 17),
        OVERCLOCKED(EVOLVED, 11), QUANTUM(EVOLVED, 13), DENSE(EVOLVED, 15), MULTIVERSAL(EVOLVED, 17), CREATIVE(EVOLVED, 19);

        private final String mod;
        private final int lines;

        Tier(String mod, int lines) {
            this.mod = mod;
            this.lines = lines;
        }

        public String modId() {
            return mod;
        }

        public String prefix() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public int lines() {
            return lines;
        }
    }

    public record Extension(Tier tier, ResourceLocation parent, ResourceLocation previous) implements Attribute {}

    private record Link(BlockRegistryObject<?, ?> from, BlockRegistryObject<?, ?> to, Tier tier) {}

    private HigherFactories() {}

    static <T extends EnthalpyConfigurableTile> void extend(BlockRegistryObject<?, ?> ultimate,
            BlockEntitySupplier<T> constructor, Function<Machine<T>, ? extends Block> create) {
        var parent = ultimate.getId();
        String suffix = parent.getPath().substring("ultimate_".length());
        BlockRegistryObject<?, ?> previous = ultimate;
        for (var tier : Tier.values()) {
            if (!ModList.get().isLoaded(tier.mod)) continue;
            if (tier == Tier.ABSOLUTE || tier == Tier.OVERCLOCKED) previous = ultimate;
            var extension = new Extension(tier, parent, previous.getId());
            var variant = new Variant<>(tier.prefix() + "_" + suffix, ultimate, constructor, create, extension);
            LINKS.add(new Link(previous, variant.block, tier));
            FAMILIES.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(variant.block);
            previous = variant.block;
        }
    }

    private static final class Variant<T extends EnthalpyConfigurableTile> {
        private final BlockRegistryObject<?, ?> block;
        private final TileEntityTypeRegistryObject<T> tile;

        Variant(String name, BlockRegistryObject<?, ?> ultimate, BlockEntitySupplier<T> constructor,
                Function<Machine<T>, ? extends Block> create, Extension extension) {
            block = BLOCKS.register(name, () -> create.apply(type(ultimate.get(), extension)));
            tile = TILES.mekBuilder(block, constructor)
                    .clientTicker(TileEntityMekanism::tickClient).serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD).build();
        }

        private Machine<T> type(Block ultimate, Extension extension) {
            var original = BlockType.get(ultimate);
            var machine = new Machine<T>(() -> tile, original.getDescription());
            // Use the family's own side configuration, GUI, sounds and upgrades. Never share the tier or successor.
            machine.add(original.getAll().toArray(Attribute[]::new));
            machine.remove(AttributeTier.class, AttributeUpgradeable.class);
            var energy = original.get(AttributeEnergy.class);
            machine.add(extension, new AttributeEnergy(energy::getUsage,
                    () -> energy.getConfigStorage() / FactoryTier.ULTIMATE.processes * extension.tier().lines()));
            return machine;
        }
    }

    public static void register(IEventBus bus) {
        // All the native families must have registered their ultimate blocks first.
        BLOCKS.register(bus);
        TILES.register(bus);
        bus.addListener(HigherFactories::linkInstallers);
    }

    private static void linkInstallers(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (var link : LINKS) {
                var type = BlockType.get(link.to().get());
                var origin = BlockType.get(link.from().get());
                var tier = link.tier();
                // The two installers query different attributes, so both first steps coexist on Ultimate.
                if (tier.mod.equals(EXTRAS)) {
                    Extras.connect(origin, type, link);
                } else {
                    var factoryTier = FactoryTier.valueOf(tier.name());
                    if (factoryTier.processes != tier.lines()) throw new IllegalStateException("Unexpected Evolved factory tier " + tier);
                    type.add(new AttributeTier<>(factoryTier));
                    origin.add(new AttributeUpgradeable(link::to));
                }
            }
        });
    }

    private static final class Extras {
        private static void connect(BlockType from, BlockType to, Link link) {
            try {
                var cls = Class.forName("com.jerry.mekextras.common.block.attribute.ExtraAttributeTier").asSubclass(Attribute.class);
                var upgrade = Class.forName("com.jerry.mekextras.common.block.attribute.ExtraAttributeUpgradeable").asSubclass(Attribute.class);
                var id = ResourceLocation.fromNamespaceAndPath(EXTRAS, link.tier().prefix() + "_smelting_factory");
                var template = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow();
                var attribute = Attribute.get(template, cls);
                Object tier = cls.getMethod("tier").invoke(attribute);
                if (tier.getClass().getField("processes").getInt(tier) != link.tier().lines()) {
                    throw new IllegalStateException("Unexpected Extras factory tier " + id);
                }
                to.add(attribute);
                Supplier<BlockRegistryObject<?, ?>> target = link::to;
                from.add(upgrade.getConstructor(Supplier.class).newInstance(target));
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot link the native Extras installer for " + link.to().getId(), error);
            }
        }
    }

    @Nullable
    public static Extension extension(Block block) {
        return Attribute.get(block, Extension.class);
    }

    public static int lines(Block block, int original) {
        var tier = extension(block);
        return tier == null ? original : tier.tier().lines();
    }

    public static List<ItemLike> includeExtensions(List<ItemLike> originals) {
        if (FAMILIES.isEmpty()) return originals;
        List<ItemLike> result = new ArrayList<>();
        for (var machine : originals) {
            result.add(machine);
            var extra = FAMILIES.get(BuiltInRegistries.ITEM.getKey(machine.asItem()));
            if (extra != null) result.addAll(extra);
        }
        return List.copyOf(result);
    }
}
