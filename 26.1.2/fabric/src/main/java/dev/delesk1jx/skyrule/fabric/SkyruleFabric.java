package dev.delesk1jx.skyrule.fabric;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.SkyruleCommands;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;

public final class SkyruleFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricConfig.load();

        // SERVER_STARTING fires before the worlds are loaded on Fabric, so the engine starts on SERVER_STARTED.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SkyruleRuntime.prepare(server);
            SkyruleRuntime.startEngine();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SkyruleRuntime.stop());
        ServerTickEvents.END_SERVER_TICK.register(SkyruleFabric::onEndTick);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> SkyruleCommands.register(dispatcher));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new FabricReloadListener());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.JOIN, handler.player, "", "")));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.DEATH, player, "", source.getMsgId()));
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.RESPAWN, newPlayer, "", "")));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
                SkyruleRuntime.dispatch(GameEvent.dimensionChange(player, origin.dimension().identifier(), destination.dimension().identifier())));
    }

    private static void onEndTick(MinecraftServer server) {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            return;
        }
        try {
            engine.tick();
        } catch (RuntimeException exception) {
            Skyrule.LOGGER.error("[Skyrule] Weather tick failed", exception);
        }
    }
}
