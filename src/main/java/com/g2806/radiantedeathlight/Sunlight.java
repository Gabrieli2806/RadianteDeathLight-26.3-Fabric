package com.g2806.radiantedeathlight;

import com.g2806.radiante.api.RadianteApi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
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

    private Sunlight() {
    }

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

    /** Unit vector towards the sun, or null while it is too low to burn anything. */
    static @Nullable Vec3 sunDirection(Level level) {
        float sunAngle = level.environmentAttributes().getDimensionValue(EnvironmentAttributes.SUN_ANGLE)
            * (float) (Math.PI / 180.0);
        Vec3 toSun = RadianteApi.sunDirection(sunAngle);
        return toSun.y < MIN_SUN_HEIGHT ? null : toSun;
    }

    static Vec3 samplePoint(Mob mob, double fraction) {
        return mob.position().add(0.0, mob.getBbHeight() * fraction, 0.0);
    }

    /** Where the ray towards the sun from {@code from} is stopped, or null when it reaches the sky. */
    static @Nullable Vec3 blocker(Level level, Vec3 from, Vec3 toSun) {
        double length = Math.min(MAX_RAY_LENGTH, (level.getMaxY() + 1 - from.y) / toSun.y);
        if (length <= 0.0) {
            return null;
        }
        Vec3 to = from.add(toSun.scale(length));
        BlockHitResult hit = BlockGetter.traverseBlocks(from, to, level, (BlockGetter getter, BlockPos pos) -> {
            BlockState state = getter.getBlockState(pos);
            if (letsSunlightThrough(state)) {
                return null;
            }
            VoxelShape shape = state.getShape(getter, pos);
            if (shape.isEmpty()) {
                return null;
            }
            // VoxelShape.clip tests whether the ray starts inside the shape a thousandth of the way along the
            // segment it is given. Over the whole ray that is half a block ahead, which stepped over the thin
            // parts of slabs and stairs. A segment that ends just past this block keeps the test next to the start.
            double reach = Math.min(length, Vec3.atCenterOf(pos).distanceTo(from) + 2.0);
            BlockHitResult blockHit = shape.clip(from, from.add(toSun.scale(reach)), pos);
            // A sample point already inside a block - a mob overlapping a stair step or a slab - is not shaded by
            // it; the block around its own body does not stand between it and the sun.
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
}
