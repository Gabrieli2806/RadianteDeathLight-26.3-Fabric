package com.g2806.radiantedeathlight;

import com.g2806.radiante.api.RadianteApi;
import net.minecraft.world.phys.Vec3;

/**
 * The only class that touches Radiante, loaded only when Radiante is: the sun Radiante draws follows the player's sun
 * path settings (lean and turn), so in singleplayer the integrated server burns by the sun the player sees.
 */
final class RadianteSun {

    private RadianteSun() {
    }

    static Vec3 direction(float sunAngleRadians) {
        return RadianteApi.sunDirection(sunAngleRadians);
    }
}
