package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class JsonRulesTest {
    private static final ResourceLocation RULE_ID = ResourceLocation.parse("test:storm");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void weatherRuleBecomesAnEventHandler() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": {"type": "advancement", "id": "minecraft:story/enter_the_nether"},
                  "conditions": {"dimension": "minecraft:overworld", "chance": 0.5},
                  "action": {"type": "weather", "weather": "thunder", "duration": "5m", "priority": 10}
                }
                """));

        assertEquals(1, result.rules().size());
        assertEquals(0, result.defaults().size());
        RegisteredRule rule = result.rules().get(0);
        assertEquals("test:storm", rule.source);
        assertEquals(GameEvent.Type.ADVANCEMENT, rule.trigger);
        assertEquals("minecraft:story/enter_the_nether", rule.filter);
        assertEquals(1, rule.conditions.dimensions.size());
        assertEquals(0.5, rule.conditions.chance);
        RuleAction action = rule.actions.get(0);
        assertEquals(RuleAction.Kind.WEATHER, action.kind);
        assertEquals(WeatherType.THUNDER, action.weather);
        assertEquals(Scope.DIMENSION, action.scope);
        assertEquals(6000L, action.durationTicks);
        assertEquals(10, action.priority);
    }

    @Test
    void weatherActionWithoutDurationLastsUntilReplaced() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "scope": "player"}}
                """));

        RuleAction action = result.rules().get(0).actions.get(0);
        assertEquals(-1L, action.durationTicks);
        assertEquals(Scope.PLAYER, action.scope);
        assertNull(action.dimension);
        assertNull(result.rules().get(0).filter);
    }

    @Test
    void weatherActionAcceptsForever() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "duration": "forever"}}
                """));

        assertEquals(-1L, result.rules().get(0).actions.get(0).durationTicks);
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void weatherActionStillRejectsBlankOrZeroDuration() {
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "duration": "0s"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "duration": ""}}
                """)));
    }

    @Test
    void loadRuleRegistersDefaults() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": "load",
                  "actions": [
                    {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"},
                    {"type": "default", "dimension": "minecraft:the_nether", "weather": "rain"}
                  ]
                }
                """));

        assertEquals(0, result.rules().size());
        assertEquals(2, result.defaults().size());
        assertEquals("test:storm#default1", result.defaults().get(0).source());
        assertEquals(WeatherType.CLEAR, result.defaults().get(0).weather());
        assertEquals("test:storm#default2", result.defaults().get(1).source());
        assertEquals(ResourceLocation.parse("minecraft:the_nether"), result.defaults().get(1).dimension());
    }

    @Test
    void tickRuleKeepsIntervalAndCooldown() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": {"type": "tick", "every": "10m"},
                  "conditions": {"dimension": "minecraft:overworld", "cooldown": "30s"},
                  "action": {"type": "weather", "weather": "rain"}
                }
                """));

        RegisteredRule rule = result.rules().get(0);
        assertEquals(GameEvent.Type.INTERVAL, rule.trigger);
        assertEquals(12000, rule.intervalTicks);
        assertEquals(600L, rule.cooldownTicks);
        assertNull(rule.filter);
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void tickRuleWarnsAboutPlayerOnlyConditions() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": {"type": "tick", "every": "30s"},
                  "conditions": {"biome": "minecraft:forest", "permission": 2, "tag": "storm"},
                  "action": {"type": "weather", "weather": "rain"}
                }
                """));

        assertEquals(1, result.rules().size());
        assertEquals(3, result.warnings().size());
        assertTrue(result.warnings().get(0).contains("conditions.biome"));
        assertTrue(result.warnings().get(1).contains("conditions.permission"));
        assertTrue(result.warnings().get(2).contains("conditions.tag"));
    }

    @Test
    void commandTriggerNeedsAnId() {
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "command", "action": {"type": "weather", "weather": "clear"}}
                """)));
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "command", "id": "blood_moon"},
                 "action": {"type": "cancel", "scope": "dimension"}}
                """));
        assertEquals("blood_moon", result.rules().get(0).filter);
        assertEquals(RuleAction.Kind.CANCEL, result.rules().get(0).actions.get(0).kind);
    }

    @Test
    void rejectsTyposAndNonsense() {
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "priorty": 5}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "snow"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "load", "conditions": {"chance": 0.5},
                 "action": {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "tick", "every": "5s"},
                 "action": {"type": "weather", "weather": "rain", "scope": "player"}}
                """)));
    }

    @Test
    void conditionsSupportTagsAndTimeWindows() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": "biome_change",
                  "conditions": {
                    "dimension": ["minecraft:overworld", "minecraft:the_nether"],
                    "biome": "#minecraft:is_forest",
                    "weather": ["clear", "rain"],
                    "time": {"min": 13000, "max": 23000},
                    "permission": 2,
                    "tag": "stormbringer"
                  },
                  "action": {"type": "message", "text": "The sky listens."}
                }
                """));

        Conditions conditions = result.rules().get(0).conditions;
        assertEquals(2, conditions.dimensions.size());
        assertEquals(ResourceLocation.parse("minecraft:is_forest"), conditions.biome);
        assertEquals(true, conditions.biomeTag);
        assertEquals(2, conditions.weather.size());
        assertEquals(13000, conditions.timeMin);
        assertEquals(23000, conditions.timeMax);
        assertEquals(2, conditions.permission);
        assertEquals("stormbringer", conditions.tag);
        assertNotNull(result.rules().get(0).actions.get(0).text);
    }
}
