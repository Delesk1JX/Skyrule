package dev.delesk1jx.skyrule.core;

import org.jetbrains.annotations.Nullable;

/**
 * One step of the weather forecast. {@code time} is an absolute game time; the first entry is "now".
 * A {@code vanilla} entry means no Skyrule claim wins at that point and the vanilla weather cycle
 * takes over, so its actual weather cannot be predicted.
 */
public record ForecastEntry(long time, WeatherType weather, @Nullable String source, int priority,
                            boolean approximate, boolean vanilla) {
}
