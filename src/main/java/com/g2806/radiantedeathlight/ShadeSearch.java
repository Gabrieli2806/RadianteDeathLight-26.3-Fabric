package com.g2806.radiantedeathlight;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where a mob in the sun goes to hide: the nearest place around it in deep shade of the traced sun that it can walk
 * to. Every column within {@link #RADIUS} blocks is looked at, nearest first, and every height in it where the mob
 * can stand, so the space under a roof is found as well as the roof's top, and a one-block patch of shade is found
 * as surely as a big one. Vanilla took any block with something above it, which under a low sun is no shade at all,
 * and skipped the long shadows of the evening, which are.
 *
 * <p>A search can take several ticks: it stops when the mob's share of rays for the tick is spent and goes on from
 * there the next time it is asked. Shade answers are cached, so searching again a little later costs few rays.
 */
public final class ShadeSearch {

    private static final int RADIUS = 12;
    /** Heights tried in a column, nearest the mob's own first. */
    private static final int[] HEIGHTS = {0, -1, 1, -2, 2, -3, 3};
    /** Rays one search may cast in a tick, so that several mobs searching at once all get on. */
    private static final int RAYS_PER_STEP = 150;
    /** Shaded places a search checks a path to before it gives up: each check is a pathfinder run. */
    private static final int MAX_PATH_CHECKS = 4;
    /** A place another mob is heading for stays taken this long, about the time it needs to get there. */
    private static final int CLAIM_TICKS = 200;
    /** Horizontal offsets of the columns within the radius, nearest first. */
    private static final int[][] COLUMNS = columns();

    /** Per level, the places mobs are heading for: block position to the mob and until when. */
    /**
     * Set while a mob that found shade starts walking there: its path is not cut short where it crosses the sun (see
     * GroundPathNavigationMixin), since a mob in shallow shade has to cross some to reach deep shade. Only the server
     * thread sets and reads it.
     */
    public static boolean pathingToShade;

    private static final Map<Level, Long2ObjectOpenHashMap<Claim>> CLAIMS = new WeakHashMap<>();

    private record Claim(int mobId, long until) {
    }

    private ShadeSearch() {
    }

    /** One mob's search, kept between ticks while it runs out of rays. */
    public static final class Search {
        private @Nullable BlockPos origin;
        private int column;
        private int pathChecks;
        private @Nullable Path path;

        /** The path found to the hiding place, taken by the caller; null once taken or when none was found. */
        public @Nullable Path takePath() {
            Path taken = path;
            path = null;
            return taken;
        }

        void restart(BlockPos from) {
            origin = from;
            column = 0;
            pathChecks = 0;
            path = null;
        }
    }

    /** How a search step ended. */
    public enum Outcome {
        FOUND, SEARCHING, NONE
    }

    public record Result(Outcome outcome, @Nullable Vec3 pos) {
        static final Result SEARCHING = new Result(Outcome.SEARCHING, null);
        static final Result NONE = new Result(Outcome.NONE, null);
    }

    /**
     * Goes on with the mob's search for deep shade. FOUND comes with the place, and the path to it is left in the
     * search; SEARCHING means the rays for this tick ran out and the search goes on from here next time; NONE means
     * every place within reach was looked at and none is in deep shade and reachable.
     */
    public static Result step(PathfinderMob mob, Search search) {
        Level level = mob.level();
        BlockPos origin = mob.blockPosition();
        if (!origin.equals(search.origin) || search.column >= COLUMNS.length) {
            search.restart(origin);
        }
        long raysAtStart = Sunlight.RayCast.count;
        long now = level.getGameTime();
        Long2ObjectOpenHashMap<Claim> claims = CLAIMS.computeIfAbsent(level, ignored -> new Long2ObjectOpenHashMap<>());
        claims.values().removeIf(claim -> claim.until() <= now);
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos();
        for (; search.column < COLUMNS.length; search.column++) {
            int[] offset = COLUMNS[search.column];
            for (int dy : HEIGHTS) {
                feet.set(origin.getX() + offset[0], origin.getY() + dy, origin.getZ() + offset[1]);
                if (!standable(mob, level, feet)) {
                    continue;
                }
                if (Sunlight.RayCast.count - raysAtStart >= RAYS_PER_STEP) {
                    return Result.SEARCHING;
                }
                Boolean shaded = Shade.isShaded(level, feet, mob.getBbHeight(), true);
                if (shaded == null) {
                    return Result.SEARCHING;
                }
                Claim claim = claims.get(feet.asLong());
                if (!shaded || claim != null && claim.mobId() != mob.getId() || occupied(mob, level, feet)) {
                    continue;
                }
                // Shade behind a wall or inside a closed house is no use to a mob that cannot get there; the path
                // has to end on the place itself, not next to it, since next to a small patch of shade is the sun.
                Path path = mob.getNavigation().createPath(feet.immutable(), 0);
                if (path != null && path.canReach()) {
                    search.path = path;
                    search.column = COLUMNS.length;
                    claims.put(feet.asLong(), new Claim(mob.getId(), now + CLAIM_TICKS));
                    return new Result(Outcome.FOUND, Vec3.atBottomCenterOf(feet));
                }
                if (++search.pathChecks >= MAX_PATH_CHECKS) {
                    search.column = COLUMNS.length;
                    return Result.NONE;
                }
            }
        }
        return Result.NONE;
    }

    /** Whether the mob can stand with its feet in this block: firm ground below, room for its body, safe to walk. */
    private static boolean standable(PathfinderMob mob, Level level, BlockPos feet) {
        if (!level.isLoaded(feet)) {
            return false;
        }
        BlockPos ground = feet.below();
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)
            || !level.noCollision(mob, mob.getDimensions(mob.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(feet)))) {
            return false;
        }
        PathType type = WalkNodeEvaluator.getPathTypeStatic(mob, feet);
        return mob.getPathfindingMalus(type) >= 0.0f;
    }

    /** Another mob that hides from the sun already stands there: two cannot share a one-block patch of shade. */
    private static boolean occupied(Mob mob, Level level, BlockPos feet) {
        return !level.getEntitiesOfClass(Mob.class, new AABB(feet),
            other -> other != mob && other.is(EntityTypeTags.BURN_IN_DAYLIGHT)).isEmpty();
    }

    private static int[][] columns() {
        List<int[]> columns = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                if (dx * dx + dz * dz <= RADIUS * RADIUS) {
                    columns.add(new int[] {dx, dz});
                }
            }
        }
        columns.sort(Comparator.comparingInt(offset -> offset[0] * offset[0] + offset[1] * offset[1]));
        return columns.toArray(int[][]::new);
    }
}
