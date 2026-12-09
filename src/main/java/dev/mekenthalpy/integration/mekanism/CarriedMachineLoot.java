package dev.mekenthalpy.integration.mekanism;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.upgrade.NativeFactoryWork;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class CarriedMachineLoot extends LootModifier {
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Enthalpy.MOD_ID);
    public static final MapCodec<CarriedMachineLoot> CODEC =
            RecordCodecBuilder.mapCodec(builder -> codecStart(builder).apply(builder, CarriedMachineLoot::new));

    static {
        TYPES.register("carry_smelting_upgrades", () -> CODEC);
    }

    private CarriedMachineLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (context.getParamOrNull(LootContextParams.BLOCK_ENTITY) instanceof TileEntityMekanism tile
                && (MekanismMachineSupport.supports(tile) || NativeStorageHolding.supports(tile))
                && (MekanismMachineSupport.needsCarrying(tile) || NativeFactoryWork.hasPaidWork(tile))) {
            for (int i = 0; i < loot.size(); i++) {
                ItemStack drop = loot.get(i);
                if (drop.is(tile.getBlockState().getBlock().asItem())) {
                    ItemStack carried = drop.copyWithCount(1);
                    MekanismMachineSupport.saveToDrop(tile, carried);
                    loot.set(i, carried);
                    if (drop.getCount() > 1) {
                        loot.add(drop.copyWithCount(drop.getCount() - 1));
                    }
                    break;
                }
            }
        }
        return loot;
    }
}
