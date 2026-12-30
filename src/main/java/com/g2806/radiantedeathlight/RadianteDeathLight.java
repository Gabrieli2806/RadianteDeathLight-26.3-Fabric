package com.g2806.radiantedeathlight;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RadianteDeathLight implements ModInitializer {

    public static final String MOD_ID = "radiantedeathlight";
    public static final Logger LOGGER = LoggerFactory.getLogger("RadianteDeathLight");
    private static final double STATUS_RANGE = 32.0;

    @Override
    public void onInitialize() {
        DeathLightSettings.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("deathlight")
                .then(Commands.literal("rays").executes(context -> {
                    boolean on = RayPreview.toggle();
                    context.getSource().sendSuccess(() -> Component.literal(on
                        ? "Death Light rays shown: yellow reaches the sun, red is shaded"
                        : "Death Light rays hidden"), false);
                    return on ? 1 : 0;
                }))
                .then(Commands.literal("status")
                    .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                    .executes(RadianteDeathLight::status))));
        ServerTickEvents.END_LEVEL_TICK.register(RayPreview::tick);
    }

    /**
     * {@code /deathlight status}: the sun, and for every mob near the source that burns in daylight whether the sun
     * reaches it, whether its block is in deep shade, whether it is burning and whether it is running for shade.
     * Also written to the log, for scripted tests.
     */
    private static int status(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 toSun = Sunlight.sunDirection(level);
        String sun = String.format("sun angle %.1f, direction %s", Sunlight.sunAngle(level),
            toSun == null ? "below burning height" : String.format("(%.2f, %.2f, %.2f)", toSun.x, toSun.y, toSun.z));
        report(source, sun);
        int count = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(source.getPosition(), source.getPosition())
            .inflate(STATUS_RANGE), mob -> mob.is(EntityTypeTags.BURN_IN_DAYLIGHT))) {
            Boolean deep = Shade.isShaded(level, mob.blockPosition(), mob.getBbHeight(), true);
            boolean fleeing = mob.getGoalSelector().getAvailableGoals().stream()
                .anyMatch(goal -> goal.isRunning() && goal.getGoal() instanceof FleeSunGoal);
            Vec3 headBlocker = toSun == null ? null
                : Sunlight.blocker(level, Sunlight.samplePoint(mob, Sunlight.SAMPLE_HEIGHTS[0]), toSun);
            String shadedBy = headBlocker == null ? "" : String.format(" (head shaded by %s at %.1f, %.1f, %.1f)",
                level.getBlockState(BlockPos.containing(headBlocker.add(toSun.scale(1.0e-3)))).getBlock()
                    .getName().getString(), headBlocker.x, headBlocker.y, headBlocker.z);
            report(source, String.format("%s #%d at (%.1f, %.1f, %.1f): %s%s, %s, %s%s",
                mob.getType().toShortString(), mob.getId(), mob.getX(), mob.getY(), mob.getZ(),
                Sunlight.reaches(mob) ? "LIT" : "shaded", shadedBy,
                deep == null ? "deep shade unknown" : deep ? "deep shade" : "not deep shade",
                mob.isOnFire() ? "BURNING" : "not burning",
                fleeing ? ", fleeing the sun" : ""));
            count++;
        }
        return count;
    }

    private static void report(CommandSourceStack source, String line) {
        source.sendSuccess(() -> Component.literal(line), false);
        LOGGER.info("[status] {}", line);
    }
}
