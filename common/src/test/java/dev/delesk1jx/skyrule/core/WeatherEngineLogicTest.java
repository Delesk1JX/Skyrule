package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class WeatherEngineLogicTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation NETHER = ResourceLocation.parse("minecraft:the_nether");

    private static Claim claim(String source, Scope scope, ResourceLocation dimension, UUID player, WeatherType weather,
                               int priority, long expiresAt, long sequence, boolean declarative) {
        return new Claim(source, scope, dimension, player, weather, priority, expiresAt, sequence, declarative);
    }

    @Test
    void higherPriorityWins() {
        Claim low = claim("low", Scope.DIMENSION, OVERWORLD, null, WeatherType.CLEAR, 5, -1L, 1L, false);
        Claim high = claim("high", Scope.DIMENSION, OVERWORLD, null, WeatherType.THUNDER, 10, -1L, 2L, false);

        assertSame(high, WeatherEngine.selectWinner(List.of(low, high), Scope.DIMENSION, OVERWORLD, null, 100L));
    }

    @Test
    void newerSequenceBreaksPriorityTies() {
        Claim older = claim("older", Scope.DIMENSION, OVERWORLD, null, WeatherType.RAIN, 10, -1L, 1L, false);
        Claim newer = claim("newer", Scope.DIMENSION, OVERWORLD, null, WeatherType.THUNDER, 10, -1L, 2L, false);

        assertSame(newer, WeatherEngine.selectWinner(List.of(newer, older), Scope.DIMENSION, OVERWORLD, null, 100L));
    }

    @Test
    void expiredClaimsAreIgnored() {
        Claim expired = claim("expired", Scope.DIMENSION, OVERWORLD, null, WeatherType.THUNDER, 100, 50L, 3L, false);
        Claim active = claim("active", Scope.DIMENSION, OVERWORLD, null, WeatherType.RAIN, 1, 51L, 1L, false);

        assertSame(active, WeatherEngine.selectWinner(List.of(expired, active), Scope.DIMENSION, OVERWORLD, null, 50L));
        assertNull(WeatherEngine.selectWinner(List.of(expired), Scope.DIMENSION, OVERWORLD, null, 50L));
    }

    @Test
    void playerClaimsOnlyMatchTheirPlayer() {
        UUID alex = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID steve = UUID.fromString("00000000-0000-0000-0000-000000000002");
        Claim claim = claim("death", Scope.PLAYER, OVERWORLD, alex, WeatherType.RAIN, 10, -1L, 1L, false);

        assertSame(claim, WeatherEngine.selectWinner(List.of(claim), Scope.PLAYER, null, alex, 100L));
        assertNull(WeatherEngine.selectWinner(List.of(claim), Scope.PLAYER, null, steve, 100L));
        assertNull(WeatherEngine.selectWinner(List.of(claim), Scope.DIMENSION, OVERWORLD, null, 100L));
    }

    @Test
    void onlyClaimsWithTheSameSourceTargetAndKindAreReplaced() {
        Claim timed = claim("rule", Scope.DIMENSION, OVERWORLD, null, WeatherType.RAIN, 5, -1L, 1L, false);

        assertTrue(WeatherEngine.replacesExisting(timed, "rule", Scope.DIMENSION, OVERWORLD, null, false));
        assertFalse(WeatherEngine.replacesExisting(timed, "rule", Scope.DIMENSION, OVERWORLD, null, true));
        assertFalse(WeatherEngine.replacesExisting(timed, "other", Scope.DIMENSION, OVERWORLD, null, false));
        assertFalse(WeatherEngine.replacesExisting(timed, "rule", Scope.DIMENSION, NETHER, null, false));

        Claim defaultClaim = claim("script:weather.js#load", Scope.DIMENSION, OVERWORLD, null, WeatherType.CLEAR,
                Claim.DEFAULT_PRIORITY, -1L, 2L, true);
        Claim scriptClaim = claim("script:weather.js#load", Scope.DIMENSION, OVERWORLD, null, WeatherType.THUNDER,
                100, -1L, 3L, false);
        assertTrue(WeatherEngine.replacesExisting(defaultClaim, "script:weather.js#load", Scope.DIMENSION, OVERWORLD, null, true));
        assertFalse(WeatherEngine.replacesExisting(scriptClaim, "script:weather.js#load", Scope.DIMENSION, OVERWORLD, null, true));
    }
}
