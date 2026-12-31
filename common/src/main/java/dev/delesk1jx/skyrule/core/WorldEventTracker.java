package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.platform.Platform;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Produces the time- and weather-driven triggers: sunrise, sunset, full moon, weather_start and
 * weather_end. These need no loader hooks because the engine sees every server tick.
 */
final class WorldEventTracker {
    private static final int WEATHER_EVENT_LIMIT = 6;
    private static final long WEATHER_QUIET_TICKS = 400L;
    private static final long WEATHER_PAUSE_TICKS = 200L;

    private final MinecraftServer server;
    private long lastDayTime = Long.MIN_VALUE;
    private final Map<ResourceLocation, WeatherType> lastWeather = new HashMap<>();
    private final Map<ResourceLocation, long[]> weatherBudget = new HashMap<>();

    WorldEventTracker(MinecraftServer server) {
        this.server = server;
    }

    void tick(WeatherEngine engine, long now) {
        this.tickTimeEvents(engine);
        this.tickWeatherEvents(engine, now);
    }

    private void tickTimeEvents(WeatherEngine engine) {
        long dayTime = this.server.overworld().getDayTime();
        if (this.lastDayTime != Long.MIN_VALUE && dayTime > this.lastDayTime) {
            long previousDay = Math.floorDiv(this.lastDayTime, 24000L);
            long day = Math.floorDiv(dayTime, 24000L);
            int previousTime = (int) Math.floorMod(this.lastDayTime, 24000L);
            int time = (int) Math.floorMod(dayTime, 24000L);
            if (day > previousDay) {
                engine.dispatch(GameEvent.world(GameEvent.Type.SUNRISE, WeatherEngine.OVERWORLD, "", ""));
            } else {
                if (previousTime < 12000 && time >= 12000) {
                    engine.dispatch(GameEvent.world(GameEvent.Type.SUNSET, WeatherEngine.OVERWORLD, "", ""));
                }
                if (previousTime < 13000 && time >= 13000 && Math.floorMod(day, 8L) == 0L) {
                    engine.dispatch(GameEvent.world(GameEvent.Type.FULL_MOON, WeatherEngine.OVERWORLD, "", ""));
                }
            }
        }
        this.lastDayTime = dayTime;
    }

    private void tickWeatherEvents(WeatherEngine engine, long now) {
        Map<ResourceLocation, ServerLevel> levels = new HashMap<>();
        if (Platform.get().globalWeather()) {
            levels.put(WeatherEngine.OVERWORLD, this.server.overworld());
        } else {
            for (ServerLevel level : this.server.getAllLevels()) {
                if (!level.dimensionType().hasSkyLight()) {
                    continue;
                }
                ResourceLocation dimension = level.dimension().location();
                levels.put(Platform.get().weatherKey(dimension), level);
            }
        }
        for (ResourceLocation key : levels.keySet()) {
            WeatherType current = engine.currentWeather(key);
            WeatherType previous = this.lastWeather.put(key, current);
            if (previous == null || previous == current) {
                continue;
            }
            if (!this.allowWeatherEvent(key, now)) {
                continue;
            }
            if (previous == WeatherType.CLEAR) {
                engine.dispatch(GameEvent.weatherChange(GameEvent.Type.WEATHER_START, key, current));
            } else if (current == WeatherType.CLEAR) {
                engine.dispatch(GameEvent.weatherChange(GameEvent.Type.WEATHER_END, key, previous));
            } else {
                engine.dispatch(GameEvent.weatherChange(GameEvent.Type.WEATHER_END, key, previous));
                engine.dispatch(GameEvent.weatherChange(GameEvent.Type.WEATHER_START, key, current));
            }
        }
    }

    /** Stops a weather_start/weather_end rule that flips the weather back and forth from looping forever. */
    private boolean allowWeatherEvent(ResourceLocation key, long now) {
        long[] budget = this.weatherBudget.computeIfAbsent(key, ignored -> new long[]{now, 0L, 0L});
        if (now < budget[2]) {
            return false;
        }
        if (now - budget[0] > WEATHER_QUIET_TICKS) {
            budget[1] = 0L;
        }
        budget[0] = now;
        budget[1]++;
        if (budget[1] > WEATHER_EVENT_LIMIT) {
            budget[2] = now + WEATHER_PAUSE_TICKS;
            budget[1] = 0L;
            Skyrule.LOGGER.warn("[Skyrule] Weather in {} keeps changing; pausing weather_start and weather_end events for 10 seconds", key);
            return false;
        }
        return true;
    }
}
