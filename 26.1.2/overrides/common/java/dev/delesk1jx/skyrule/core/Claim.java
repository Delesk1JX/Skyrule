package dev.delesk1jx.skyrule.core;

import java.util.UUID;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * One active weather request. 26.1.2 reads and writes these through ClaimStorage and a SavedDataType codec.
 */
public final class Claim {
    public static final int DEFAULT_PRIORITY = Integer.MIN_VALUE;
    public static final int MIN_PRIORITY = -1_000_000;
    public static final int MAX_PRIORITY = 1_000_000;

    public final String source;
    public final Scope scope;
    public final Identifier dimension;
    @Nullable
    public final UUID player;
    public final WeatherType weather;
    public final int priority;
    public final long expiresAt;
    public final long sequence;
    public final boolean declarative;
    @Nullable
    public final String id;
    /** Transition time in ticks for this claim's weather; 0 uses the default speed. */
    public final long transitionTicks;

    public Claim(String source, Scope scope, Identifier dimension, @Nullable UUID player, WeatherType weather,
                 int priority, long expiresAt, long sequence, boolean declarative) {
        this(source, scope, dimension, player, weather, priority, expiresAt, sequence, declarative, null, 0L);
    }

    public Claim(String source, Scope scope, Identifier dimension, @Nullable UUID player, WeatherType weather,
                 int priority, long expiresAt, long sequence, boolean declarative, @Nullable String id) {
        this(source, scope, dimension, player, weather, priority, expiresAt, sequence, declarative, id, 0L);
    }

    public Claim(String source, Scope scope, Identifier dimension, @Nullable UUID player, WeatherType weather,
                 int priority, long expiresAt, long sequence, boolean declarative, @Nullable String id,
                 long transitionTicks) {
        this.source = source;
        this.scope = scope;
        this.dimension = dimension;
        this.player = player;
        this.weather = weather;
        this.priority = priority;
        this.expiresAt = expiresAt;
        this.sequence = sequence;
        this.declarative = declarative;
        this.id = id;
        this.transitionTicks = Math.max(0L, transitionTicks);
    }

    public boolean expired(long now) {
        return this.expiresAt >= 0L && now >= this.expiresAt;
    }

    public boolean matchesTarget(Scope scope, Identifier dimension, @Nullable UUID player) {
        if (this.scope != scope) {
            return false;
        }
        if (scope == Scope.DIMENSION) {
            return this.dimension.equals(dimension);
        }
        return this.player != null && this.player.equals(player);
    }
}
