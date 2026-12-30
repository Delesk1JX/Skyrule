package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.Skyrule;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public final class RuleRegistry {
    private final List<RegisteredRule> rules = new ArrayList<>();
    private final List<DefaultSpec> defaults = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    public void clear() {
        this.rules.clear();
        this.defaults.clear();
        this.warnings.clear();
    }

    public void addRule(RegisteredRule rule) {
        this.rules.add(rule);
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

    public void dispatch(GameEvent event, WeatherEngine engine, long gameTime) {
        for (RegisteredRule rule : this.rules) {
            if (rule.isDisabled() || !rule.matches(event)) {
                continue;
            }
            GameEvent effective = event;
            if (event.type == GameEvent.Type.COMMAND && event.player == null) {
                ResourceLocation dimension = rule.conditions.singleDimension();
                if (dimension != null) {
                    effective = GameEvent.command(event.id, null, dimension);
                }
            }
            this.fire(rule, effective, engine, gameTime);
        }
    }

    public void tick(WeatherEngine engine, long gameTime) {
        for (RegisteredRule rule : this.rules) {
            if (rule.isDisabled() || rule.trigger != GameEvent.Type.INTERVAL || rule.intervalTicks <= 0) {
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

    private void fire(RegisteredRule rule, GameEvent event, WeatherEngine engine, long gameTime) {
        if (!rule.conditions.test(event, engine)) {
            return;
        }
        if (!rule.cooldownElapsed(gameTime)) {
            return;
        }
        rule.markFired(gameTime);
        try {
            rule.runner.run(event, rule);
        } catch (RuntimeException exception) {
            Skyrule.LOGGER.error("[Skyrule] Rule {} failed: {}", rule.source, exception.toString());
            rule.noteError();
        }
    }
}
