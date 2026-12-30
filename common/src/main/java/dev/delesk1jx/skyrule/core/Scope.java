package dev.delesk1jx.skyrule.core;

import java.util.Locale;

public enum Scope {
    DIMENSION,
    PLAYER;

    public static Scope parse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "dimension", "world" -> DIMENSION;
            case "player" -> PLAYER;
            default -> null;
        };
    }
}
