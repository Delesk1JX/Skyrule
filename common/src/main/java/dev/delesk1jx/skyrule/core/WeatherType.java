package dev.delesk1jx.skyrule.core;

import java.util.Locale;

public enum WeatherType {
    CLEAR("clear", false, false),
    RAIN("rain", true, false),
    THUNDER("thunder", true, true);

    private final String id;
    private final boolean raining;
    private final boolean thundering;

    WeatherType(String id, boolean raining, boolean thundering) {
        this.id = id;
        this.raining = raining;
        this.thundering = thundering;
    }

    public String id() {
        return this.id;
    }

    public boolean raining() {
        return this.raining;
    }

    public boolean thundering() {
        return this.thundering;
    }

    public static WeatherType parse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "clear" -> CLEAR;
            case "rain" -> RAIN;
            case "thunder" -> THUNDER;
            default -> null;
        };
    }

    public static WeatherType of(boolean raining, boolean thundering) {
        if (!raining) {
            return CLEAR;
        }
        return thundering ? THUNDER : RAIN;
    }
}
