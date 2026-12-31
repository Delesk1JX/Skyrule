package dev.delesk1jx.skyrule.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void newTriggersAcceptOptionalFilters() {
        assertEquals("minecraft:wither", JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "boss_spawn", "id": "minecraft:wither"},
                 "action": {"type": "message", "text": "A boss is here."}}
                """)).rules().get(0).filter);
        assertEquals("rain", JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "weather_start", "id": "rain"},
                 "action": {"type": "message", "text": "Rain."}}
                """)).rules().get(0).filter);
        assertEquals("Steve", JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "player_kill", "id": "Steve"},
                 "action": {"type": "message", "text": "Duel."}}
                """)).rules().get(0).filter);
        assertEquals("minecraft:oak_log", JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "block_break", "id": "minecraft:oak_log"},
                 "action": {"type": "cancel", "scope": "dimension"}}
                """)).rules().get(0).filter);
        assertNull(JsonRules.parse(RULE_ID, json("""
                {"trigger": "server_start", "action": {"type": "weather", "weather": "clear"}}
                """)).rules().get(0).filter);
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "weather_start", "id": "clear"},
                 "action": {"type": "message", "text": "x"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": {"type": "block_break", "id": "not a block"},
                 "action": {"type": "message", "text": "x"}}
                """)));
    }

    @Test
    void playerlessTriggersWarnAboutPlayerConditionsAndRejectPlayerActions() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": {"type": "tick", "every": "30s"},
                  "conditions": {
                    "biome": "minecraft:forest",
                    "permission": 2,
                    "tag": "storm",
                    "region": {"center": [0, 64, 0], "radius": 100}
                  },
                  "action": {"type": "weather", "weather": "rain"}
                }
                """));
        assertEquals(4, result.warnings().size());
        assertTrue(result.warnings().get(3).contains("conditions.region"));
        JsonRules.Result sunrise = JsonRules.parse(RULE_ID, json("""
                {"trigger": "sunrise", "conditions": {"biome": "minecraft:forest"},
                 "action": {"type": "weather", "weather": "clear"}}
                """));
        assertEquals(1, sunrise.warnings().size());
        assertTrue(sunrise.warnings().get(0).contains("sunrise"));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "sunrise", "action": {"type": "weather", "weather": "rain", "scope": "player"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "server_start", "action": {"type": "sequence", "scope": "player",
                 "steps": [{"weather": "rain"}]}}
                """)));
    }

    @Test
    void regionConditionParsesAndValidates() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"trigger": "join",
                 "conditions": {"region": {"center": [10.5, 64, -20], "radius": 150}},
                 "action": {"type": "weather", "weather": "rain", "scope": "player"}}
                """));
        Region region = result.rules().get(0).conditions.region;
        assertNotNull(region);
        assertEquals(10.5, region.x());
        assertEquals(64.0, region.y());
        assertEquals(-20.0, region.z());
        assertEquals(150.0, region.radius());
        assertTrue(result.rules().get(0).conditions.needsPlayer());
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "join", "conditions": {"region": {"center": [0, 64, 0], "radius": 0}},
                 "action": {"type": "message", "text": "x"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "join", "conditions": {"region": {"center": [0, 64], "radius": 10}},
                 "action": {"type": "message", "text": "x"}}
                """)));
    }

    @Test
    void cooldownScopeParses() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death",
                 "conditions": {"cooldown": "10m", "cooldown_scope": "player"},
                 "action": {"type": "weather", "weather": "rain", "scope": "player"}}
                """));
        RegisteredRule rule = result.rules().get(0);
        assertEquals(12000L, rule.cooldownTicks);
        assertEquals(CooldownScope.PLAYER, rule.cooldownScope);
        assertEquals(CooldownScope.GLOBAL, JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "conditions": {"cooldown": "10m"},
                 "action": {"type": "message", "text": "x"}}
                """)).rules().get(0).cooldownScope);
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "conditions": {"cooldown_scope": "player"},
                 "action": {"type": "message", "text": "x"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "conditions": {"cooldown": "1m", "cooldown_scope": "world_clock"},
                 "action": {"type": "message", "text": "x"}}
                """)));
    }

    @Test
    void sequenceActionParsesSteps() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {
                  "trigger": {"type": "command", "id": "storm_front"},
                  "action": {
                    "type": "sequence",
                    "priority": 20,
                    "loop": true,
                    "random": true,
                    "steps": [
                      {"weather": "rain", "duration": "30s"},
                      {"weather": "thunder", "duration": "2m"},
                      {"weather": "clear"}
                    ]
                  }
                }
                """));
        RuleAction action = result.rules().get(0).actions.get(0);
        assertEquals(RuleAction.Kind.SEQUENCE, action.kind);
        assertEquals(20, action.priority);
        assertTrue(action.loop);
        assertTrue(action.random);
        assertEquals(3, action.steps.size());
        assertEquals(600L, action.steps.get(0).durationTicks());
        assertEquals(2400L, action.steps.get(1).durationTicks());
        assertEquals(WeatherType.CLEAR, action.steps.get(2).weather());
        assertEquals(-1L, action.steps.get(2).durationTicks());
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "sequence", "steps": []}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "sequence", "steps": [{"weather": "rain", "duration": "0s"}]}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "sequence", "steps": [{"weather": "rain", "extra": true}]}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "sequence", "scope": "player", "dimension": "minecraft:the_nether",
                 "steps": [{"weather": "rain"}]}}
                """)));
    }

    @Test
    void weatherActionAcceptsIdAndSchemaField() {
        JsonRules.Result result = JsonRules.parse(RULE_ID, json("""
                {"$schema": "https://example.invalid/schema.json",
                 "trigger": "death",
                 "action": {"type": "weather", "weather": "rain", "duration": "5m", "id": "summer_rain"}}
                """));
        assertEquals("summer_rain", result.rules().get(0).actions.get(0).id);
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "id": "  "}}
                """)));
    }

    @Test
    void weatherActionAcceptsTransition() {
        JsonRules.Result slow = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death",
                 "action": {"type": "weather", "weather": "thunder", "duration": "10m", "transition": "30s"}}
                """));
        assertEquals(600L, slow.rules().get(0).actions.get(0).transitionTicks);
        JsonRules.Result instant = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death",
                 "action": {"type": "weather", "weather": "rain", "transition": "instant"}}
                """));
        assertEquals(1L, instant.rules().get(0).actions.get(0).transitionTicks);
        JsonRules.Result defaultSpeed = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain"}}
                """));
        assertEquals(0L, defaultSpeed.rules().get(0).actions.get(0).transitionTicks);
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "transition": "0s"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "weather", "weather": "rain", "transition": "forever"}}
                """)));
    }

    @Test
    void claimStoresIdAndTransition() {
        Claim claim = new Claim("test", Scope.DIMENSION, ResourceLocation.parse("minecraft:overworld"), null,
                WeatherType.THUNDER, 10, 1234L, 5L, false, "storm", 600L);
        net.minecraft.nbt.CompoundTag tag = claim.save();
        Claim loaded = Claim.load(tag);
        assertNotNull(loaded);
        assertEquals("storm", loaded.id);
        assertEquals(600L, loaded.transitionTicks);
        assertEquals(10, loaded.priority);
    }

    @Test
    void commandAndLightningActionsParse() {
        JsonRules.Result command = JsonRules.parse(RULE_ID, json("""
                {"trigger": "death",
                 "action": {"type": "command", "command": "/say Storm", "as_player": true}}
                """));
        RuleAction commandAction = command.rules().get(0).actions.get(0);
        assertEquals(RuleAction.Kind.COMMAND, commandAction.kind);
        assertEquals("say Storm", commandAction.text);
        assertTrue(commandAction.asPlayer);
        assertTrue(command.warnings().isEmpty());

        JsonRules.Result lightning = JsonRules.parse(RULE_ID, json("""
                {"trigger": "join", "action": {"type": "lightning"}}
                """));
        RuleAction strike = lightning.rules().get(0).actions.get(0);
        assertEquals(RuleAction.Kind.LIGHTNING, strike.kind);
        assertFalse(strike.hasPosition());
        assertTrue(strike.damage);
        assertTrue(lightning.warnings().isEmpty());

        JsonRules.Result placed = JsonRules.parse(RULE_ID, json("""
                {"trigger": "sunrise",
                 "action": {"type": "lightning", "x": 10.5, "y": 64, "z": -3, "damage": false}}
                """));
        RuleAction placedStrike = placed.rules().get(0).actions.get(0);
        assertTrue(placedStrike.hasPosition());
        assertEquals(10.5, placedStrike.x);
        assertEquals(64.0, placedStrike.y);
        assertEquals(-3.0, placedStrike.z);
        assertFalse(placedStrike.damage);
        assertTrue(placed.warnings().isEmpty());

        JsonRules.Result playerlessStrike = JsonRules.parse(RULE_ID, json("""
                {"trigger": "sunrise", "action": {"type": "lightning"}}
                """));
        assertEquals(1, playerlessStrike.warnings().size());
        assertTrue(playerlessStrike.warnings().get(0).contains("lightning"));

        JsonRules.Result playerlessCommand = JsonRules.parse(RULE_ID, json("""
                {"trigger": "sunrise", "action": {"type": "command", "command": "say hi", "as_player": true}}
                """));
        assertEquals(1, playerlessCommand.warnings().size());
        assertTrue(playerlessCommand.warnings().get(0).contains("as_player"));

        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "command", "command": "  "}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "command", "command": "say hi", "as_player": "yes"}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "command", "command": "say hi", "extra": true}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "lightning", "x": 1, "y": 2}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "lightning", "x": "one", "y": 2, "z": 3}}
                """)));
        assertThrows(RuntimeException.class, () -> JsonRules.parse(RULE_ID, json("""
                {"trigger": "death", "action": {"type": "lightning", "damage": "no"}}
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
