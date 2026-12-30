package dev.delesk1jx.skyrule.forge;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.SkyruleCommands;
import dev.delesk1jx.skyrule.SkyruleReloadListener;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ForgeEvents {
    private ForgeEvents() {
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
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SkyruleReloadListener());
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        SkyruleCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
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
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.ADVANCEMENT, player,
                    event.getAdvancement().getId().toString(), ""));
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

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkyruleRuntime.dispatch(GameEvent.dimensionChange(player, event.getFrom().location(), event.getTo().location()));
        }
    }
}
