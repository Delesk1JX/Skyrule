package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DurationParserTest {
    @Test
    void parsesUnits() {
        assertEquals(20L, DurationParser.parseTicks("20t"));
        assertEquals(600L, DurationParser.parseTicks("30s"));
        assertEquals(6000L, DurationParser.parseTicks("5m"));
        assertEquals(72000L, DurationParser.parseTicks("1h"));
        assertEquals(1_728_000L, DurationParser.parseTicks("1d"));
        assertEquals(1800L, DurationParser.parseTicks("1.5m"));
        assertEquals(200L, DurationParser.parseTicks("10"));
        assertEquals(6000L, DurationParser.parseTicks(" 5 M "));
    }

    @Test
    void emptyAndInfiniteMeanForever() {
        assertEquals(-1L, DurationParser.parseTicks(null));
        assertEquals(-1L, DurationParser.parseTicks(""));
        assertEquals(-1L, DurationParser.parseTicks("forever"));
        assertEquals(-1L, DurationParser.parseTicks("infinite"));
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parseTicks("soon"));
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parseTicks("5w"));
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parseTicks("0s"));
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parseTicks("-5m"));
    }

    @Test
    void formatsForHumans() {
        assertEquals("30s", DurationParser.formatTicks(600));
        assertEquals("5m", DurationParser.formatTicks(6000));
        assertEquals("1m 1s", DurationParser.formatTicks(61 * 20));
        assertEquals("2h", DurationParser.formatTicks(7200 * 20));
        assertEquals("1d 2h", DurationParser.formatTicks((26 * 3600) * 20));
        assertEquals("forever", DurationParser.formatTicks(-1));
    }
}
