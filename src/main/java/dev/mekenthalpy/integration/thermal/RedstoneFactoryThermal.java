package dev.mekenthalpy.integration.thermal;

import cofh.core.util.helpers.FluidHelper;
import cofh.lib.api.control.IRedstoneControllable.ControlMode;
import cofh.lib.api.control.ISecurable.AccessMode;
import cofh.lib.api.fluid.IFluidStackHolder;
import cofh.lib.api.inventory.IItemStackHolder;
import cofh.lib.common.inventory.ItemStackHolder;
import cofh.lib.common.inventory.ItemStorageCoFH;
import cofh.lib.common.fluid.FluidStackHolder;
import cofh.lib.util.helpers.SecurityHelper;
import cofh.thermal.core.common.item.SlotSealItem;
import cofh.thermal.core.util.managers.machine.BottlerRecipeManager;
import cofh.thermal.core.util.managers.machine.BrewerRecipeManager;
import cofh.thermal.core.util.managers.machine.ChillerRecipeManager;
import cofh.thermal.core.util.managers.machine.InsolatorRecipeManager;
import cofh.thermal.core.util.managers.machine.PressRecipeManager;
import cofh.thermal.core.util.managers.machine.CentrifugeRecipeManager;
import cofh.thermal.core.util.managers.machine.CrucibleRecipeManager;
import cofh.thermal.core.util.managers.machine.CrystallizerRecipeManager;
import cofh.thermal.core.util.managers.machine.FurnaceRecipeManager;
import cofh.thermal.core.util.managers.machine.PyrolyzerRecipeManager;
import cofh.thermal.core.util.managers.machine.RefineryRecipeManager;
import cofh.thermal.core.util.managers.machine.PulverizerRecipeManager;
import cofh.thermal.core.util.managers.machine.SawmillRecipeManager;
import cofh.thermal.core.util.managers.machine.SmelterRecipeManager;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import cofh.thermal.lib.util.managers.AbstractManager;
import cofh.thermal.lib.util.managers.IRecipeManager;
import cofh.thermal.lib.util.references.ThermalTags;
import cofh.thermal.lib.util.recipes.IMachineInventory;
import cofh.thermal.lib.util.recipes.MachineProperties;
import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.FactorySpecialization;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.factory.ThermalFactoryPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mekanism.api.tier.BaseTier;
import mekanism.common.item.ItemTierInstaller;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

public final class RedstoneFactoryThermal {
    private static final MachineProperties STOCK_PROPERTIES = new MachineProperties();
    private static final Map<ResourceLocation, Variant> STARTER_FACTORIES = Map.ofEntries(
            Map.entry(ThermalEndpoints.REDSTONE_FURNACE, Variant.BASIC),
            Map.entry(ThermalEndpoints.PULVERIZER, Variant.BASIC_PULVERIZING),
            Map.entry(ThermalEndpoints.SAWMILL, Variant.BASIC_SAWING),
            Map.entry(ThermalEndpoints.INDUCTION_SMELTER, Variant.BASIC_INDUCTION),
            Map.entry(ThermalEndpoints.REFINERY, Variant.BASIC_REFINING),
            Map.entry(ThermalEndpoints.BOTTLER, Variant.BASIC_BOTTLING),
            Map.entry(ThermalEndpoints.CRYSTALLIZER, Variant.BASIC_CRYSTALLIZING),
            Map.entry(ThermalEndpoints.CRUCIBLE, Variant.BASIC_MELTING),
            Map.entry(ThermalEndpoints.CENTRIFUGE, Variant.BASIC_CENTRIFUGING),
            Map.entry(ThermalEndpoints.PYROLYZER, Variant.BASIC_PYROLYZING),
            Map.entry(ThermalEndpoints.CHILLER, Variant.BASIC_CHILLING),
            Map.entry(ThermalEndpoints.PRESS, Variant.BASIC_PRESSING),
            Map.entry(ThermalEndpoints.INSOLATOR, Variant.BASIC_INSOLATING),
            Map.entry(ThermalEndpoints.BREWER, Variant.BASIC_BREWING));

    private RedstoneFactoryThermal() {
    }

    public static long minimumMeltingCost(ItemStack input, ThermalFactoryPlan plan) {
        return RenewableLavaCost.minimum(input, plan);
    }

    public static ThermalFactoryPlan find(ItemStack input) {
        return find(Variant.BASIC, input, ItemStack.EMPTY);
    }

    public static ThermalFactoryPlan find(Variant variant, ItemStack input, ItemStack catalyst) {
        return find(variant, List.of(input), catalyst);
    }

    public static ThermalFactoryPlan find(Variant variant, List<ItemStack> inputs, ItemStack catalyst) {
        return find(variant, inputs, catalyst, STOCK_PROPERTIES);
    }

    public static ThermalFactoryPlan find(Variant variant, List<ItemStack> inputs, ItemStack catalyst, MachineProperties properties) {
        return find(variant, inputs, catalyst, FluidStack.EMPTY, properties);
    }

    public static ThermalFactoryPlan find(Variant variant, List<ItemStack> inputs, ItemStack catalyst,
                                          FluidStack fluid, MachineProperties properties) {
        return find(variant, inputs, catalyst, fluid, properties, false);
    }

    public static ThermalFactoryPlan find(Variant variant, List<ItemStack> inputs, ItemStack catalyst, FluidStack fluid,
                                          MachineProperties properties, boolean specialized) {
        if (inputs.size() != variant.feedRows() || fluid.isEmpty() && catalyst.isEmpty() && inputs.stream().allMatch(ItemStack::isEmpty)) {
            return null;
        }
        if (variant.process() == Process.WET_SIEVING) {
            return WetSievingRecipe.find(inputs.get(0), fluid, properties, specialized);
        }
        var effective = properties == null ? STOCK_PROPERTIES : properties;
        var feedOnly = view(variant, inputs, ItemStack.EMPTY, fluid, effective);
        var view = catalyst.isEmpty() ? feedOnly : view(variant, inputs, catalyst, fluid, effective);
        var recipe = ((IRecipeManager) manager(variant)).getRecipe(view);
        if (recipe == null || recipe.getInputFluids().size() > 1) {
            return null;
        }
        // Catalyst recipes roll consumption when queried with a catalyst. Mold and die recipes report exact counts.
        var nativeCounts = recipe.getInputItemCounts(variant.usesSharedRecipeItem() ? view : feedOnly);
        int sharedCount = 0;
        var counts = nativeCounts;
        if (variant.usesSharedRecipeItem() && nativeCounts.size() == variant.feedRows() + 1) {
            sharedCount = nativeCounts.get(variant.feedRows());
            counts = nativeCounts.subList(0, variant.feedRows());
        }
        var outputs = recipe.getOutputItems(view);
        var chances = recipe.getOutputItemChances(view);
        if (counts.size() != variant.feedRows() || outputs.size() != chances.size()
                || variant.process() == Process.SMELTING && (outputs.size() != 1 || chances.get(0) != 1F)) {
            return null;
        }
        var fluidCounts = recipe.getInputFluidCounts(view);
        if (fluidCounts.size() != recipe.getInputFluids().size()
                || !fluidCounts.isEmpty() && (fluid.isEmpty() || fluidCounts.get(0) <= 0)) {
            return null;
        }
        var products = new ArrayList<ThermalFactoryPlan.Product>(outputs.size());
        for (int i = 0; i < outputs.size(); i++) {
            float chance = chances.get(i);
            if (specialized && variant.process() == Process.INDUCTION && i > 0
                    && recipe instanceof FactoryThermalAugments.OutputRules rules && rules.mekenthalpy$canSort(i)) {
                chance = FactorySpecialization.slagChance(outputs.get(i), chance);
            }
            products.add(new ThermalFactoryPlan.Product(outputs.get(i).copy(), chance));
        }
        int dose = fluidCounts.isEmpty() ? 0 : fluidCounts.get(0);
        if (specialized && variant.process() == Process.BOTTLING && dose > 0 && outputs.size() == 1
                && inputs.get(0).is(net.minecraft.world.item.Items.DIRT)) {
            dose = FactorySpecialization.meteredWater(fluid, outputs.get(0), dose);
        }
        var inputFluid = dose == 0 ? FluidStack.EMPTY : new FluidStack(fluid, dose);
        var outputFluids = recipe.getOutputFluids(view);
        var batch = inputFluid.isEmpty() && outputFluids.isEmpty() ? null
                : new ThermalFactoryPlan.FluidBatch(inputFluid, outputFluids.stream().map(FluidStack::copy).toList());
        var plan = new ThermalFactoryPlan(List.copyOf(counts), List.copyOf(products), recipe.getEnergy(view), recipe.getXp(view), batch, sharedCount);
        return plan.valid(variant) ? plan : null;
    }

    public static boolean validFluidInput(Variant variant, FluidStack fluid) {
        if (fluid.isEmpty()) {
            return false;
        }
        return switch (variant.process()) {
            case REFINING -> RefineryRecipeManager.instance().validRecipe(fluid);
            case BOTTLING -> BottlerRecipeManager.instance().validFluid(fluid);
            case CRYSTALLIZING -> CrystallizerRecipeManager.instance().validFluid(fluid);
            case CHILLING -> ChillerRecipeManager.instance().validFluid(fluid);
            case INSOLATING -> FluidHelper.IS_WATER.test(fluid);
            case BREWING -> BrewerRecipeManager.instance().validFluid(fluid);
            case WET_SIEVING -> WetSievingRecipe.recipes().stream().anyMatch(recipe -> recipe.accepts(fluid));
            default -> false;
        };
    }

    public static boolean validFeed(Variant variant, ItemStack stack) {
        return switch (variant.process()) {
            case INDUCTION -> SmelterRecipeManager.instance().validItem(stack);
            case BOTTLING -> BottlerRecipeManager.instance().validItem(stack);
            case CRYSTALLIZING -> CrystallizerRecipeManager.instance().validItem(stack);
            case MELTING -> CrucibleRecipeManager.instance().validRecipe(stack);
            case CENTRIFUGING -> CentrifugeRecipeManager.instance().validRecipe(stack);
            case PYROLYZING -> PyrolyzerRecipeManager.instance().validRecipe(stack);
            case PRESSING -> PressRecipeManager.instance().validInput(stack);
            case INSOLATING -> InsolatorRecipeManager.instance().validRecipe(stack);
            case BREWING -> BrewerRecipeManager.instance().validItem(stack);
            case WET_SIEVING -> WetSievingRecipe.recipes().stream().anyMatch(recipe -> recipe.getInputItems().get(0).test(stack));
            default -> find(variant, stack, ItemStack.EMPTY) != null;
        };
    }

    public static boolean validCatalyst(Variant variant, ItemStack stack) {
        return switch (variant.process()) {
            case INDUCTION -> SmelterRecipeManager.instance().validCatalyst(stack);
            case PULVERIZING -> PulverizerRecipeManager.instance().validCatalyst(stack);
            case INSOLATING -> InsolatorRecipeManager.instance().validCatalyst(stack);
            case CHILLING -> ChillerRecipeManager.instance().validItem(stack);
            case PRESSING -> PressRecipeManager.instance().validDie(stack);
            default -> false;
        };
    }

    public static int sampleSharedItemUse(Variant variant, List<ItemStack> inputs, ItemStack catalyst,
                                          ThermalFactoryPlan plan, MachineProperties properties) {
        if (catalyst.isEmpty()) {
            return 0;
        }
        if (variant.usesSharedRecipeItem()) {
            return isReusableRecipeItem(variant, catalyst) ? 0 : plan.sharedIngredientCount();
        }
        var view = view(variant, inputs, catalyst, plan.requiredFluid(), properties == null ? STOCK_PROPERTIES : properties);
        var recipe = ((IRecipeManager) manager(variant)).getRecipe(view);
        if (recipe == null) {
            return 0;
        }
        var counts = recipe.getInputItemCounts(view);
        return counts.size() > variant.feedRows() ? counts.get(variant.feedRows()) : 0;
    }

    static boolean isReusableRecipeItem(Variant variant, ItemStack stack) {
        return stack.is(variant.process() == Process.CHILLING ? ThermalTags.Items.MACHINE_CASTS : ThermalTags.Items.MACHINE_DIES);
    }

    public static int basePower(Variant variant) {
        return variant.process() == Process.WET_SIEVING ? WetSievingRecipe.BASE_POWER : manager(variant).getBasePower();
    }

    private static AbstractManager manager(Variant variant) {
        return switch (variant.process()) {
            case SMELTING -> FurnaceRecipeManager.instance();
            case PULVERIZING -> PulverizerRecipeManager.instance();
            case SAWING -> SawmillRecipeManager.instance();
            case INDUCTION -> SmelterRecipeManager.instance();
            case REFINING -> RefineryRecipeManager.instance();
            case BOTTLING -> BottlerRecipeManager.instance();
            case CRYSTALLIZING -> CrystallizerRecipeManager.instance();
            case MELTING -> CrucibleRecipeManager.instance();
            case CENTRIFUGING -> CentrifugeRecipeManager.instance();
            case PYROLYZING -> PyrolyzerRecipeManager.instance();
            case CHILLING -> ChillerRecipeManager.instance();
            case PRESSING -> PressRecipeManager.instance();
            case INSOLATING -> InsolatorRecipeManager.instance();
            case BREWING -> BrewerRecipeManager.instance();
            case WET_SIEVING -> throw new IllegalArgumentException("Wet sieving uses its own recipe type");
        };
    }

    public static boolean isUnclaimed(GameProfile owner) {
        return SecurityHelper.isDefaultProfile(owner);
    }

    public static boolean canAccess(int mode, GameProfile owner, Player player) {
        return mode >= 0 && mode < AccessMode.values().length && AccessMode.values()[mode].matches(owner, player);
    }

    public static void onInstaller(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getEntity().isSpectator()
                || !(event.getItemStack().getItem() instanceof ItemTierInstaller installer)
                || !ThermalEndpoints.available()) {
            return;
        }
        var pos = event.getPos();
        var state = level.getBlockState(pos);
        var tile = level.getBlockEntity(pos);
        var player = event.getEntity();
        if (tile instanceof RedstoneFactoryTile factory && state.getBlock() instanceof RedstoneFactoryBlock) {
            event.setCanceled(true);
            var next = factory.variant().next();
            if (next == null || installer.getFromTier() != (factory.variant().tier() == null ? null : factory.variant().tier().getBaseTier())
                    || installer.getToTier() != next.tier().getBaseTier() || !canReach(player, factory) || !factory.canAccess(player)) {
                event.setCancellationResult(InteractionResult.FAIL);
                return;
            }
            event.setCancellationResult(upgradeFactory(level, factory, next, player, event.getItemStack()));
            return;
        }
        var id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        var starter = id == null ? null : STARTER_FACTORIES.get(id);
        if (starter == null || !(tile instanceof MachineBlockEntity source)
                || installer.getFromTier() != null || installer.getToTier() != BaseTier.BASIC) {
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(convert(level, source, starter, player, event.getItemStack()));
    }

    private static InteractionResult convert(ServerLevel level, MachineBlockEntity source, Variant starter, Player player, ItemStack installer) {
        var pos = source.getBlockPos();
        if (!canReach(player, source) || !CofhParts.canAccess(source, player)) {
            return InteractionResult.FAIL;
        }
        var state = source.getBlockState();
        var saved = source.saveWithoutMetadata();
        int firstOutput = starter.feedRows() + (starter.hasCatalyst() ? 1 : 0);
        int supportedSlots = firstOutput + starter.outputsPerLine();
        int firstAugment = source.invSize() - source.augSize();
        var charger = ((CofhParts.MachineCharger) source).mekenthalpy$chargeSlot();
        var chargeItem = charger.getItemStack().copy();
        var stockAugments = new ArrayList<ItemStack>(source.augSize());
        boolean supportedAugments = true;
        for (int i = 0; i < source.augSize(); i++) {
            var augment = source.getSlot(firstAugment + i).getItemStack().copy();
            supportedAugments &= augment.isEmpty() || i < FactoryThermalAugments.configuredSlots()
                    && FactoryThermalAugments.accepts(starter, augment, stockAugments);
            stockAugments.add(augment);
        }
        if (saved.contains("Filter")) {
            // CoFH stores its active filter on the machine. A factory keeps it with the removable augment.
            var filter = saved.getCompound("Filter");
            boolean carried = false;
            for (var augment : stockAugments) {
                var type = MekThermalPart.forStack(augment);
                if (type == MekThermalPart.ITEM_FILTER && filter.contains("ItemInv", Tag.TAG_LIST)
                        || type == MekThermalPart.FLUID_FILTER && filter.contains("TankInv", Tag.TAG_LIST)) {
                    augment.getOrCreateTag().put("Filter", filter.copy());
                    carried = true;
                    break;
                }
            }
            if (!carried) {
                return blocked(player);
            }
        }
        var catalyst = starter.hasCatalyst() ? source.getSlot(starter.feedRows()).getItemStack().copy() : ItemStack.EMPTY;
        var recipeCatalyst = ThermalEndpoints.recipeInput(catalyst);
        if (!supportedAugments || hasUnsupportedSetup(source, saved, firstOutput, supportedSlots, firstAugment, charger)
                || !recipeCatalyst.isEmpty() && !validCatalyst(starter, recipeCatalyst)) {
            return blocked(player);
        }

        var inputs = new ArrayList<ItemStack>(starter.feedRows());
        for (int row = 0; row < starter.feedRows(); row++) {
            inputs.add(source.getSlot(row).getItemStack().copy());
        }
        var outputs = new ArrayList<ItemStack>(starter.outputsPerLine());
        for (int slot = firstOutput; slot < supportedSlots; slot++) {
            outputs.add(source.getSlot(slot).getItemStack().copy());
        }
        int energy = source.getEnergyStorage().getEnergyStored();
        int xp = source.getXpStorage().getXpStored();
        var augments = FactoryThermalAugments.evaluate(stockAugments);
        var fluids = new ArrayList<FluidStack>(starter.tankCount());
        for (int tank = 0; tank < starter.tankCount(); tank++) {
            var content = source.getTank(tank).getFluidStack().copy();
            if (content.getAmount() > starter.tankCapacity(tank) * starter.lines() * augments.fluidStorage()) {
                return blocked(player);
            }
            fluids.add(content);
        }
        var fluidInput = starter.hasFluidInput() ? fluids.get(0) : FluidStack.EMPTY;
        var recipeInputs = inputs.stream().map(ThermalEndpoints::recipeInput).toList();
        ThermalFactoryPlan identity = find(starter, recipeInputs, recipeCatalyst, fluidInput, null);
        ThermalFactoryPlan plan = find(starter, recipeInputs, recipeCatalyst, fluidInput, source.getMachineProperties());
        int remaining = saved.getInt("Proc");
        boolean active = saved.getBoolean("Active");
        if (remaining < 0 || remaining > 0 && !active
                || active && (identity == null || plan == null || remaining > plan.energy() || saved.getInt("ProcMax") != plan.energy()
                || !plan.hasInputs(recipeInputs) || !plan.hasInputFluid(fluidInput)
                || plan.sharedIngredientCount() > recipeCatalyst.getCount())) {
            return blocked(player);
        }
        if (energy > starter.capacity() * augments.storage() || xp > RedstoneFactoryTile.XP_CAPACITY) {
            return blocked(player);
        }
        int paid = active ? plan.energy() - remaining : 0;
        var parts = MachineParts.get(source);
        var installed = parts == null ? null : parts.serializeNBT();
        var control = source.securityControl();
        var owner = control.getOwner();
        int access = control.getAccess().ordinal();
        var directions = new FactoryControls();
        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        if (java.util.Arrays.stream(Direction.values()).anyMatch(side -> source.getSideConfig(side).ordinal() != FactoryControls.NONE)) {
            for (Direction side : Direction.values()) {
                directions.setSide(FactoryControls.relativeSide(side, facing), source.getSideConfig(side).ordinal());
            }
        }
        directions.setRedstone(source.getMode().ordinal());
        directions.setTransfer((source.getTransferIn() ? 1 : 0) | (source.getTransferOut() ? 2 : 0));
        var target = starter.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);

        // Thermal can spill stacks and XP when the original block is replaced.
        for (int slot = 0; slot < supportedSlots; slot++) {
            source.getSlot(slot).setItemStack(ItemStack.EMPTY);
        }
        for (int slot = firstAugment; slot < source.invSize(); slot++) {
            source.getSlot(slot).setItemStack(ItemStack.EMPTY);
        }
        for (int tank = 0; tank < fluids.size(); tank++) {
            source.getTank(tank).setFluidStack(FluidStack.EMPTY);
        }
        charger.setItemStack(ItemStack.EMPTY);
        source.getXpStorage().setXpStored(0);
        if (!level.setBlock(pos, target, Block.UPDATE_ALL) || !(level.getBlockEntity(pos) instanceof RedstoneFactoryTile factory)) {
            if (!level.getBlockState(pos).is(state.getBlock())) {
                level.setBlock(pos, state, Block.UPDATE_ALL);
            }
            if (level.getBlockEntity(pos) instanceof MachineBlockEntity restored) {
                restored.load(saved);
                restored.setChanged();
            }
            return InteractionResult.FAIL;
        }
        factory.loadStockAugments(stockAugments);
        factory.controls().load(directions.save());
        factory.receiveOriginalFluids(fluids);
        factory.chargeInventory().setStackInSlot(0, chargeItem);
        factory.acceptTransfer(inputs, catalyst, outputs, energy, xp, owner, access, plan, identity, paid, installed);
        factory.assignOwner(player.getGameProfile());
        return consumeInstaller(player, installer);
    }

    private static InteractionResult upgradeFactory(ServerLevel level, RedstoneFactoryTile source, Variant next, Player player, ItemStack installer) {
        var pos = source.getBlockPos();
        var state = source.getBlockState();
        var saved = source.saveWithoutMetadata();
        var snapshot = source.snapshotForUpgrade(saved, next);
        var target = next.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        if (!level.setBlock(pos, target, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(pos) instanceof RedstoneFactoryTile upgraded && upgraded.variant() == next) {
            upgraded.load(snapshot);
            upgraded.assignOwner(player.getGameProfile());
            upgraded.setChanged();
            return consumeInstaller(player, installer);
        }

        level.setBlock(pos, state, Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof RedstoneFactoryTile restored) {
            restored.load(saved);
            restored.setChanged();
        }
        return InteractionResult.FAIL;
    }

    private static boolean canReach(Player player, BlockEntity tile) {
        var pos = tile.getBlockPos();
        return !tile.isRemoved() && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 64;
    }

    private static InteractionResult consumeInstaller(Player player, ItemStack installer) {
        if (!player.getAbilities().instabuild) {
            installer.shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    private static boolean hasUnsupportedSetup(MachineBlockEntity source, CompoundTag saved, int firstOutput, int supportedSlots,
                                               int firstAugment, ItemStorageCoFH charger) {
        for (int index = 0; index < firstAugment; index++) {
            var slot = source.getSlot(index);
            var stack = slot.getItemStack();
            if (slot == charger) {
                if (index < supportedSlots || !stack.isEmpty()
                        && (stack.getCount() != 1 || !RedstoneFactoryTile.acceptsChargeItem(stack))) {
                    return true;
                }
            } else if (stack.getItem() instanceof SlotSealItem
                    && (index >= firstOutput || !ThermalEndpoints.isSlotSeal(stack))
                    || index >= supportedSlots && !stack.isEmpty()) {
                return true;
            }
        }
        return source.getMode().ordinal() > ControlMode.HIGH.ordinal()
                || !saved.getList("Enchantments", Tag.TAG_COMPOUND).isEmpty();
    }

    private static InteractionResult blocked(Player player) {
        player.displayClientMessage(Component.translatable("message.mekenthalpy.redstone_factory_blocked"), true);
        return InteractionResult.FAIL;
    }

    private static RecipeView view(Variant variant, List<ItemStack> inputs, ItemStack catalyst, FluidStack fluid, MachineProperties properties) {
        var slots = new ArrayList<IItemStackHolder>(inputs.size() + 1);
        for (var input : inputs) {
            slots.add(new ItemStackHolder(input));
        }
        if (variant.usesSharedRecipeItem() || !catalyst.isEmpty()) {
            slots.add(new ItemStackHolder(catalyst));
        }
        List<IFluidStackHolder> tanks = variant.hasFluidInput() ? List.of(new FluidStackHolder(fluid)) : List.of();
        return new RecipeView(slots, tanks, properties);
    }

    private record RecipeView(List<IItemStackHolder> slots, List<IFluidStackHolder> tanks, MachineProperties properties) implements IMachineInventory {
        @Override public List<? extends IItemStackHolder> inputSlots() { return slots; }
        @Override public List<? extends IFluidStackHolder> inputTanks() { return tanks; }
        @Override public MachineProperties getMachineProperties() { return properties; }
    }
}
