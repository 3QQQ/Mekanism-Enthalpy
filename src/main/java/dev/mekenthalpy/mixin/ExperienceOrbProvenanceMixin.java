package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.crop.CultivationEffects;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbProvenanceMixin {
    @WrapOperation(method = "award", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean mekenthalpy$markNewOrbs(ServerLevel level, Entity entity, Operation<Boolean> original) {
        if (CultivationEffects.awardingBottledExperience() && entity instanceof ExperienceOrb orb) {
            CultivationEffects.markBottledExperience(orb);
        }
        return original.call(level, entity);
    }

    @WrapOperation(method = "tryMergeToExisting", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<ExperienceOrb> mekenthalpy$findMatchingOrbs(ServerLevel level, EntityTypeTest<Entity, ExperienceOrb> type,
            AABB bounds, Predicate<? super ExperienceOrb> predicate, Operation<List<ExperienceOrb>> original) {
        boolean bottled = CultivationEffects.awardingBottledExperience();
        Predicate<ExperienceOrb> matching = orb -> CultivationEffects.bottledExperience(orb) == bottled && predicate.test(orb);
        return original.call(level, type, bounds, matching);
    }

    @Inject(method = "merge", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$separateOrbOrigins(ExperienceOrb other, CallbackInfo callback) {
        if (CultivationEffects.bottledExperience((ExperienceOrb) (Object) this) != CultivationEffects.bottledExperience(other)) {
            callback.cancel();
        }
    }
}
