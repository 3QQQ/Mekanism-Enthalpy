package dev.mekenthalpy.item.filter;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import org.jetbrains.annotations.Nullable;

public final class EquipmentFluidTank extends FluidHandlerItemStack {
    private final Supplier<@Nullable IngressFilter> preset;

    public EquipmentFluidTank(Supplier<DataComponentType<SimpleFluidContent>> component, ItemStack stack, int capacity,
            Supplier<@Nullable IngressFilter> preset) {
        super(component, stack, capacity);
        this.preset = preset;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return canFillFluidType(stack);
    }

    @Override
    public boolean canFillFluidType(FluidStack fluid) {
        var filter = preset.get();
        return filter == null || filter.admits(fluid);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return getFluid().getAmount() >= getTankCapacity(0) ? 0 : super.fill(resource, action);
    }
}
