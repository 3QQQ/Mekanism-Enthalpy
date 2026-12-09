package dev.mekenthalpy.item.innovation;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

record MagnetFilter(Holder<Item> item, DataComponentPatch components) {
    static final MapCodec<MagnetFilter> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("item").forGetter(MagnetFilter::item),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(MagnetFilter::components)
    ).apply(instance, MagnetFilter::new));

    static MagnetFilter from(ItemStack stack) {
        return new MagnetFilter(stack.getItemHolder(), stack.getComponentsPatch());
    }

    boolean matches(ItemStack stack) {
        return stack.is(item) && components.equals(stack.getComponentsPatch());
    }
}
