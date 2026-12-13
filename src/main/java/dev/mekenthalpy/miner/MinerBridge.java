package dev.mekenthalpy.miner;

import java.util.List;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.world.item.ItemStack;

public interface MinerBridge {
    VirtualMiner mekenthalpy$miner();
    void mekenthalpy$deliver(List<ItemStack> stacks);

    static VirtualMiner of(TileEntityDigitalMiner tile) {
        return ((MinerBridge) tile).mekenthalpy$miner();
    }
}
