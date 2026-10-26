package com.g2806.radiantedeathlight.mixin;

import com.g2806.radiantedeathlight.DeathLightSettings;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.ai.goal.RestrictSunGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zombies get the skeleton's sun goals at the same priorities: keep paths out of the sun, and run for shade while
 * burning with nothing to chase. Only the kinds that burn in daylight; husks do not. The goals are added when the mob
 * is made, so the setting applies to zombies loaded after it changes.
 */
@Mixin(Zombie.class)
public abstract class ZombieGoalsMixin extends Monster {

    private ZombieGoalsMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void radiantedeathlight$seekShade(CallbackInfo ci) {
        if (DeathLightSettings.zombiesSeekShade() && this.is(EntityTypeTags.BURN_IN_DAYLIGHT)) {
            this.goalSelector.addGoal(2, new RestrictSunGoal(this));
            this.goalSelector.addGoal(3, new FleeSunGoal(this, 1.0));
        }
    }
}
