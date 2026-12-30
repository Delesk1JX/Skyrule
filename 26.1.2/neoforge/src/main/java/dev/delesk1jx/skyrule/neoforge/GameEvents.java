package dev.delesk1jx.skyrule.neoforge;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.SkyruleCommands;
import dev.delesk1jx.skyrule.SkyruleReloadListener;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class GameEvents {
    private GameEvents() {
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        SkyruleRuntime.prepare(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        SkyruleRuntime.startEngine();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SkyruleRuntime.stop();
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(Skyrule.MOD_ID, "rules"), new SkyruleReloadListener());
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        SkyruleCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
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

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.ADVANCEMENT, player, event.getAdvancement().id().toString(), ""));
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.DEATH, player, "", event.getSource().getMsgId()));
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.RESPAWN, player, "", ""));
        }
    }

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.JOIN, player, "", ""));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSleep(CanPlayerSleepEvent event) {
        if (event.getProblem() == null) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.SLEEP, event.getEntity(), "", ""));
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.dimensionChange(player, event.getFrom().identifier(), event.getTo().identifier()));
        }
    }
}
