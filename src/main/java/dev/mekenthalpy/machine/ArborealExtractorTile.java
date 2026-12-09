package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.TreeExtractingRecipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class ArborealExtractorTile extends BlockEntity {
    static final TagKey<Item> FERTILIZER = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "arboreal_fertilizer"));
    private static final TagKey<Item> STRONG_FERTILIZER = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "arboreal_strong_fertilizer"));
    private static final int RATE = 20;
    private static final int WORK_SCALE = 12;
    private final MachineRecipeIndex<SingleRecipeInput, TreeExtractingRecipe> recipes =
            new MachineRecipeIndex<>(TreeExtractingRecipe.TYPE, TreeExtractingRecipe.CODEC.codec());

    // Separate the machine's internal production from its drain-only fluid capability.
    private final OutputTank output = new OutputTank();
    private final ItemStackHandler fertilizer = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(FERTILIZER);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private String recipeSignature = "";
    private int work;
    private int bonusBatches;
    private boolean strongBonus;

    ArborealExtractorTile(BlockPos pos, BlockState state) {
        super(ArborealExtractorBlock.TILE.get(), pos, state);
    }

    public FluidTank tank() {
        return output;
    }

    public ItemStackHandler fertilizer() {
        return fertilizer;
    }

    static void tick(Level world, BlockPos pos, BlockState state, ArborealExtractorTile tile) {
        if (world instanceof ServerLevel server && Math.floorMod(world.getGameTime() + pos.asLong(), RATE) == 0) {
            tile.harvest(server, pos, state);
        }
    }

    private void harvest(ServerLevel world, BlockPos pos, BlockState state) {
        if (world.hasNeighborSignal(pos)) {
            light(world, state, false);
            return;
        }

        var root = pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        var match = findTree(world, root);
        if (match == null) {
            if (work != 0 || !recipeSignature.isEmpty()) {
                work = 0;
                recipeSignature = "";
                setChanged();
            }
            light(world, state, false);
            return;
        }
        if (!match.signature().equals(recipeSignature)) {
            recipeSignature = match.signature();
            work = 0;
            setChanged();
        }
        var recipe = match.holder().value();
        int required = recipe.ticks() * WORK_SCALE;
        var supplement = fertilizer.getStackInSlot(0);
        boolean fertilized = bonusBatches > 0 || !supplement.isEmpty();
        boolean strong = bonusBatches > 0 ? strongBonus : supplement.is(STRONG_FERTILIZER);
        int baseAmount = recipe.liquid().getAmount();
        int amount = fertilized ? (strong ? 2 * baseAmount : (3 * baseAmount + 1) / 2) : baseAmount;
        var batch = recipe.liquid().copyWithAmount(amount);
        if (output.produce(batch, FluidTank.FluidAction.SIMULATE) != batch.getAmount()) {
            light(world, state, false);
            return;
        }

        // Divide this interval's work so a change in the number of taps does not reprice old work.
        work += RATE * WORK_SCALE / attachedExtractors(world, root);
        if (work >= required) {
            if (fertilized) {
                if (bonusBatches == 0) {
                    fertilizer.extractItem(0, 1, false);
                    strongBonus = strong;
                    bonusBatches = strong ? 16 : 8;
                }
                bonusBatches--;
            }
            output.produce(batch, FluidTank.FluidAction.EXECUTE);
            work = 0;
        }
        light(world, state, true);
        setChanged();
    }

    private MachineRecipeIndex.Entry<TreeExtractingRecipe> findTree(ServerLevel world, BlockPos root) {
        if (!world.isLoaded(root) || !world.isLoaded(root.below())) {
            return null;
        }
        var trunk = world.getBlockState(root);
        var soil = world.getBlockState(root.below());
        for (var candidate : recipes.entries(world)) {
            var recipe = candidate.holder().value();
            if (isVerticalLog(trunk, recipe) && soil.is(recipe.soil()) && validCanopy(world, root, recipe)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean validCanopy(ServerLevel world, BlockPos root, TreeExtractingRecipe recipe) {
        int height = 0;
        while (height < recipe.scanHeight() && isVerticalLog(world.getBlockState(root.above(height)), recipe)) {
            height++;
        }
        if (height < recipe.height()) {
            return false;
        }
        var top = root.above(height - 1);
        int leaves = 0;
        for (var pos : BlockPos.betweenClosed(top.offset(-3, -2, -3), top.offset(3, 2, 3))) {
            if (!world.isLoaded(pos)) {
                continue;
            }
            var state = world.getBlockState(pos);
            if (state.is(recipe.leaves()) && !state.getOptionalValue(BlockStateProperties.PERSISTENT).orElse(true)
                    && ++leaves >= recipe.leafCount()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isVerticalLog(BlockState state, TreeExtractingRecipe recipe) {
        return state.is(recipe.logs()) && state.getOptionalValue(BlockStateProperties.AXIS).orElse(null) == Direction.Axis.Y;
    }

    private static int attachedExtractors(ServerLevel world, BlockPos root) {
        int count = 0;
        for (var side : Direction.Plane.HORIZONTAL) {
            var pos = root.relative(side);
            if (!world.isLoaded(pos) || world.hasNeighborSignal(pos)) {
                continue;
            }
            var block = world.getBlockState(pos);
            if (block.is(ArborealExtractorBlock.BLOCK.get())
                    && block.getValue(BlockStateProperties.HORIZONTAL_FACING) == side.getOpposite()) {
                count++;
            }
        }
        return Math.max(1, count);
    }

    private void light(Level world, BlockState state, boolean active) {
        if (state.getValue(BlockStateProperties.LIT) != active) {
            world.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, active), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        output.writeToNBT(registries, tag);
        tag.put("fertilizer", fertilizer.serializeNBT(registries));
        tag.putString("tree_recipe", recipeSignature);
        tag.putInt("tree_work_units", work);
        tag.putInt("boosted_batches", bonusBatches);
        tag.putBoolean("strong_boost", strongBonus);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        output.readFromNBT(registries, tag);
        output.setFluid(output.getFluid().copyWithAmount(Math.min(output.getFluidAmount(), output.getCapacity())));
        fertilizer.deserializeNBT(registries, tag.getCompound("fertilizer"));
        recipeSignature = tag.getString("tree_recipe");
        work = tag.contains("tree_work_units") ? Math.clamp(tag.getInt("tree_work_units"), 0, WORK_SCALE * 72_000)
                : Math.clamp(tag.getInt("tree_work"), 0, 72_000) * WORK_SCALE;
        bonusBatches = Math.clamp(tag.getInt("boosted_batches"), 0, 16);
        strongBonus = tag.getBoolean("strong_boost");
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!output.isEmpty()) {
            builder.set(ArborealExtractorBlock.CARRIED_SAP.get(), SimpleFluidContent.copyOf(output.getFluid()));
        }
        if (!fertilizer.getStackInSlot(0).isEmpty()) {
            builder.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(fertilizer.getStackInSlot(0))));
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        FluidStack contents = input.getOrDefault(ArborealExtractorBlock.CARRIED_SAP.get(), SimpleFluidContent.EMPTY).copy();
        output.setFluid(contents.copyWithAmount(Math.min(contents.getAmount(), output.getCapacity())));
        var fertilizerContents = input.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        fertilizer.setStackInSlot(0, fertilizerContents.copyOne());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Fluid");
        tag.remove("fertilizer");
    }

    private final class OutputTank extends FluidTank {
        private OutputTank() {
            super(TreeExtractingRecipe.CAPACITY);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        private int produce(FluidStack resource, FluidAction action) {
            return super.fill(resource, action);
        }

        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    }
}
