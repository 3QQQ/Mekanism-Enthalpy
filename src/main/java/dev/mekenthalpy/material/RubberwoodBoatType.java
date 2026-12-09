package dev.mekenthalpy.material;

import java.util.function.Supplier;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;

public final class RubberwoodBoatType {
    public static final EnumProxy<Boat.Type> TYPE = new EnumProxy<>(Boat.Type.class,
            (Supplier<Block>) () -> Rubberwood.PLANKS.get(), "mekenthalpy:rubberwood",
            (Supplier<Item>) () -> Rubberwood.BOAT.get(), (Supplier<Item>) () -> Rubberwood.CHEST_BOAT.get(),
            (Supplier<Item>) () -> Items.STICK, false);

    private RubberwoodBoatType() {
    }
}
