package dev.mekenthalpy.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.material.OrganicResources;
import dev.mekenthalpy.recipe.CompostContributionRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BatchComposterTile extends ExperienceProducerTile {
    private static final int BASE_TICKS = 120;
    public static final int TARGET = CompostContributionRecipe.BATCH_TARGET;
    private static final String WORK_KEY = "mekenthalpy_batch_compost";
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Work>> CARRIED =
            COMPONENTS.registerComponentType("compost_work", builder -> builder.persistent(Work.CODEC));

    private final MachineRecipeIndex<SingleRecipeInput, CompostContributionRecipe> recipes =
            new MachineRecipeIndex<>(CompostContributionRecipe.TYPE, CompostContributionRecipe.CODEC.codec());
    private List<InputInventorySlot> inputs;
    private OutputInventorySlot compost;
    private int units;
    private int elapsed;
    private int duration;

    BatchComposterTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var config = configComponent.getConfig(TransmissionType.ITEM);
        config.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, inputs.toArray(InputInventorySlot[]::new)));
        config.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, compost));
        MachinePortRoles.items(config);
        config.setDataType(DataType.INPUT, RelativeSide.LEFT);
        config.setDataType(DataType.OUTPUT, RelativeSide.BACK);
        config.setEjecting(true);
        ejectorComponent = new TileComponentEjector(this).setOutputData(configComponent, TransmissionType.ITEM);
    }

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        var slots = new ArrayList<InputInventorySlot>(9);
        for (int i = 0; i < 9; i++) {
            var slot = InputInventorySlot.at(this::accepts, listener, 33 + 18 * (i % 3), 17 + 18 * (i / 3));
            slots.add(slot);
            holder.addSlot(slot);
        }
        inputs = List.copyOf(slots);
        compost = OutputInventorySlot.at(listener, 126, 35);
        holder.addSlot(compost);
        return holder.build();
    }

    private boolean accepts(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel world) || contribution(world, stack) > 0;
    }

    private int contribution(ServerLevel world, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        for (var entry : recipes.entries(world)) {
            var rule = entry.holder().value();
            if (rule.ingredient().test(stack)) {
                return rule.contribution();
            }
        }
        return CompostContributionRecipe.vanillaContribution(stack);
    }

    @Override
    protected boolean onUpdateServer() {
        boolean update = super.onUpdateServer();
        setActive(canFunction() && advance((ServerLevel) getLevel()));
        return update;
    }

    private boolean advance(ServerLevel world) {
        var used = new ArrayList<InputInventorySlot>(inputs.size());
        int total = units;
        for (var slot : inputs) {
            int weight = contribution(world, slot.getStack());
            if (weight > 0) {
                used.add(slot);
                total += weight;
            }
        }
        if (used.isEmpty()) {
            return false;
        }
        int produced = total / TARGET;
        var output = OrganicResources.COMPOST.toStack(Math.max(1, produced));
        if (!compost.insertItem(output, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return false;
        }
        if (duration == 0) {
            int nativeTicks = MekanismUtils.getTicks(this, BASE_TICKS);
            duration = Math.ceilDiv(nativeTicks * 1_000, MachineUpgrades.stats(this).deviceRate(1_000));
        }
        if (++elapsed >= duration) {
            for (var slot : used) {
                slot.shrinkStack(1, Action.EXECUTE);
            }
            units = total % TARGET;
            elapsed = 0;
            duration = 0;
            if (produced > 0) {
                compost.insertItem(output, Action.EXECUTE, AutomationType.INTERNAL);
                storeExperience(produced);
            }
        }
        setChanged();
        return true;
    }

    public int compostUnits() {
        return units;
    }

    public double progress() {
        return units / (double) TARGET;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableInt.create(() -> units, value -> units = value));
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (units != 0 || elapsed != 0) {
            tag.put(WORK_KEY, Work.CODEC.encodeStart(NbtOps.INSTANCE, snapshot()).getOrThrow());
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag.contains(WORK_KEY) ? Work.CODEC.parse(NbtOps.INSTANCE, tag.get(WORK_KEY)).result().orElse(Work.EMPTY) : Work.EMPTY);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (units != 0 || elapsed != 0) {
            builder.set(CARRIED.get(), snapshot());
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        restore(input.getOrDefault(CARRIED.get(), Work.EMPTY));
    }

    private Work snapshot() {
        return new Work(units, elapsed, duration);
    }

    private void restore(Work work) {
        units = work.units();
        elapsed = work.elapsed();
        duration = work.duration();
    }

    private record Work(int units, int elapsed, int duration) {
        static final Work EMPTY = new Work(0, 0, 0);
        static final Codec<Work> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                Codec.intRange(0, TARGET - 1).fieldOf("units").forGetter(Work::units),
                Codec.intRange(0, BASE_TICKS).fieldOf("elapsed").forGetter(Work::elapsed),
                Codec.intRange(0, BASE_TICKS).fieldOf("duration").forGetter(Work::duration)
        ).apply(builder, Work::new));

        Work {
            elapsed = Math.min(elapsed, duration);
        }
    }
}
