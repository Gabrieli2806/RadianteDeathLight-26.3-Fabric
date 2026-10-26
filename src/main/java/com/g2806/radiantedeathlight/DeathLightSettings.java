package com.g2806.radiantedeathlight;

import com.g2806.radiante.api.RadianteAddons;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The addon's switches, in Radiante's settings under Addons; Radiante stores their values. Read from the server
 * thread too, which Radiante's settings allow. Until {@link #register()} has run they read as their defaults.
 */
public final class DeathLightSettings {

    private static RadianteAddons.@Nullable Setting<Boolean> tracedSunBurning;
    private static RadianteAddons.@Nullable Setting<Boolean> tracedSunAi;
    private static RadianteAddons.@Nullable Setting<Boolean> zombiesSeekShade;
    private static RadianteAddons.@Nullable Setting<Boolean> showRays;

    private DeathLightSettings() {
    }

    static void register() {
        RadianteAddons.Addon addon = RadianteAddons.register(RadianteDeathLight.MOD_ID,
            Component.translatable("radiantedeathlight.name"));
        tracedSunBurning = toggle(addon, "traced_sun_burning", true);
        tracedSunAi = toggle(addon, "traced_sun_ai", true);
        zombiesSeekShade = toggle(addon, "zombies_seek_shade", true);
        showRays = toggle(addon, "show_rays", false);
    }

    private static RadianteAddons.Setting<Boolean> toggle(RadianteAddons.Addon addon, String key, boolean fallback) {
        String name = "radiantedeathlight.option." + key;
        return addon.toggle(key, Component.translatable(name), Component.translatable(name + ".tooltip"), fallback);
    }

    /** Undead burn only where the traced sun reaches them; off, Minecraft's straight-up sky test is back. */
    public static boolean tracedSunBurning() {
        return tracedSunBurning == null || tracedSunBurning.get();
    }

    /** Sun-avoiding AI (hiding places, paths kept in shade) uses the traced sun instead of the sky test. */
    public static boolean tracedSunAi() {
        return tracedSunAi == null || tracedSunAi.get();
    }

    /**
     * Zombies, zombie villagers and drowned hide from the sun as skeletons do. Vanilla zombies never do; with
     * shadows that move and protect, standing in the sun to burn looks like a bug.
     */
    public static boolean zombiesSeekShade() {
        return zombiesSeekShade == null || zombiesSeekShade.get();
    }

    /** The sunlight rays of nearby undead drawn as particles, as {@code /deathlight rays} does. */
    public static boolean showRays() {
        return showRays != null && showRays.get();
    }
}
