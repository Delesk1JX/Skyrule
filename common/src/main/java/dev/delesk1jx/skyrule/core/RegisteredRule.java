package dev.delesk1jx.skyrule.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

public final class RegisteredRule {
    @FunctionalInterface
    public interface Runner {
        void run(GameEvent event, RegisteredRule rule);
    }

    public final String source;
    public final GameEvent.Type trigger;
    @Nullable
    public final String filter;
    public final int intervalTicks;
    public final Conditions conditions;
    public final long cooldownTicks;
    public final CooldownScope cooldownScope;
    public final Runner runner;
    @Nullable
    public final List<RuleAction> actions;

    private final Map<String, Long> lastFiredAt = new HashMap<>();
    private int errors;
    private boolean disabled;

    public RegisteredRule(String source, GameEvent.Type trigger, @Nullable String filter, int intervalTicks,
                          Conditions conditions, long cooldownTicks, Runner runner, @Nullable List<RuleAction> actions) {
        this(source, trigger, filter, intervalTicks, conditions, cooldownTicks, CooldownScope.GLOBAL, runner, actions);
    }

    public RegisteredRule(String source, GameEvent.Type trigger, @Nullable String filter, int intervalTicks,
                          Conditions conditions, long cooldownTicks, CooldownScope cooldownScope, Runner runner,
                          @Nullable List<RuleAction> actions) {
        this.source = source;
        this.trigger = trigger;
        this.filter = filter;
        this.intervalTicks = intervalTicks;
        this.conditions = conditions;
        this.cooldownTicks = cooldownTicks;
        this.cooldownScope = cooldownScope == null ? CooldownScope.GLOBAL : cooldownScope;
        this.runner = runner;
        this.actions = actions;
    }

    public boolean isDisabled() {
        return this.disabled;
    }

    public void noteError() {
        if (++this.errors >= 5) {
            this.disabled = true;
        }
    }

    public boolean matches(GameEvent event) {
        if (this.trigger != event.type) {
            return false;
        }
        return this.filter == null || this.filter.equals(event.id);
    }

    public boolean cooldownElapsed(long gameTime, GameEvent event) {
        if (this.cooldownTicks <= 0L) {
            return true;
        }
        Long last = this.lastFiredAt.get(this.cooldownKey(event));
        return last == null || gameTime - last >= this.cooldownTicks;
    }

    public void markFired(long gameTime, GameEvent event) {
        if (this.cooldownTicks > 0L) {
            this.lastFiredAt.put(this.cooldownKey(event), gameTime);
        }
    }

    public void restoreCooldowns(@Nullable Map<String, Long> saved) {
        this.lastFiredAt.clear();
        if (saved != null) {
            this.lastFiredAt.putAll(saved);
        }
    }

    public Map<String, Long> cooldownSnapshot() {
        return Map.copyOf(this.lastFiredAt);
    }

    private String cooldownKey(GameEvent event) {
        return switch (this.cooldownScope) {
            case GLOBAL -> "";
            case PLAYER -> event.player != null ? event.player.getUUID().toString() : "";
            case DIMENSION -> event.dimension.toString();
        };
    }
}
