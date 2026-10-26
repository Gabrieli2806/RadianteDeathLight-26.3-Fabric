package com.g2806.radiantedeathlight.mixin;

import com.g2806.radiantedeathlight.DeathLightSettings;
import com.g2806.radiantedeathlight.Shade;
import com.g2806.radiantedeathlight.ShadeSearch;
import com.g2806.radiantedeathlight.Sunlight;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A mob avoiding the sun (RestrictSunGoal) cuts its paths short before the first block the sun reaches, as vanilla
 * does with blocks open to the sky, but by the traced sun. A mob in deep shade keeps to deep shade, so it stops a
 * little inside the shadow rather than on its edge; a mob in shallow shade may still walk anywhere shaded, so it can
 * get deeper. A mob walking to the shade {@link ShadeSearch} found for it is not held back: the way there may cross
 * the sun.
 */
@Mixin(GroundPathNavigation.class)
public abstract class GroundPathNavigationMixin extends PathNavigation {

    @Unique
    private boolean radiantedeathlight$deep;

    private GroundPathNavigationMixin(Mob mob, Level level) {
        super(mob, level);
    }

    @WrapOperation(method = "trimPath", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;canSeeSky(Lnet/minecraft/core/BlockPos;)Z", ordinal = 0))
    private boolean radiantedeathlight$mobInSun(Level level, BlockPos pos, Operation<Boolean> original) {
        if (!radiantedeathlight$traced()) {
            return original.call(level, pos);
        }
        // A mob setting off for shade it found keeps its whole path, as vanilla does for a mob in the sun.
        if (ShadeSearch.pathingToShade || Sunlight.reaches(mob)) {
            return true;
        }
        Boolean deep = Shade.isShaded(level, mob.blockPosition(), mob.getBbHeight(), true);
        radiantedeathlight$deep = deep != null && deep;
        return false;
    }

    @WrapOperation(method = "trimPath", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;canSeeSky(Lnet/minecraft/core/BlockPos;)Z", ordinal = 1))
    private boolean radiantedeathlight$nodeInSun(Level level, BlockPos pos, Operation<Boolean> original) {
        if (!radiantedeathlight$traced()) {
            return original.call(level, pos);
        }
        // Out of rays this tick counts as sun: the path ends early and the mob stays where it is safe.
        Boolean shaded = Shade.isShaded(level, pos, mob.getBbHeight(), radiantedeathlight$deep);
        return shaded == null || !shaded;
    }

    @Unique
    private boolean radiantedeathlight$traced() {
        return DeathLightSettings.tracedSunAi() && mob.is(EntityTypeTags.BURN_IN_DAYLIGHT);
    }
}
