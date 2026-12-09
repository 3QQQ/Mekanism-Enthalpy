package dev.mekenthalpy.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import mekanism.api.MekanismAPI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.conditions.ICondition;

/** A replacement ore chain needs both registered slurries and its crystallizer product. */
public record SlurryMaterialsCondition(ResourceLocation dirty, ResourceLocation clean, ResourceLocation crystal) implements ICondition {
    static final MapCodec<SlurryMaterialsCondition> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            ResourceLocation.CODEC.fieldOf("dirty").forGetter(SlurryMaterialsCondition::dirty),
            ResourceLocation.CODEC.fieldOf("clean").forGetter(SlurryMaterialsCondition::clean),
            ResourceLocation.CODEC.fieldOf("crystal").forGetter(SlurryMaterialsCondition::crystal)
    ).apply(b, SlurryMaterialsCondition::new));

    @Override
    public boolean test(IContext context) {
        return MekanismAPI.CHEMICAL_REGISTRY.containsKey(dirty) && MekanismAPI.CHEMICAL_REGISTRY.containsKey(clean)
                && BuiltInRegistries.ITEM.containsKey(crystal);
    }

    @Override
    public MapCodec<SlurryMaterialsCondition> codec() {
        return CODEC;
    }
}
