package dev.delesk1jx.skyrule.core;

import java.util.Locale;

/** Which fired rules remember a cooldown separately. */
public enum CooldownScope {
    GLOBAL,
    PLAYER,
    DIMENSION;

    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public static CooldownScope parse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "global" -> GLOBAL;
            case "player" -> PLAYER;
            case "dimension", "world" -> DIMENSION;
            default -> null;
        };
    }
}
