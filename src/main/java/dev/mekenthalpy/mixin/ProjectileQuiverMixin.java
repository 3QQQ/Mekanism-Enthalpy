package dev.mekenthalpy.mixin;

import dev.mekenthalpy.item.innovation.PotionQuiverItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileQuiverMixin {
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private static void mekenthalpy$drawStoredArrow(ItemStack weapon, ItemStack ammo, LivingEntity shooter,
            CallbackInfoReturnable<List<ItemStack>> result) {
        if (!PotionQuiverItem.isSample(ammo)) {
            return;
        }
        int count = shooter.level() instanceof ServerLevel level
                ? EnchantmentHelper.processProjectileCount(level, weapon, shooter, 1) : 1;
        var paid = count > 0 ? PotionQuiverItem.settle(weapon, ammo, shooter) : ItemStack.EMPTY;
        if (paid.isEmpty()) {
            result.setReturnValue(List.of());
            return;
        }
        var projectiles = new ArrayList<ItemStack>(count);
        projectiles.add(paid);
        for (int i = 1; i < count; i++) {
            var phantom = paid.copy();
            phantom.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
            projectiles.add(phantom);
        }
        result.setReturnValue(projectiles);
    }
}
