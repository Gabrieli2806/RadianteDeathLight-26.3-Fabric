package com.g2806.radiantedeathlight;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class RadianteDeathLight implements ModInitializer {

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("deathlight")
                .then(Commands.literal("rays").executes(context -> {
                    boolean on = RayPreview.toggle();
                    context.getSource().sendSuccess(() -> Component.literal(on
                        ? "Death Light rays shown: yellow reaches the sun, red is shaded"
                        : "Death Light rays hidden"), false);
                    return on ? 1 : 0;
                }))));
        ServerTickEvents.END_LEVEL_TICK.register(RayPreview::tick);
    }
}
