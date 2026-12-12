package dev.mekenthalpy.integration.thermal;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class MachinePartDrops extends LootModifier {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> REGISTRY =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Enthalpy.MOD_ID);
    private static final Codec<MachinePartDrops> CODEC = Codec.unit(() -> new MachinePartDrops(new LootItemCondition[0]));

    static {
        REGISTRY.register("drop_cross_machine_parts", () -> CODEC);
    }

    private MachinePartDrops(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> drops, LootContext context) {
        var tile = context.getParamOrNull(LootContextParams.BLOCK_ENTITY);
        if (tile instanceof RedstoneFactoryTile) {
            return drops;
        }
        int holding = HoldingSupport.level(tile);
        if (holding > 0) {
            drops.stream().filter(stack -> stack.is(tile.getBlockState().getBlock().asItem())).findFirst()
                    .ifPresent(stack -> HoldingSupport.restore(stack, holding));
        }
        var parts = MachineParts.get(tile);
        if (parts == null || parts.belongsToStructure() || !parts.hasParts()) {
            return drops;
        }
        var device = drops.stream().filter(drop -> drop.is(tile.getBlockState().getBlock().asItem())).findFirst().orElse(ItemStack.EMPTY);
        if (device.isEmpty()) {
            return drops;
        }
        if (parts.carriesParts()) {
            MekCarriedParts.write(device, tile.getType(), parts.serializeNBT());
        } else {
            for (ItemStack part : parts.copies()) {
                if (!part.isEmpty()) {
                    drops.add(part);
                }
            }
        }
        return drops;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
