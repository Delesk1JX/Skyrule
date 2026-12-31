package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class CooldownStorageTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");

    @Test
    void cooldownMapRoundTripsThroughNbt() {
        Map<String, Map<String, Long>> saved = new LinkedHashMap<>();
        Map<String, Long> ruleEntries = new LinkedHashMap<>();
        ruleEntries.put("", 100L);
        ruleEntries.put("minecraft:overworld", 200L);
        saved.put("rule:storm", ruleEntries);
        saved.put("script:storm.js#1", Map.of("player-uuid", 300L));

        CompoundTag tag = ClaimStorage.writeCooldowns(new CompoundTag(), saved);
        Map<String, Map<String, Long>> loaded = ClaimStorage.readCooldowns(tag);

        assertEquals(saved, loaded);
    }

    @Test
    void savedCooldownsRestoreAndExpireByGameTime() {
        GameEvent event = new GameEvent(GameEvent.Type.DEATH, null, OVERWORLD, "", "", "", "");
        RegisteredRule rule = new RegisteredRule("rule:storm", GameEvent.Type.DEATH, null, 0, Conditions.NONE,
                100L, CooldownScope.GLOBAL, (fired, registered) -> {
                }, null);
        rule.restoreCooldowns(Map.of("", 1000L));

        assertFalse(rule.cooldownElapsed(1050L, event));
        assertTrue(rule.cooldownElapsed(1100L, event));
        assertEquals(Map.of("", 1000L), rule.cooldownSnapshot());

        rule.markFired(1200L, event);
        assertEquals(1200L, rule.cooldownSnapshot().get(""));
        assertFalse(rule.cooldownElapsed(1250L, event));
        assertTrue(rule.cooldownElapsed(1300L, event));
    }

    @Test
    void dimensionCooldownsUseDimensionKeys() {
        GameEvent event = new GameEvent(GameEvent.Type.SUNSET, null, OVERWORLD, "", "", "", "");
        RegisteredRule rule = new RegisteredRule("rule:dusk", GameEvent.Type.SUNSET, null, 0, Conditions.NONE,
                200L, CooldownScope.DIMENSION, (fired, registered) -> {
                }, null);
        rule.restoreCooldowns(Map.of("minecraft:overworld", 5000L));

        assertFalse(rule.cooldownElapsed(5100L, event));
        assertTrue(rule.cooldownElapsed(5200L, event));
    }
}
