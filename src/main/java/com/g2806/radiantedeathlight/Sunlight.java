package com.g2806.radiantedeathlight;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Whether sunlight reaches a mob: rays from a few points on its body towards the sun Radiante draws and lights the
 * world with, stopped by the blocks that cast shadows in the ray tracer. Glass, ice and panes let it through.
 */
public final class Sunlight {

    /** Below this height the sun only grazes the horizon and lights nothing worth burning over. */
    private static final double MIN_SUN_HEIGHT = 0.05;
    /** No shadow caster is further away than the top of the world, but a nearly flat sun would trace for miles. */
    private static final double MAX_RAY_LENGTH = 512.0;
    /** Head, middle and feet: a mob half in shadow still burns where the light touches it. */
    static final double[] SAMPLE_HEIGHTS = {0.9, 0.5, 0.1};
    /**
     * Radiante is a client mod: on a dedicated server it is not loaded, and the sun follows Minecraft's own path,
     * which is also the path Radiante draws until a player leans or turns it in its settings.
     */
    private static final boolean RADIANTE = FabricLoader.getInstance().isModLoaded("radiante");

    private Sunlight() {
    }

    /** Whether the sun reaches any of the mob's sample points: the test that sets it on fire. */
    public static boolean reaches(Mob mob) {
        Vec3 toSun = sunDirection(mob.level());
        if (toSun == null) {
            return false;
        }
        for (double fraction : SAMPLE_HEIGHTS) {
            Vec3 from = samplePoint(mob, fraction);
            if (blocker(mob.level(), from, toSun) == null) {
                return true;
            }
        }
        return false;
    }

    /** Sun angle in degrees, Minecraft's {@code SUN_ANGLE}: 0 at noon, 90 at sunset, rising through the day. */
    static float sunAngle(Level level) {
        return level.environmentAttributes().getDimensionValue(EnvironmentAttributes.SUN_ANGLE);
    }

    /** Unit vector towards the sun, or null while it is too low to burn anything. */
    static @Nullable Vec3 sunDirection(Level level) {
        return sunDirection(sunAngle(level));
    }

    /** Unit vector towards the sun at a sun angle in degrees, or null while it is too low to burn anything. */
    static @Nullable Vec3 sunDirection(float sunAngleDegrees) {
        float radians = sunAngleDegrees * (float) (Math.PI / 180.0);
        Vec3 toSun = RADIANTE ? RadianteSun.direction(radians) : new Vec3(-Math.sin(radians), Math.cos(radians), 0.0);
        return toSun.y < MIN_SUN_HEIGHT ? null : toSun;
    }

    static Vec3 samplePoint(Mob mob, double fraction) {
        return mob.position().add(0.0, mob.getBbHeight() * fraction, 0.0);
    }

    /**
     * Where the ray towards the sun from {@code from} is stopped, or null when it reaches the sky. The ray goes one
     * chunk column at a time: a column whose blocks all lie below the ray is skipped without looking at a block, so
     * a low sun over open land costs little, and an unloaded column ends the ray as if it reached the sky, since
     * reading its blocks would load it, or generate it, on the server thread.
     */
    static @Nullable Vec3 blocker(Level level, Vec3 from, Vec3 toSun) {
        double length = Math.min(MAX_RAY_LENGTH, (level.getMaxY() + 1 - from.y) / toSun.y);
        if (length <= 0.0) {
            return null;
        }
        RayCast.count++;
        double t = 0.0;
        while (t < length) {
            Vec3 at = from.add(toSun.scale(t));
            int chunkX = SectionPos.blockToSectionCoord(at.x + Math.signum(toSun.x) * 1.0e-7);
            int chunkZ = SectionPos.blockToSectionCoord(at.z + Math.signum(toSun.z) * 1.0e-7);
            LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk == null) {
                return null;
            }
            double exit = Math.min(length, Math.min(
                exitDistance(from.x, toSun.x, chunkX), exitDistance(from.z, toSun.z, chunkZ)));
            // The sun is above the horizon, so the ray only climbs: once over the column's highest block it is over
            // every block of the column, and only the stretch below that has to be looked at.
            int highest = chunk.getHighestFilledSectionIndex();
            double top = highest < 0 ? chunk.getMinY()
                : SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(highest)) + SectionPos.SECTION_SIZE;
            double belowTop = Math.min(exit, (top - from.y) / toSun.y);
            if (belowTop > t) {
                Vec3 hit = traceColumn(level, chunk, from, toSun, length, t, belowTop);
                if (hit != null) {
                    return hit;
                }
            }
            // A ray starting on a column edge can find its exit where it is; a hair further on it is in the next.
            t = Math.max(exit, t + 1.0e-6);
        }
        return null;
    }

    /** Distance along the ray at which it leaves the chunk column {@code chunk} along one horizontal axis. */
    private static double exitDistance(double start, double direction, int chunk) {
        if (Math.abs(direction) < 1.0e-9) {
            return Double.POSITIVE_INFINITY;
        }
        double edge = SectionPos.sectionToBlockCoord(chunk) + (direction > 0.0 ? SectionPos.SECTION_SIZE : 0);
        return (edge - start) / direction;
    }

    private static @Nullable Vec3 traceColumn(Level level, LevelChunk chunk, Vec3 from, Vec3 toSun, double length,
        double start, double end) {
        BlockHitResult hit = BlockGetter.traverseBlocks(from.add(toSun.scale(start)), from.add(toSun.scale(end)), level,
            (BlockGetter getter, BlockPos pos) -> {
                // The stretch can start a hair outside the column; a block of the neighbouring column is read only
                // if that column is loaded, for the same reason the ray stops at unloaded ones.
                LevelChunk owner = SectionPos.blockToSectionCoord(pos.getX()) == chunk.getPos().x()
                    && SectionPos.blockToSectionCoord(pos.getZ()) == chunk.getPos().z() ? chunk
                    : level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                        SectionPos.blockToSectionCoord(pos.getZ()));
                if (owner == null) {
                    return null;
                }
                BlockState state = owner.getBlockState(pos);
                if (letsSunlightThrough(state)) {
                    return null;
                }
                VoxelShape shape = state.getShape(getter, pos);
                if (shape.isEmpty()) {
                    return null;
                }
                // VoxelShape.clip tests whether the ray starts inside the shape a thousandth of the way along the
                // segment it is given. Over the whole ray that is half a block ahead, which stepped over the thin
                // parts of slabs and stairs. A segment that ends just past this block keeps the test next to the
                // start.
                double reach = Math.min(length, Vec3.atCenterOf(pos).distanceTo(from) + 2.0);
                BlockHitResult blockHit = shape.clip(from, from.add(toSun.scale(reach)), pos);
                // A sample point already inside a block - a mob overlapping a stair step or a slab - is not shaded
                // by it; the block around its own body does not stand between it and the sun.
                return blockHit != null && !blockHit.isInside() ? blockHit : null;
            }, getter -> null);
        return hit == null ? null : hit.getLocation();
    }

    /**
     * Blocks the ray tracer renders as see-through: glass, stained and tinted glass, ice, panes, and blocks that are
     * not drawn at all. Everything else shades by its shape. Minecraft's own sky light test is no guide here: it
     * lets sky light down through every block that is not a full cube, stairs and slabs included.
     */
    private static boolean letsSunlightThrough(BlockState state) {
        return state.isAir()
            || state.getRenderShape() == RenderShape.INVISIBLE
            || state.getBlock() instanceof HalfTransparentBlock
            || state.getBlock() instanceof StainedGlassPaneBlock
            || state.is(Blocks.GLASS_PANE);
    }

    /** Rays cast, for the per-tick budget of the AI and for {@code /deathlight status}. */
    static final class RayCast {
        static long count;

        private RayCast() {
        }
    }
}
