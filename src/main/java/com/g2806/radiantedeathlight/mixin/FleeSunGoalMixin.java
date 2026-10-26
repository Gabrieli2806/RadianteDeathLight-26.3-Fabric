package com.g2806.radiantedeathlight.mixin;

import com.g2806.radiantedeathlight.DeathLightSettings;
import com.g2806.radiantedeathlight.Shade;
import com.g2806.radiantedeathlight.ShadeSearch;
import com.g2806.radiantedeathlight.Sunlight;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A burning mob runs from the traced sun rather than from an open sky: it flees when the sun reaches it, and also
 * when it stands on the edge of a shadow, so it ends up well inside one instead of where the moving edge finds it
 * again. It hides where {@link ShadeSearch} finds deep shade, which under a low sun is the long shadow of a wall and
 * not the space under a one-block roof the sun shines into.
 */
@Mixin(FleeSunGoal.class)
public abstract class FleeSunGoalMixin {

    /** After a search that found no shade, the mob burns where it is for this long before searching again. */
    @Unique
    private static final int RETRY_TICKS = 20;

    @Shadow
    @Final
    protected PathfinderMob mob;

    @Unique
    private long radiantedeathlight$retryAt;

    @WrapOperation(method = "canUse", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;canSeeSky(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean radiantedeathlight$inSun(Level level, BlockPos pos, Operation<Boolean> original) {
        if (!radiantedeathlight$traced()) {
            return original.call(level, pos);
        }
        if (level.getGameTime() < radiantedeathlight$retryAt) {
            return false;
        }
        if (Sunlight.reaches(mob)) {
            return true;
        }
        Boolean deep = Shade.isShaded(level, mob.blockPosition(), mob.getBbHeight(), true);
        return deep != null && !deep;
    }

    @Inject(method = "getHidePos", at = @At("HEAD"), cancellable = true)
    private void radiantedeathlight$hideInShade(CallbackInfoReturnable<Vec3> cir) {
        if (!radiantedeathlight$traced()) {
            return;
        }
        Vec3 hide = ShadeSearch.find(mob);
        if (hide == null) {
            radiantedeathlight$retryAt = mob.level().getGameTime() + RETRY_TICKS;
        }
        cir.setReturnValue(hide);
    }

    @Unique
    private boolean radiantedeathlight$traced() {
        return DeathLightSettings.tracedSunAi() && mob.is(EntityTypeTags.BURN_IN_DAYLIGHT);
    }
}
