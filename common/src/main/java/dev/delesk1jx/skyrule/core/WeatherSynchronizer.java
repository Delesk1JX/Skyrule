package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.platform.Platform;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Applies dimension weather claims to the server levels and sends weather packets to players who
 * are not watching personal weather.
 */
final class WeatherSynchronizer {
    private static final float LEVEL_STEP = 0.01F;

    private final Map<ResourceLocation, ForcedState> forced = new HashMap<>();

    static ResourceKey<Level> dimensionKey(ResourceLocation id) {
        return ResourceKey.create(Registries.DIMENSION, id);
    }

    void tickDimensions(WeatherEngine engine, long now) {
        for (ServerLevel level : engine.server().getAllLevels()) {
            this.tickForcedDimension(engine, level, now);
        }
    }

    private void tickForcedDimension(WeatherEngine engine, ServerLevel level, long now) {
        ResourceLocation dimension = level.dimension().location();
        Claim winner = engine.claims().winner(Scope.DIMENSION, dimension, null, now);
        if (winner == null) {
            this.forced.remove(dimension);
            return;
        }

        ForcedState state = this.forced.get(dimension);
        if (state == null) {
            state = ForcedState.seed(level);
            this.forced.put(dimension, state);
        }

        WeatherType target = winner.weather;
        boolean targetRaining = target.raining();
        boolean targetThundering = target.thundering();

        Platform.get().applyWeather(level, targetRaining, targetThundering);

        float step = transitionStep(winner.transitionTicks);
        float oldRain = state.rainLevel;
        float oldThunder = state.thunderLevel;
        state.rainLevel = approach(state.rainLevel, targetRaining ? 1.0F : 0.0F, step);
        state.thunderLevel = approach(state.thunderLevel, targetThundering ? 1.0F : 0.0F, step);

        Platform.get().setRainLevel(level, oldRain, state.rainLevel);
        Platform.get().setThunderLevel(level, oldThunder, state.thunderLevel);

        boolean rainingChanged = state.raining != targetRaining;
        boolean rainChanged = oldRain != state.rainLevel;
        boolean thunderChanged = oldThunder != state.thunderLevel;
        if (!rainingChanged && !rainChanged && !thunderChanged) {
            return;
        }

        if (rainingChanged) {
            state.raining = targetRaining;
            this.sendToNonPersonal(engine, level, eventPacket(targetRaining, 0.0F), now);
        }
        if (rainingChanged || rainChanged) {
            this.sendToNonPersonal(engine, level,
                    new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel), now);
        }
        if (rainingChanged || thunderChanged) {
            this.sendToNonPersonal(engine, level,
                    new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel), now);
        }
    }

    void sendToNonPersonal(WeatherEngine engine, ServerLevel level, ClientboundGameEventPacket packet, long now) {
        for (ServerPlayer player : level.players()) {
            if (!engine.claims().hasPersonalClaims(player, now)) {
                player.connection.send(packet);
            }
        }
    }

    View normalView(WeatherEngine engine, ServerLevel level, ResourceLocation dimension) {
        ForcedState forcedState = this.forced.get(dimension);
        if (forcedState != null) {
            return new View(forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
        }
        return new View(Platform.get().isRaining(level), Platform.get().rainLevel(level), Platform.get().thunderLevel(level));
    }

    boolean hasForced(ResourceLocation dimension) {
        return this.forced.containsKey(dimension);
    }

    ForcedState forced(ResourceLocation dimension) {
        return this.forced.get(dimension);
    }

    static void sendFullView(ServerPlayer player, boolean raining, float rainLevel, float thunderLevel) {
        player.connection.send(eventPacket(raining, 0.0F));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rainLevel));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunderLevel));
    }

    static ClientboundGameEventPacket eventPacket(boolean raining, float param) {
        return new ClientboundGameEventPacket(raining ? ClientboundGameEventPacket.START_RAINING
                : ClientboundGameEventPacket.STOP_RAINING, param);
    }

    /** How much rain and thunder levels change per tick for a claim's transition time. */
    static float transitionStep(long transitionTicks) {
        if (transitionTicks <= 0L) {
            return LEVEL_STEP;
        }
        return Math.min(1.0F, 1.0F / (float) transitionTicks);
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

    static boolean isWeatherPacket(ClientboundGameEventPacket packet) {
        ClientboundGameEventPacket.Type type = packet.getEvent();
        return type == ClientboundGameEventPacket.START_RAINING
                || type == ClientboundGameEventPacket.STOP_RAINING
                || type == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE
                || type == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE;
    }

    /**
     * Called instead of the vanilla weather broadcast when Skyrule has something to say about the dimension.
     * Returns false to let vanilla send the packet normally.
     */
    boolean routeVanillaWeatherPacket(WeatherEngine engine, ServerLevel level, ClientboundGameEventPacket packet) {
        ResourceLocation dimension = level.dimension().location();
        ForcedState forcedState = this.forced.get(dimension);
        long now = engine.gameTime();
        if (forcedState != null) {
            for (ServerPlayer player : level.players()) {
                if (!engine.claims().hasPersonalClaims(player, now)) {
                    sendFullView(player, forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
                }
            }
            return true;
        }

        boolean anyPersonal = false;
        for (ServerPlayer player : level.players()) {
            if (engine.claims().hasPersonalClaims(player, now)) {
                anyPersonal = true;
                break;
            }
        }
        if (!anyPersonal) {
            return false;
        }
        for (ServerPlayer player : level.players()) {
            if (!engine.claims().hasPersonalClaims(player, now)) {
                player.connection.send(packet);
            }
        }
        return true;
    }

    record View(boolean raining, float rainLevel, float thunderLevel) {
    }

    static final class ForcedState {
        boolean raining;
        float rainLevel;
        float thunderLevel;

        static ForcedState seed(ServerLevel level) {
            ForcedState state = new ForcedState();
            state.raining = Platform.get().isRaining(level);
            state.rainLevel = Platform.get().rainLevel(level);
            state.thunderLevel = Platform.get().thunderLevel(level);
            return state;
        }
    }
}
