package dev.delesk1jx.skyrule.core;

import java.util.List;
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
    public final Runner runner;
    @Nullable
    public final List<RuleAction> actions;

    private long lastFiredAt = -1L;
    private int errors;
    private boolean disabled;

    public RegisteredRule(String source, GameEvent.Type trigger, @Nullable String filter, int intervalTicks,
                          Conditions conditions, long cooldownTicks, Runner runner, @Nullable List<RuleAction> actions) {
        this.source = source;
        this.trigger = trigger;
        this.filter = filter;
        this.intervalTicks = intervalTicks;
        this.conditions = conditions;
        this.cooldownTicks = cooldownTicks;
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

    public boolean cooldownElapsed(long gameTime) {
        if (this.cooldownTicks <= 0L) {
            return true;
        }
        return this.lastFiredAt < 0L || gameTime - this.lastFiredAt >= this.cooldownTicks;
    }

    public void markFired(long gameTime) {
        this.lastFiredAt = gameTime;
    }
}
