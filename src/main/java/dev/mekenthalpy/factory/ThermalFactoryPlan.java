package dev.mekenthalpy.factory;

import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

public record ThermalFactoryPlan(List<Integer> inputCounts, List<Product> products, int energy, float xp, FluidBatch fluid,
                                 int sharedIngredientCount) {
    public ThermalFactoryPlan(List<Integer> inputCounts, List<Product> products, int energy, float xp) {
        this(inputCounts, products, energy, xp, null, 0);
    }

    public boolean valid(Variant variant) {
        boolean fluidInput = !requiredFluid().isEmpty();
        boolean fluidOutput = fluid != null && !fluid.outputs().isEmpty();
        boolean validFluids = fluid == null || (fluidInput || fluidOutput) && (!fluidInput || variant.hasFluidInput())
                && fluid.outputs().size() <= variant.tankCount() - variant.outputTankStart()
                && fluid.outputs().stream().noneMatch(FluidStack::isEmpty);
        boolean validSharedInput = sharedIngredientCount == 0
                || variant.usesSharedRecipeItem() && sharedIngredientCount > 0 && sharedIngredientCount <= 64;
        return validFluids && validSharedInput
                && (fluidInput || sharedIngredientCount > 0 || inputCounts.stream().anyMatch(count -> count > 0))
                && (fluidOutput || !products.isEmpty())
                && inputCounts.size() == variant.feedRows() && inputCounts.stream().allMatch(count -> count >= 0 && count <= 64)
                && energy > 0 && Float.isFinite(xp) && xp >= 0
                && products.size() <= variant.outputsPerLine() && products.stream().allMatch(Product::valid);
    }

    public FluidStack requiredFluid() { return fluid == null ? FluidStack.EMPTY : fluid.input(); }

    public boolean hasInputFluid(FluidStack supplied) {
        var required = requiredFluid();
        return required.isEmpty() || required.isFluidEqual(supplied) && required.getAmount() <= supplied.getAmount();
    }

    public boolean hasInputs(List<ItemStack> items) {
        if (items.size() != inputCounts.size()) {
            return false;
        }
        for (int row = 0; row < items.size(); row++) {
            if (items.get(row).getCount() < inputCounts.get(row)) {
                return false;
            }
        }
        return true;
    }

    boolean matches(ThermalFactoryPlan other) {
        if (!inputCounts.equals(other.inputCounts) || sharedIngredientCount != other.sharedIngredientCount
                || energy != other.energy || xp != other.xp || products.size() != other.products.size()) {
            return false;
        }
        for (int i = 0; i < products.size(); i++) {
            var left = products.get(i);
            var right = other.products.get(i);
            if (left.chance() != right.chance() || !ItemStack.matches(left.stack(), right.stack())) {
                return false;
            }
        }
        return fluid == null ? other.fluid == null : fluid.matches(other.fluid);
    }

    List<ItemStack> sample(RandomSource random) {
        var sampled = new ArrayList<ItemStack>(products.size());
        for (var product : products) {
            int guaranteed = (int) product.chance();
            int copies = guaranteed + (random.nextFloat() < product.chance() - guaranteed ? 1 : 0);
            if (copies != 0) {
                sampled.add(product.stack().copyWithCount(copies * product.stack().getCount()));
            }
        }
        return List.copyOf(sampled);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        if (inputCounts.size() == 1) {
            tag.putInt("input_count", inputCounts.get(0));
        } else {
            tag.putIntArray("input_counts", inputCounts);
        }
        var outputs = new ListTag();
        for (var product : products) {
            var entry = new CompoundTag();
            entry.put("stack", product.stack().save(new CompoundTag()));
            entry.putFloat("chance", product.chance());
            outputs.add(entry);
        }
        tag.put("products", outputs);
        tag.putInt("energy", energy);
        tag.putFloat("xp", xp);
        if (sharedIngredientCount > 0) {
            tag.putInt("shared_input_count", sharedIngredientCount);
        }
        if (fluid != null) {
            tag.put("fluid", fluid.save());
        }
        return tag;
    }

    static ThermalFactoryPlan load(CompoundTag tag) {
        var products = new ArrayList<Product>();
        if (tag.contains("output", Tag.TAG_COMPOUND)) {
            products.add(new Product(ItemStack.of(tag.getCompound("output")), 1));
        } else {
            var outputs = tag.getList("products", Tag.TAG_COMPOUND);
            for (int i = 0; i < outputs.size(); i++) {
                var entry = outputs.getCompound(i);
                products.add(new Product(ItemStack.of(entry.getCompound("stack")), entry.getFloat("chance")));
            }
        }
        var counts = tag.contains("input_counts", Tag.TAG_INT_ARRAY)
                ? Arrays.stream(tag.getIntArray("input_counts")).boxed().toList() : List.of(tag.getInt("input_count"));
        FluidBatch fluid = tag.contains("fluid", Tag.TAG_COMPOUND) ? FluidBatch.load(tag.getCompound("fluid")) : null;
        return new ThermalFactoryPlan(counts, List.copyOf(products), tag.getInt("energy"), tag.getFloat("xp"), fluid,
                tag.getInt("shared_input_count"));
    }

    public record FluidBatch(FluidStack input, List<FluidStack> outputs) {
        boolean matches(FluidBatch other) {
            if (other == null || !fluidMatches(input, other.input) || outputs.size() != other.outputs.size()) {
                return false;
            }
            for (int i = 0; i < outputs.size(); i++) {
                if (!fluidMatches(outputs.get(i), other.outputs.get(i))) {
                    return false;
                }
            }
            return true;
        }

        private static boolean fluidMatches(FluidStack a, FluidStack b) {
            return a.getAmount() == b.getAmount() && a.isFluidEqual(b);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.put("input", input.writeToNBT(new CompoundTag()));
            var result = new ListTag();
            outputs.forEach(stack -> result.add(stack.writeToNBT(new CompoundTag())));
            tag.put("outputs", result);
            return tag;
        }

        static FluidBatch load(CompoundTag tag) {
            var outputTag = tag.getList("outputs", Tag.TAG_COMPOUND);
            var outputs = new ArrayList<FluidStack>(outputTag.size());
            for (int index = 0; index < outputTag.size(); index++) {
                outputs.add(FluidStack.loadFluidStackFromNBT(outputTag.getCompound(index)));
            }
            return new FluidBatch(FluidStack.loadFluidStackFromNBT(tag.getCompound("input")), List.copyOf(outputs));
        }
    }

    public record Product(ItemStack stack, float chance) {
        boolean valid() {
            return !stack.isEmpty() && Float.isFinite(chance) && chance >= 0
                    && Math.ceil(chance) * stack.getCount() <= stack.getMaxStackSize();
        }
    }
}
