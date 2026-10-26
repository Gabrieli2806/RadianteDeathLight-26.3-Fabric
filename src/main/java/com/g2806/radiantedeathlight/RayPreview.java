package com.g2806.radiantedeathlight;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /deathlight rays}: draws the sunlight rays of every mob that burns in daylight near a player. Yellow runs
 * towards the sun where it gets through; red runs up to the block that shades it.
 */
public final class RayPreview {

    private static final int INTERVAL_TICKS = 5;
    private static final double RANGE = 48.0;
    /** How much of a ray that reaches the sky is drawn. */
    private static final double LIT_LENGTH = 12.0;
    private static final double SPACING = 0.35;
    private static final DustParticleOptions LIT = new DustParticleOptions(0xFFE040, 0.6f);
    private static final DustParticleOptions SHADED = new DustParticleOptions(0xFF3030, 0.6f);

    private static boolean enabled;

    private RayPreview() {
    }

    public static boolean toggle() {
        enabled = !enabled;
        return enabled;
    }

    public static void tick(ServerLevel level) {
        if (!(enabled || DeathLightSettings.showRays()) || level.getGameTime() % INTERVAL_TICKS != 0) {
            return;
        }
        Vec3 toSun = Sunlight.sunDirection(level);
        if (toSun == null) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            AABB area = player.getBoundingBox().inflate(RANGE);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, area, mob -> mob.is(EntityTypeTags.BURN_IN_DAYLIGHT))) {
                for (double fraction : Sunlight.SAMPLE_HEIGHTS) {
                    Vec3 from = Sunlight.samplePoint(mob, fraction);
                    Vec3 blocker = Sunlight.blocker(level, from, toSun);
                    Vec3 end = blocker != null ? blocker : from.add(toSun.scale(LIT_LENGTH));
                    draw(level, player, from, end, blocker != null ? SHADED : LIT);
                }
            }
        }
    }

    private static void draw(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to, DustParticleOptions particle) {
        Vec3 step = to.subtract(from);
        int count = (int) Math.ceil(step.length() / SPACING);
        for (int i = 0; i <= count; i++) {
            Vec3 point = count == 0 ? from : from.add(step.scale(i / (double) count));
            level.sendParticles(player, particle, true, true, point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
