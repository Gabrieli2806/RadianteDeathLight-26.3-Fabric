package com.g2806.radiantedeathlight;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Shade at a block for the AI: whether a mob standing there would be out of the sun. Unlike {@link Sunlight#reaches},
 * which is exact for the mob where it stands, these answers are per block and cached for a while, since paths and
 * hiding places ask about many blocks and the sun moves slowly. They are also rationed: a level casts at most
 * {@link #RAYS_PER_TICK} rays a tick for them, and a question asked past that is answered with null, "ask again".
 */
public final class Shade {

    /**
     * How long an answer is kept. The sun turns about a degree in this time, which moves the edge of a shadow cast
     * by a wall ten blocks high by a fifth of a block at noon (more at sunset, when deep shade also looks ahead).
     */
    private static final int CACHE_TICKS = 60;
    private static final int MAX_CACHED = 32768;
    /** The sun may turn this many degrees before every answer is dropped, about what it turns in a normal cache life. */
    private static final float MAX_ANGLE_CHANGE = 1.0f;
    private static final int RAYS_PER_TICK = 400;
    /**
     * Deep shade must also hold for the sun this many degrees on, about a third of a day-hour: a mob that hides
     * there is not uncovered by the shadow moving as soon as it arrives.
     */
    private static final float LOOK_AHEAD_DEGREES = 4.0f;
    /**
     * Deep shade must cover the corners of a block this far from its centre: the half width of a zombie or a
     * skeleton, since a mob hiding there is walked to the middle of the block. A wider margin turned down the shade
     * right under a one-block roof as soon as the sun was three degrees from straight up, around noon.
     */
    private static final double CORNER = 0.3;
    private static final double[][] CORNERS = {{CORNER, CORNER}, {CORNER, -CORNER}, {-CORNER, CORNER}, {-CORNER, -CORNER}};

    private static final Map<Level, State> STATES = new WeakHashMap<>();

    private Shade() {
    }

    /**
     * Whether a mob of the given height standing on {@code feet} (the block its feet are in) is shaded: the sun
     * reaches none of the points of its middle column. Deep shade also covers the block's corners and holds for the
     * sun a little later, the margin that keeps mobs from stopping on the edge of a shadow and catching fire as it
     * moves. Null when the level has run out of rays for this tick.
     */
    public static @Nullable Boolean isShaded(Level level, BlockPos feet, double height, boolean deep) {
        Vec3 toSun = Sunlight.sunDirection(level);
        if (toSun == null) {
            return true;
        }
        State state = STATES.computeIfAbsent(level, ignored -> new State());
        long now = level.getGameTime();
        if (state.tick != now) {
            state.tick = now;
            state.raysAtTickStart = Sunlight.RayCast.count;
            // The answers hold for the sun they were traced with. /time set, a bed or a mod moving the clock turns
            // the sun at once, and noon's shade under a small roof would be kept into the evening.
            float angle = Sunlight.sunAngle(level);
            if (now - state.cleared > CACHE_TICKS * 4 || state.size() > MAX_CACHED
                || Math.abs(Mth.wrapDegrees(angle - state.angle)) > MAX_ANGLE_CHANGE) {
                state.clear(now);
                state.angle = angle;
            }
        }
        Long2LongOpenHashMap cache = state.cache(height < 1.2, deep);
        long key = feet.asLong();
        long cached = cache.get(key);
        if (cached != 0 && now - (cached >> 1) < CACHE_TICKS) {
            return (cached & 1) != 0;
        }

        Vec3 base = Vec3.atBottomCenterOf(feet);
        Boolean shaded = trace(level, state, base, height, toSun, deep);
        if (shaded == null) {
            return null;
        }
        cache.put(key, (now << 1) | (shaded ? 1 : 0));
        return shaded;
    }

    private static @Nullable Boolean trace(Level level, State state, Vec3 base, double height, Vec3 toSun,
        boolean deep) {
        for (double fraction : Sunlight.SAMPLE_HEIGHTS) {
            Boolean blocked = blocked(level, state, base.add(0.0, height * fraction, 0.0), toSun);
            if (blocked == null || !blocked) {
                return blocked;
            }
        }
        if (!deep) {
            return true;
        }
        for (double[] corner : CORNERS) {
            Boolean blocked = blocked(level, state, base.add(corner[0], height * 0.5, corner[1]), toSun);
            if (blocked == null || !blocked) {
                return blocked;
            }
        }
        Vec3 later = Sunlight.sunDirection(Sunlight.sunAngle(level) + LOOK_AHEAD_DEGREES);
        if (later == null) {
            return true;
        }
        for (double fraction : Sunlight.SAMPLE_HEIGHTS) {
            Boolean blocked = blocked(level, state, base.add(0.0, height * fraction, 0.0), later);
            if (blocked == null || !blocked) {
                return blocked;
            }
        }
        return true;
    }

    private static @Nullable Boolean blocked(Level level, State state, Vec3 from, Vec3 toSun) {
        if (Sunlight.RayCast.count - state.raysAtTickStart >= RAYS_PER_TICK) {
            return null;
        }
        return Sunlight.blocker(level, from, toSun) != null;
    }

    /** Rays cast for the AI in this level so far this tick, for {@code /deathlight status}. */
    static long raysThisTick(Level level) {
        State state = STATES.get(level);
        return state == null || state.tick != level.getGameTime() ? 0 : Sunlight.RayCast.count - state.raysAtTickStart;
    }

    private static final class State {
        /** Per mob size (tall or short, a baby zombie) and depth, block position to (tick << 1 | shaded). */
        private final Long2LongOpenHashMap[] caches = {
            new Long2LongOpenHashMap(), new Long2LongOpenHashMap(), new Long2LongOpenHashMap(), new Long2LongOpenHashMap()};
        private long tick = Long.MIN_VALUE;
        private long raysAtTickStart;
        private long cleared;
        private float angle;

        Long2LongOpenHashMap cache(boolean small, boolean deep) {
            return caches[(small ? 2 : 0) + (deep ? 1 : 0)];
        }

        int size() {
            int size = 0;
            for (Long2LongOpenHashMap cache : caches) {
                size += cache.size();
            }
            return size;
        }

        void clear(long now) {
            for (Long2LongOpenHashMap cache : caches) {
                cache.clear();
                cache.trim();
            }
            cleared = now;
        }
    }
}
