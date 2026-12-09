package dev.mekenthalpy.item;

import dev.mekenthalpy.crop.CultivationEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class ExperienceStewItem extends Item {
    ExperienceStewItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        var remainder = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide && entity instanceof Player player) {
            CultivationEffects.giveStoredExperience(player, 3);
        }
        return remainder;
    }
}
