package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.Skyrule;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public final class RuleRegistry {
    private final List<RegisteredRule> rules = new ArrayList<>();
    private final Map<GameEvent.Type, List<RegisteredRule>> rulesByType = new EnumMap<>(GameEvent.Type.class);
    private final List<DefaultSpec> defaults = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    public void clear() {
        this.rules.clear();
        this.rulesByType.clear();
        this.defaults.clear();
        this.warnings.clear();
    }

    public void addRule(RegisteredRule rule) {
        this.rules.add(rule);
        this.rulesByType.computeIfAbsent(rule.trigger, key -> new ArrayList<>()).add(rule);
    }

    public boolean hasRules(GameEvent.Type type) {
        List<RegisteredRule> matching = this.rulesByType.get(type);
        return matching != null && !matching.isEmpty();
    }

    public void addDefault(DefaultSpec spec) {
        this.defaults.add(spec);
    }

    public void addWarning(String message) {
        this.warnings.add(message);
    }

    public void warn(String message) {
        this.warnings.add(message);
        Skyrule.LOGGER.warn("[Skyrule] {}", message);
    }

    public List<RegisteredRule> rules() {
        return this.rules;
    }

    public List<DefaultSpec> defaults() {
        return this.defaults;
    }

    public List<String> warnings() {
        return this.warnings;
    }

    public DispatchResult dispatch(GameEvent event, WeatherEngine engine, long gameTime) {
        int matched = 0;
        int fired = 0;
        int conditionsFailed = 0;
        int cooldown = 0;
        int disabled = 0;
        List<RegisteredRule> candidates = this.rulesByType.getOrDefault(event.type, List.of());
        for (RegisteredRule rule : candidates) {
            if (!rule.matches(event)) {
                continue;
            }
            matched++;
            if (rule.isDisabled()) {
                disabled++;
                continue;
            }
            GameEvent effective = event;
            if (event.type == GameEvent.Type.COMMAND && event.player == null) {
                ResourceLocation dimension = rule.conditions.singleDimension();
                if (dimension != null) {
                    effective = GameEvent.command(event.id, null, dimension);
                }
            }
            switch (this.fire(rule, effective, engine, gameTime)) {
                case FIRED -> fired++;
                case CONDITIONS -> conditionsFailed++;
                case COOLDOWN -> cooldown++;
            }
        }
        return new DispatchResult(matched, fired, conditionsFailed, cooldown, disabled);
    }

    public void tick(WeatherEngine engine, long gameTime) {
        List<RegisteredRule> intervals = this.rulesByType.get(GameEvent.Type.INTERVAL);
        if (intervals == null) {
            return;
        }
        for (RegisteredRule rule : intervals) {
            if (rule.isDisabled() || rule.intervalTicks <= 0) {
                continue;
            }
            if (gameTime % rule.intervalTicks != 0L) {
                continue;
            }
            ResourceLocation dimension = rule.conditions.singleDimension();
            if (dimension == null) {
                dimension = WeatherEngine.OVERWORLD;
            }
            this.fire(rule, GameEvent.interval(dimension), engine, gameTime);
        }
    }

    private Outcome fire(RegisteredRule rule, GameEvent event, WeatherEngine engine, long gameTime) {
        if (!rule.conditions.test(event, engine)) {
            return Outcome.CONDITIONS;
        }
        if (!rule.cooldownElapsed(gameTime, event)) {
            return Outcome.COOLDOWN;
        }
        rule.markFired(gameTime, event);
        engine.recordRuleCooldown(rule);
        try {
            rule.runner.run(event, rule);
        } catch (RuntimeException exception) {
            Skyrule.LOGGER.error("[Skyrule] Rule {} failed: {}", rule.source, exception.toString());
            rule.noteError();
        }
        return Outcome.FIRED;
    }

    private enum Outcome {
        FIRED, CONDITIONS, COOLDOWN
    }

    /** What happened to the rules that matched one event. */
    public record DispatchResult(int matched, int fired, int conditionsFailed, int cooldown, int disabled) {
    }
}
