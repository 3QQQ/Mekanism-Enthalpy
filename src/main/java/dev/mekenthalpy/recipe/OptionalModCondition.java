package dev.mekenthalpy.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public record OptionalModCondition(String modId, Dynamic<?> condition) implements ICondition {
    public static final MapCodec<OptionalModCondition> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            Codec.STRING.fieldOf("modid").forGetter(OptionalModCondition::modId),
            Codec.PASSTHROUGH.fieldOf("condition").forGetter(OptionalModCondition::condition)
    ).apply(builder, OptionalModCondition::new));
    private static final DeferredRegister<MapCodec<? extends ICondition>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Enthalpy.MOD_ID);

    static {
        TYPES.register("optional_mod_condition", () -> CODEC);
        TYPES.register("slurry_materials_exist", () -> SlurryMaterialsCondition.CODEC);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    @Override
    public boolean test(IContext context) {
        // The provider owns the nested codec and registers it only when loaded.
        return ModList.get().isLoaded(modId) && ICondition.CODEC.parse(condition).result()
                .map(nested -> nested.test(context)).orElse(false);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
