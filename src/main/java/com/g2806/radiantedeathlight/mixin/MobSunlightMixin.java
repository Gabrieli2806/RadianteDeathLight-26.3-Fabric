package com.g2806.radiantedeathlight.mixin;

import com.g2806.radiantedeathlight.DeathLightSettings;
import com.g2806.radiantedeathlight.Sunlight;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla burns undead whose block can see the sky straight up, wherever the sun actually is. Here the sky test is
 * whether the sun itself reaches the mob; the rest of vanilla's conditions (daytime, light level, rain, water,
 * powder snow, a helmet) still apply, and the ray is only cast once they have passed.
 */
@Mixin(Mob.class)
public class MobSunlightMixin {

    @ModifyExpressionValue(method = "isSunBurnTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;canSeeSky(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean radiantedeathlight$sunReaches(boolean canSeeSky) {
        return DeathLightSettings.tracedSunBurning() ? Sunlight.reaches((Mob) (Object) this) : canSeeSky;
    }
}
