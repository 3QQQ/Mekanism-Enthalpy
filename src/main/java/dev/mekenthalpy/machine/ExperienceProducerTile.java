package dev.mekenthalpy.machine;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

abstract class ExperienceProducerTile extends EnthalpyConfigurableTile implements MachineUpgrades.KnowledgeHost, ExperienceSource {
    private static final String XP = "mekenthalpy_device_experience";
    private static final String FRACTION = "mekenthalpy_device_experience_hundredths";
    static final int HUNDREDTHS_PER_POINT = 100;
    private static final int CAPACITY = 1_600;
    static final int MAX_EXPERIENCE_HUNDREDTHS = CAPACITY * HUNDREDTHS_PER_POINT;
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CARRIED =
            COMPONENTS.registerComponentType("device_experience", builder -> builder.persistent(Codec.intRange(0, CAPACITY)));
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CARRIED_FRACTION =
            COMPONENTS.registerComponentType("device_experience_hundredths",
                    builder -> builder.persistent(Codec.intRange(0, HUNDREDTHS_PER_POINT - 1)));
    private int points;
    private int fraction;

    ExperienceProducerTile(Holder<Block> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }

    final void storeExperience(int earned) {
        if (earned > 0 && MachineUpgrades.stats(this).knowledgeStorage()) {
            storeExperienceHundredths((long) earned * HUNDREDTHS_PER_POINT);
        }
    }

    @Override
    public final int storedExperience() {
        return points;
    }

    private int experienceSpace() {
        return (CAPACITY - points) * HUNDREDTHS_PER_POINT - fraction;
    }

    final void storeExperienceHundredths(long earned) {
        int credit = Math.clamp(earned, 0, experienceSpace());
        if (credit > 0) {
            int total = fraction + credit;
            points += total / HUNDREDTHS_PER_POINT;
            fraction = total % HUNDREDTHS_PER_POINT;
            setChanged();
        }
    }

    @Override
    public final void takeExperience(int amount) {
        if (amount > 0) {
            points -= Math.min(points, amount);
            setChanged();
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (points != 0) {
            tag.putInt(XP, points);
        }
        if (fraction != 0) {
            tag.putInt(FRACTION, fraction);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        points = Math.clamp(tag.getInt(XP), 0, CAPACITY);
        fraction = points < CAPACITY ? Math.clamp(tag.getInt(FRACTION), 0, HUNDREDTHS_PER_POINT - 1) : 0;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (points != 0) {
            builder.set(CARRIED.get(), points);
        }
        if (fraction != 0) {
            builder.set(CARRIED_FRACTION.get(), fraction);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        points = input.getOrDefault(CARRIED.get(), 0);
        fraction = points < CAPACITY ? input.getOrDefault(CARRIED_FRACTION.get(), 0) : 0;
    }
}
