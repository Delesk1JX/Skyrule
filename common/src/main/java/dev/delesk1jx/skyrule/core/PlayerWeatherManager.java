package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.platform.Platform;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tracks what each player currently sees, sends personal weather to their client and restores the
 * normal dimension view when a personal claim ends or is turned off.
 */
final class PlayerWeatherManager {
    private final Map<UUID, PersonalState> personal = new HashMap<>();
    private final Map<UUID, ResourceLocation> knownDimensions = new HashMap<>();
    private final Set<UUID> resyncRequests = new HashSet<>();
    private final WeatherSynchronizer synchronizer;

    PlayerWeatherManager(WeatherSynchronizer synchronizer) {
        this.synchronizer = synchronizer;
    }

    void requestResync(ServerPlayer player) {
        this.resyncRequests.add(player.getUUID());
    }

    void tickPlayers(WeatherEngine engine, long now) {
        for (ServerPlayer player : engine.server().getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            ServerLevel level = player.serverLevel();
            ResourceLocation dimension = level.dimension().location();
            Claim personalWinner = Platform.get().personalWeather()
                    ? engine.claims().winner(Scope.PLAYER, null, uuid, now) : null;
            PersonalState state = this.personal.get(uuid);
            boolean resync = this.resyncRequests.remove(uuid);
            ResourceLocation previousDimension = this.knownDimensions.get(uuid);
            boolean entered = previousDimension == null || !previousDimension.equals(dimension);

            if (personalWinner != null) {
                if (state == null || resync || entered) {
                    state = PersonalState.seed(this.synchronizer.normalView(engine, level, dimension));
                    this.personal.put(uuid, state);
                    WeatherType target = personalWinner.weather;
                    state.raining = target.raining();
                    WeatherSynchronizer.sendFullView(player, target.raining(), state.rainLevel, state.thunderLevel);
                }
                this.syncPersonal(player, state, personalWinner);
            } else {
                boolean hadPersonal = state != null;
                if (hadPersonal) {
                    this.syncNormalView(engine, player, state, dimension);
                    this.personal.remove(uuid);
                }
                WeatherSynchronizer.ForcedState forcedState = this.synchronizer.forced(dimension);
                if (!hadPersonal && forcedState != null && (entered || resync)) {
                    WeatherSynchronizer.sendFullView(player, forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
                }
            }
            this.knownDimensions.put(uuid, dimension);
        }

        this.personal.keySet().removeIf(uuid -> engine.server().getPlayerList().getPlayer(uuid) == null);
        this.knownDimensions.keySet().removeIf(uuid -> engine.server().getPlayerList().getPlayer(uuid) == null);
        this.resyncRequests.removeIf(uuid -> engine.server().getPlayerList().getPlayer(uuid) == null);
    }

    private void syncPersonal(ServerPlayer player, PersonalState state, Claim winner) {
        WeatherType target = winner.weather;
        boolean targetRaining = target.raining();
        boolean targetThundering = target.thundering();
        boolean rainingChanged = state.raining != targetRaining;
        float step = WeatherSynchronizer.transitionStep(winner.transitionTicks);

        float oldRain = state.rainLevel;
        float oldThunder = state.thunderLevel;
        state.rainLevel = approach(state.rainLevel, targetRaining ? 1.0F : 0.0F, step);
        state.thunderLevel = approach(state.thunderLevel, targetThundering ? 1.0F : 0.0F, step);

        if (rainingChanged) {
            state.raining = targetRaining;
            player.connection.send(WeatherSynchronizer.eventPacket(targetRaining, 0.0F));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel));
            return;
        }
        if (oldRain != state.rainLevel) {
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel));
        }
        if (oldThunder != state.thunderLevel) {
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel));
        }
    }

    private void syncNormalView(WeatherEngine engine, ServerPlayer player, PersonalState previous, ResourceLocation dimension) {
        WeatherSynchronizer.View view = this.synchronizer.normalView(engine, player.serverLevel(), dimension);
        if (previous.raining != view.raining()) {
            player.connection.send(WeatherSynchronizer.eventPacket(view.raining(), 0.0F));
        }
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, view.rainLevel()));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, view.thunderLevel()));
    }

    private static float approach(float value, float target, float step) {
        if (value < target) {
            return Math.min(target, value + step);
        }
        if (value > target) {
            return Math.max(target, value - step);
        }
        return value;
    }

    static final class PersonalState {
        boolean raining;
        float rainLevel;
        float thunderLevel;

        static PersonalState seed(WeatherSynchronizer.View view) {
            PersonalState state = new PersonalState();
            state.raining = view.raining();
            state.rainLevel = view.rainLevel();
            state.thunderLevel = view.thunderLevel();
            return state;
        }
    }
}
