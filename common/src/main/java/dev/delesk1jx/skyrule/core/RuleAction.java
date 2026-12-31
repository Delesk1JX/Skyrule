package dev.delesk1jx.skyrule.core;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class RuleAction {
    public enum Kind {
        WEATHER,
        DEFAULT,
        CANCEL,
        MESSAGE,
        SEQUENCE,
        COMMAND,
        LIGHTNING
    }

    public final Kind kind;
    @Nullable
    public final WeatherType weather;
    public final Scope scope;
    @Nullable
    public final ResourceLocation dimension;
    public final long durationTicks;
    public final int priority;
    public final String text;
    @Nullable
    public final String id;
    @Nullable
    public final List<SequenceStep> steps;
    public final boolean loop;
    public final boolean random;
    /** Transition time in ticks; 0 uses the default speed. */
    public final long transitionTicks;
    /** For command actions: run as the event player instead of the server source. */
    public final boolean asPlayer;
    /** For lightning actions: false makes the bolt visual only. */
    public final boolean damage;
    @Nullable
    public final Double x;
    @Nullable
    public final Double y;
    @Nullable
    public final Double z;

    public RuleAction(Kind kind, @Nullable WeatherType weather, Scope scope, @Nullable ResourceLocation dimension,
                      long durationTicks, int priority, String text) {
        this(kind, weather, scope, dimension, durationTicks, priority, text, null, null, false, false, 0L,
                false, true, null, null, null);
    }

    public RuleAction(Kind kind, @Nullable WeatherType weather, Scope scope, @Nullable ResourceLocation dimension,
                      long durationTicks, int priority, String text, @Nullable String id) {
        this(kind, weather, scope, dimension, durationTicks, priority, text, id, null, false, false, 0L,
                false, true, null, null, null);
    }

    public RuleAction(Kind kind, @Nullable WeatherType weather, Scope scope, @Nullable ResourceLocation dimension,
                      long durationTicks, int priority, String text, @Nullable String id,
                      @Nullable List<SequenceStep> steps, boolean loop, boolean random) {
        this(kind, weather, scope, dimension, durationTicks, priority, text, id, steps, loop, random, 0L,
                false, true, null, null, null);
    }

    public RuleAction(Kind kind, @Nullable WeatherType weather, Scope scope, @Nullable ResourceLocation dimension,
                      long durationTicks, int priority, String text, @Nullable String id,
                      @Nullable List<SequenceStep> steps, boolean loop, boolean random, long transitionTicks) {
        this(kind, weather, scope, dimension, durationTicks, priority, text, id, steps, loop, random, transitionTicks,
                false, true, null, null, null);
    }

    private RuleAction(Kind kind, @Nullable WeatherType weather, Scope scope, @Nullable ResourceLocation dimension,
                       long durationTicks, int priority, String text, @Nullable String id,
                       @Nullable List<SequenceStep> steps, boolean loop, boolean random, long transitionTicks,
                       boolean asPlayer, boolean damage, @Nullable Double x, @Nullable Double y, @Nullable Double z) {
        this.kind = kind;
        this.weather = weather;
        this.scope = scope;
        this.dimension = dimension;
        this.durationTicks = durationTicks;
        this.priority = priority;
        this.text = text;
        this.id = id;
        this.steps = steps == null ? null : List.copyOf(steps);
        this.loop = loop;
        this.random = random;
        this.transitionTicks = Math.max(0L, transitionTicks);
        this.asPlayer = asPlayer;
        this.damage = damage;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static RuleAction command(String command, boolean asPlayer) {
        return new RuleAction(Kind.COMMAND, null, Scope.DIMENSION, null, -1L, 0, command, null, null, false, false,
                0L, asPlayer, true, null, null, null);
    }

    public static RuleAction lightning(@Nullable Double x, @Nullable Double y, @Nullable Double z, boolean damage) {
        return new RuleAction(Kind.LIGHTNING, null, Scope.DIMENSION, null, -1L, 0, "", null, null, false, false,
                0L, false, damage, x, y, z);
    }

    public boolean hasPosition() {
        return this.x != null && this.y != null && this.z != null;
    }

    public DefaultSpec asDefault(String source, ResourceLocation fallbackDimension) {
        return new DefaultSpec(source, this.dimension != null ? this.dimension : fallbackDimension, this.weather);
    }

    public void execute(String source, GameEvent event, WeatherEngine engine) {
        switch (this.kind) {
            case WEATHER -> {
                ResourceLocation dimension = this.dimension != null ? this.dimension : event.dimension;
                if (this.scope == Scope.PLAYER) {
                    if (event.player == null) {
                        return;
                    }
                    engine.addClaim(source, Scope.PLAYER, event.player.level().dimension().location(), event.player.getUUID(),
                            this.weather, this.durationTicks, this.priority, false, this.id, this.transitionTicks);
                } else {
                    engine.addClaim(source, Scope.DIMENSION, dimension, null, this.weather, this.durationTicks,
                            this.priority, false, this.id, this.transitionTicks);
                }
            }
            case SEQUENCE -> {
                if (this.steps == null || this.steps.isEmpty()) {
                    return;
                }
                ResourceLocation dimension = this.dimension != null ? this.dimension : event.dimension;
                if (this.scope == Scope.PLAYER) {
                    if (event.player == null) {
                        return;
                    }
                    engine.startSequence(source, Scope.PLAYER, event.player.level().dimension().location(),
                            event.player.getUUID(), this.steps, this.loop, this.random, this.priority);
                } else {
                    engine.startSequence(source, Scope.DIMENSION, dimension, null, this.steps, this.loop, this.random,
                            this.priority);
                }
            }
            case CANCEL -> {
                if (this.scope == Scope.PLAYER) {
                    if (event.player != null) {
                        engine.cancelPlayerClaims(event.player.getUUID());
                    }
                } else {
                    engine.cancelDimensionClaims(this.dimension != null ? this.dimension : event.dimension, false);
                }
            }
            case MESSAGE -> engine.sendRuleMessage(event, this.text);
            case COMMAND -> engine.runCommand(event.player, event.dimension, this.text, this.asPlayer);
            case LIGHTNING -> {
                if (this.hasPosition()) {
                    engine.strikeLightning(event.dimension, this.x, this.y, this.z, this.damage);
                } else if (event.player != null) {
                    engine.strikeLightning(event.player.level().dimension().location(), event.player.getX(),
                            event.player.getY(), event.player.getZ(), this.damage);
                }
            }
            case DEFAULT -> {
                // Defaults are collected at load time and never run as event actions.
            }
        }
    }
}
