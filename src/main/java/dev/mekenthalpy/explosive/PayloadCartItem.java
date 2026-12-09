package dev.mekenthalpy.explosive;

import dev.mekenthalpy.rail.RailVehiclePlacement;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class PayloadCartItem extends Item {
    private final Payload payload;

    PayloadCartItem(Properties properties, Payload payload) {
        super(properties);
        this.payload = payload;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return RailVehiclePlacement.place(context, this::create);
    }

    private PayloadCart create(Level level, ItemStack stack) {
        var cart = EnthalpyExplosives.cart(payload).create(level);
        if (cart != null) {
            cart.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        }
        return cart;
    }

    static void registerDispensers() {
        for (Payload payload : Payload.values()) {
            if (payload.hasBlock()) {
                var item = EnthalpyExplosives.cartItem(payload);
                RailVehiclePlacement.registerDispenser(item, item::create);
            }
        }
    }
}
