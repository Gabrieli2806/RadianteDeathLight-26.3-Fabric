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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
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
 * not the space under a one-block roof the sun shines into, and at noon is the space right under that roof.
 *
 * <p>It walks there on the path the search found, which ends on the shaded block itself (vanilla's path may stop a
 * block short, in the sun beside a small patch of shade) and is not cut short where it crosses sunlit ground. Once
 * the path is done it steps to the middle of the block, since the path counts a block reached from almost half a
 * block away, and the edge of a one-block shadow is no place to stop.
 */
@Mixin(FleeSunGoal.class)
public abstract class FleeSunGoalMixin extends Goal {

    /** After a search that found no shade, the mob burns where it is for this long before searching again. */
    @Unique
    private static final int RETRY_TICKS = 20;
    /** How close to the middle of its hiding place the mob steps before it stops. */
    @Unique
    private static final double SETTLED = 0.15;
    /** Ticks the mob may spend stepping to the middle before it gives up, for one that is pushed about. */
    @Unique
    private static final int SETTLE_TICKS = 40;
    /** Further than this from its hiding place when the path ends, the mob did not get there and stops trying. */
    @Unique
    private static final double ARRIVED = 1.5;

    @Shadow
    @Final
    protected PathfinderMob mob;
    @Shadow
    private double wantedX;
    @Shadow
    private double wantedY;
    @Shadow
    private double wantedZ;
    @Shadow
    @Final
    private double speedModifier;

    @Unique
    private long radiantedeathlight$retryAt;
    @Unique
    private final ShadeSearch.Search radiantedeathlight$search = new ShadeSearch.Search();
    @Unique
    private @Nullable Path radiantedeathlight$path;
    @Unique
    private int radiantedeathlight$settleTicks;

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
        ShadeSearch.Result result = ShadeSearch.step(mob, radiantedeathlight$search);
        radiantedeathlight$path = radiantedeathlight$search.takePath();
        if (result.outcome() == ShadeSearch.Outcome.NONE) {
            radiantedeathlight$retryAt = mob.level().getGameTime() + RETRY_TICKS;
        }
        // While the search is still going (out of rays for this tick) the goal does not start; it asks again soon.
        cir.setReturnValue(result.pos());
    }

    @WrapOperation(method = "start", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(DDDD)Z"))
    private boolean radiantedeathlight$walkToShade(PathNavigation navigation, double x, double y, double z,
        double speed, Operation<Boolean> original) {
        Path path = radiantedeathlight$path;
        radiantedeathlight$path = null;
        radiantedeathlight$settleTicks = 0;
        if (!radiantedeathlight$traced()) {
            return original.call(navigation, x, y, z, speed);
        }
        BlockPos target = BlockPos.containing(x, y, z);
        if (path == null || !path.getTarget().equals(target)) {
            path = navigation.createPath(target, 0);
        }
        ShadeSearch.pathingToShade = true;
        try {
            return navigation.moveTo(path, speed);
        } finally {
            ShadeSearch.pathingToShade = false;
        }
    }

    @Inject(method = "canContinueToUse", at = @At("RETURN"), cancellable = true)
    private void radiantedeathlight$settle(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && radiantedeathlight$traced()
            && radiantedeathlight$settleTicks < SETTLE_TICKS) {
            double distance = radiantedeathlight$distanceToWanted();
            cir.setReturnValue(distance > SETTLED && distance < ARRIVED);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return radiantedeathlight$traced();
    }

    @Override
    public void tick() {
        if (!radiantedeathlight$traced() || !mob.getNavigation().isDone()) {
            return;
        }
        // Slower the closer it gets, so the last step ends in the middle instead of overshooting back and forth.
        radiantedeathlight$settleTicks++;
        double distance = radiantedeathlight$distanceToWanted();
        mob.getMoveControl().setWantedPosition(wantedX, wantedY, wantedZ,
            speedModifier * Math.clamp(distance * 2.0, 0.25, 1.0));
    }

    @Unique
    private double radiantedeathlight$distanceToWanted() {
        double dx = wantedX - mob.getX();
        double dz = wantedZ - mob.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Unique
    private boolean radiantedeathlight$traced() {
        return DeathLightSettings.tracedSunAi() && mob.is(EntityTypeTags.BURN_IN_DAYLIGHT);
    }
}
