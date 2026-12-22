package dev.mekenthalpy.duct;

import dev.mekenthalpy.Enthalpy;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/** A physical cover panel, with a material recorded on the item. */
public final class DuctCover extends Item {
    private static final String MATERIAL = "mekenthalpy_cover_material";
    private static final TagKey<Block> ADDITIONAL = materialTag("additional");
    private static final TagKey<Block> EXCLUDED = materialTag("excluded");

    DuctCover() { super(new Properties()); }

    private static TagKey<Block> materialTag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(
              Enthalpy.MOD_ID, "duct_cover_materials/" + name));
    }

    public static boolean isBlank(ItemStack stack) {
        return stack.is(Ducts.COVER.get()) && !stack.hasCraftingRemainingItem()
              && !stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(MATERIAL);
    }

    /** The cover stores one default block state. Item contents and state overrides are never consumed. */
    public static Block sourceBlock(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item) || stack.isEmpty()
              || !stack.getComponentsPatch().isEmpty() || stack.hasCraftingRemainingItem()) return Blocks.AIR;
        var block = item.getBlock();
        return usable(block.defaultBlockState()) ? block : Blocks.AIR;
    }

    @Nullable
    public static ResourceLocation materialId(ItemStack stack) {
        if (!stack.is(Ducts.COVER.get())) return null;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(MATERIAL)) return null;
        return ResourceLocation.tryParse(data.copyTag().getString(MATERIAL));
    }

    public static BlockState material(ItemStack stack) {
        var id = materialId(stack);
        return id == null ? Blocks.AIR.defaultBlockState()
              : BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR).defaultBlockState();
    }

    public static ItemStack withMaterial(Block block) {
        var stack = Ducts.COVER.toStack();
        var data = new CompoundTag();
        data.putString(MATERIAL, BuiltInRegistries.BLOCK.getKey(block).toString());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    static boolean usable(BlockState state) {
        if (state.isAir() || state.is(EXCLUDED) || state.hasBlockEntity() || !state.getFluidState().isEmpty()
              || state.getRenderShape() != RenderShape.MODEL || state.getBlock().hasDynamicShape()) return false;
        var view = EmptyBlockGetter.INSTANCE;
        return state.isCollisionShapeFullBlock(view, BlockPos.ZERO)
              && (state.isSolidRender(view, BlockPos.ZERO) || state.is(ADDITIONAL));
    }

    @Override
    public Component getName(ItemStack stack) {
        var id = materialId(stack);
        if (id == null) return super.getName(stack);
        Component name = BuiltInRegistries.BLOCK.getOptional(id).<Component>map(Block::getName)
              .orElseGet(() -> Component.literal(id.toString()));
        return Component.translatable("item.mekenthalpy.duct_cover_named", name);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var material = material(stack);
        if (isBlank(stack)) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.cover_bind"));
            tooltip.add(Component.translatable("tooltip.mekenthalpy.cover_core"));
        } else if (material.isAir()) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.cover_unavailable"));
        } else if (!usable(material)) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.cover_excluded"));
        } else {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.cover_material", material.getBlock().getName()));
        }
    }
}
