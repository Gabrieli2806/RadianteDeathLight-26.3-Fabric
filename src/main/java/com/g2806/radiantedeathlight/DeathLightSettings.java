package com.g2806.radiantedeathlight;

/**
 * The addon's switches, with their defaults. There is no config file or screen on purpose: these are meant to be
 * registered with Radiante's addon settings once it has them, which will store the values.
 */
public final class DeathLightSettings {

    /** Undead burn only where the traced sun reaches them; off, Minecraft's straight-up sky test is back. */
    public static boolean tracedSunBurning = true;
    /** Sun-avoiding AI (hiding places, paths kept in shade) uses the traced sun instead of the sky test. */
    public static boolean tracedSunAi = true;
    /**
     * Zombies, zombie villagers and drowned hide from the sun as skeletons do. Vanilla zombies never do; with
     * shadows that move and protect, standing in the sun to burn looks like a bug.
     */
    public static boolean zombiesSeekShade = true;

    private DeathLightSettings() {
    }
}
