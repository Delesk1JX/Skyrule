package dev.delesk1jx.skyrule.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DurationParser {
    private static final Pattern PATTERN = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*(t|s|m|h|d)?$", Pattern.CASE_INSENSITIVE);
    private static final long MAX_TICKS = 20L * 60L * 60L * 24L * 365L;

    private DurationParser() {
    }

    /**
     * Parses a duration into game ticks. Plain numbers are seconds.
     * Returns -1 for an empty value, which means "until replaced".
     */
    public static long parseTicks(String text) {
        if (text == null || text.isBlank() || text.equalsIgnoreCase("forever") || text.equalsIgnoreCase("infinite")) {
            return -1L;
        }

        Matcher matcher = PATTERN.matcher(text.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("expected a duration like 30s, 5m, 2h or 1d");
        }

        double amount = Double.parseDouble(matcher.group(1));
        String unit = matcher.group(2);
        double ticksPerUnit = switch (unit == null ? "s" : unit.toLowerCase(Locale.ROOT)) {
            case "t" -> 1.0;
            case "s" -> 20.0;
            case "m" -> 20.0 * 60.0;
            case "h" -> 20.0 * 60.0 * 60.0;
            case "d" -> 20.0 * 60.0 * 60.0 * 24.0;
            default -> throw new IllegalArgumentException("unknown time unit: " + unit);
        };

        double ticks = amount * ticksPerUnit;
        if (ticks <= 0.0) {
            throw new IllegalArgumentException("duration must be greater than zero");
        }
        if (ticks > MAX_TICKS) {
            throw new IllegalArgumentException("duration is too long");
        }
        return Math.max(1L, Math.round(ticks));
    }

    public static String formatTicks(long ticks) {
        if (ticks < 0) {
            return "forever";
        }
        long seconds = Math.round(ticks / 20.0);
        if (seconds < 60) {
            return seconds + "s";
        }
        long minutes = seconds / 60;
        seconds %= 60;
        if (minutes < 60) {
            return seconds == 0 ? minutes + "m" : minutes + "m " + seconds + "s";
        }
        long hours = minutes / 60;
        minutes %= 60;
        if (hours < 24) {
            return minutes == 0 ? hours + "h" : hours + "h " + minutes + "m";
        }
        long days = hours / 24;
        hours %= 24;
        return hours == 0 ? days + "d" : days + "d " + hours + "h";
    }

    public static String formatRemaining(long expiresAt, long now) {
        if (expiresAt < 0) {
            return "forever";
        }
        return formatTicks(Math.max(0L, expiresAt - now));
    }
}
