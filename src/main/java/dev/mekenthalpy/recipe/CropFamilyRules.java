package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.CropBlock;
import org.jetbrains.annotations.Nullable;

/** Optional naming conventions for plants where the planted block is not the block that bears fruit. */
record CropFamilyRules(Map<Item, Item> harvests, Map<Item, Item> fruitBlocks) {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "mekenthalpy/crop_families.json");

    record Rule(String namespace, String seedSuffix, String fruitBlock, String harvest) {
        private static final Codec<Rule> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.STRING.fieldOf("namespace").forGetter(Rule::namespace),
                Codec.STRING.fieldOf("seed_suffix").forGetter(Rule::seedSuffix),
                Codec.STRING.optionalFieldOf("fruit_block", "").forGetter(Rule::fruitBlock),
                Codec.STRING.optionalFieldOf("harvest", "").forGetter(Rule::harvest)
        ).apply(b, Rule::new));

        Rule {
            if (seedSuffix.isEmpty() || fruitBlock.isEmpty() == harvest.isEmpty()) {
                throw new IllegalArgumentException("A plant family needs a seed suffix and exactly one fruit_block or harvest");
            }
            ResourceLocation.fromNamespaceAndPath(namespace, seedSuffix);
            ResourceLocation.fromNamespaceAndPath(namespace, (fruitBlock + harvest).replace("{name}", "sample"));
        }

        @Nullable
        ResourceLocation target(ResourceLocation id) {
            if (!namespace.equals(id.getNamespace()) || !id.getPath().endsWith(seedSuffix)) return null;
            String stem = id.getPath().substring(0, id.getPath().length() - seedSuffix.length());
            String path = (fruitBlock + harvest).replace("{name}", stem);
            return path.isEmpty() ? null : id.withPath(path);
        }
    }

    static List<Rule> read(ResourceManager manager) throws IOException {
        try (var reader = manager.openAsReader(FILE)) {
            return Rule.CODEC.listOf().parse(JsonOps.INSTANCE, GsonHelper.parseArray(reader)).getOrThrow();
        }
    }

    static CropFamilyRules resolve(List<Rule> rules, RegistryAccess access) {
        var harvests = new HashMap<Item, Item>();
        var fruitBlocks = new HashMap<Item, Item>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof BlockItem)) continue;
            var name = BuiltInRegistries.ITEM.getKey(item);
            for (var rule : rules) {
                var target = rule.target(name);
                if (target == null) continue;
                if (rule.fruitBlock().isEmpty()) {
                    BuiltInRegistries.ITEM.getOptional(target).ifPresent(product -> harvests.put(item, product));
                } else if (BuiltInRegistries.BLOCK.get(target) instanceof CropBlock crop) {
                    var product = MatureCropHarvest.find(access, crop, crop.asItem());
                    if (product != null) {
                        harvests.put(item, product);
                        // The old auto recipe used an internal fruit block. Only resume paid work with it.
                        if (crop.asItem() != item) fruitBlocks.put(crop.asItem(), product);
                    }
                }
                if (harvests.containsKey(item)) break;
            }
        }
        return new CropFamilyRules(harvests, fruitBlocks);
    }
}
