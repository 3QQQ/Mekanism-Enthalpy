package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.TreeExtractingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.recipes.SawmillRecipe.ChanceOutput;
import mekanism.api.recipes.cache.CachedRecipe.OperationTracker;
import mekanism.api.recipes.inputs.IInputHandler;
import mekanism.api.recipes.outputs.IOutputHandler;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismTileEntityTypes;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** The original sawmill remains responsible for input use, power and secondary rolls. */
public final class ResinFunnel implements IFluidHandler {
    private final TileEntityMekanism host;
    final IExtendedFluidTank tank;
    private final MachineRecipeIndex<SingleRecipeInput, TreeExtractingRecipe> trees =
          new MachineRecipeIndex<>(TreeExtractingRecipe.TYPE, TreeExtractingRecipe.CODEC.codec());

    ResinFunnel(TileEntityMekanism host) {
        this.host = host;
        tank = BasicFluidTank.output(8000, host::setChanged);
    }

    static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MekanismTileEntityTypes.PRECISION_SAWMILL.get(),
              (tile, side) -> outlet(tile));
        for (var tier : FactoryTier.values()) {
            var type = MekanismTileEntityTypes.getFactoryTile(tier, FactoryType.SAWING);
            if (type != null) event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type.get(), (tile, side) -> outlet(tile));
        }
        // Optional factories have their own registrations. Register only actual blocks.
        var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        for (var id : registry.keySet()) {
            if (!MekanismMachineSupport.isExternalSawingId(id)) continue;
            var block = registry.get(id);
            event.registerBlock(Capabilities.FluidHandler.BLOCK,
                  (level, pos, state, entity, face) -> entity instanceof TileEntityMekanism tile ? outlet(tile) : null, block);
        }
    }

    private static IFluidHandler outlet(TileEntityMekanism tile) {
        var component = NativeProcessingExperience.find(tile);
        return component == null ? null : component.funnel;
    }

    @Override public int getTanks() { return 1; }
    @Override public int getTankCapacity(int index) { return index == 0 ? tank.getCapacity() : 0; }
    @Override public FluidStack getFluidInTank(int index) { return index == 0 ? tank.getFluid().copy() : FluidStack.EMPTY; }
    @Override public boolean isFluidValid(int index, FluidStack stack) { return false; }
    @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
    @Override public FluidStack drain(FluidStack stack, FluidAction action) {
        return tank.isFluidEqual(stack) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount, FluidAction action) {
        if (amount <= 0 || host.isRemoved()) return FluidStack.EMPTY;
        return tank.extract(amount, action.execute() ? Action.EXECUTE : Action.SIMULATE, AutomationType.EXTERNAL);
    }

    public static FluidStack product(TreeExtractingRecipe recipe) {
        var liquid = recipe.liquid();
        return liquid.copyWithAmount(Math.max(1, liquid.getAmount() / 4));
    }

    private FluidStack dose(ItemStack input) {
        if (!(host.getLevel() instanceof ServerLevel level) || !(input.getItem() instanceof BlockItem log)
              || !MachineUpgrades.resin(host)) return FluidStack.EMPTY;
        for (var entry : trees.entries(level)) {
            var recipe = entry.holder().value();
            if (log.getBlock().defaultBlockState().is(recipe.logs())) {
                return product(recipe);
            }
        }
        return FluidStack.EMPTY;
    }

    public static IOutputHandler<ChanceOutput> wrap(TileEntityMekanism tile, IInputHandler<ItemStack> input,
          IOutputHandler<ChanceOutput> output) {
        var component = NativeProcessingExperience.find(tile);
        if (component == null || component.funnel == null) return output;
        var funnel = component.funnel;
        return new IOutputHandler<>() {
            private FluidStack planned = FluidStack.EMPTY;

            @Override
            public void calculateOperationsCanSupport(OperationTracker tracker, ChanceOutput items) {
                output.calculateOperationsCanSupport(tracker, items);
                planned = funnel.dose(input.getInput());
                if (!planned.isEmpty()) {
                    int room = funnel.tank.isEmpty() || funnel.tank.isFluidEqual(planned) ? funnel.tank.getNeeded() : 0;
                    tracker.updateOperations(room / planned.getAmount());
                }
            }

            @Override
            public void handleOutput(ChanceOutput items, int operations) {
                if (!planned.isEmpty() && operations > 0) {
                    funnel.tank.insert(planned.copyWithAmount(planned.getAmount() * operations), Action.EXECUTE, AutomationType.INTERNAL);
                }
                output.handleOutput(items, operations);
            }
        };
    }
}
