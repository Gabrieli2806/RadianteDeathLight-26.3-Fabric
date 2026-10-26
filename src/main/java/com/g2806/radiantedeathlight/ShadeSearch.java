package com.g2806.radiantedeathlight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where a mob in the sun goes to hide: the nearest of a handful of random spots around it that stand in deep shade
 * of the traced sun. Vanilla took any block with something above it, which under a low sun is no shade at all, and
 * skipped the long shadows of the evening, which are.
 */
public final class ShadeSearch {

    private static final int TRIES = 24;
    private static final int RADIUS = 10;
    private static final int HEIGHT = 3;

    private ShadeSearch() {
    }

    /** A place in deep shade to walk to, or null when none was found (or the level ran out of rays this tick). */
    public static @Nullable Vec3 find(PathfinderMob mob) {
        Level level = mob.level();
        RandomSource random = mob.getRandom();
        BlockPos origin = mob.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < TRIES; i++) {
            // Half the tries stay close: shade a few steps away beats shade at the edge of the search.
            int radius = i % 2 == 0 ? RADIUS / 2 : RADIUS;
            BlockPos column = origin.offset(random.nextInt(radius * 2 + 1) - radius, 0,
                random.nextInt(radius * 2 + 1) - radius);
            double distance = column.distSqr(origin);
            if (distance >= bestDistance) {
                continue;
            }
            BlockPos feet = standable(mob, level, column);
            if (feet == null) {
                continue;
            }
            Boolean shaded = Shade.isShaded(level, feet, mob.getBbHeight(), true);
            if (shaded == null) {
                break;
            }
            if (shaded) {
                best = feet;
                bestDistance = distance;
            }
        }
        return best == null ? null : Vec3.atBottomCenterOf(best);
    }

    /** The highest place within a few blocks of the mob's height in this column where it can stand, or null. */
    private static @Nullable BlockPos standable(PathfinderMob mob, Level level, BlockPos column) {
        for (int dy = HEIGHT; dy >= -HEIGHT; dy--) {
            BlockPos feet = column.above(dy);
            if (!level.isLoaded(feet)) {
                return null;
            }
            BlockPos ground = feet.below();
            if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)
                || !level.noCollision(mob, mob.getDimensions(mob.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(feet)))) {
                continue;
            }
            PathType type = WalkNodeEvaluator.getPathTypeStatic(mob, feet);
            return mob.getPathfindingMalus(type) >= 0.0f ? feet : null;
        }
        return null;
    }
}
