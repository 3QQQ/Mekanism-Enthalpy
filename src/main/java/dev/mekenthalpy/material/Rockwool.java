package dev.mekenthalpy.material;

import dev.mekenthalpy.Enthalpy;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Rockwool {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final Map<DyeColor, DeferredBlock<Block>> COLORS = new EnumMap<>(DyeColor.class);

    static {
        for (var color : DyeColor.values()) {
            var block = BLOCKS.registerSimpleBlock(color.getName() + "_rockwool",
                    BlockBehaviour.Properties.of().mapColor(color.getMapColor()).strength(0.8F).sound(SoundType.WOOL));
            ITEMS.registerSimpleBlockItem(block);
            COLORS.put(color, block);
        }
    }

    private Rockwool() {
    }

    public static Block block(DyeColor color) {
        return COLORS.get(color).get();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}
