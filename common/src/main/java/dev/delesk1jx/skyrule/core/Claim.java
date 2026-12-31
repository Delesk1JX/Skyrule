package dev.delesk1jx.skyrule.core;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One active weather request. Claims are stored per dimension or per player.
 */
public final class Claim {
    public static final int DEFAULT_PRIORITY = Integer.MIN_VALUE;
    public static final int MIN_PRIORITY = -1_000_000;
    public static final int MAX_PRIORITY = 1_000_000;

    public final String source;
    public final Scope scope;
    public final ResourceLocation dimension;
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

    public Claim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                 int priority, long expiresAt, long sequence, boolean declarative) {
        this(source, scope, dimension, player, weather, priority, expiresAt, sequence, declarative, null, 0L);
    }

    public Claim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                 int priority, long expiresAt, long sequence, boolean declarative, @Nullable String id) {
        this(source, scope, dimension, player, weather, priority, expiresAt, sequence, declarative, id, 0L);
    }

    public Claim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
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

    public boolean matchesTarget(Scope scope, ResourceLocation dimension, @Nullable UUID player) {
        if (this.scope != scope) {
            return false;
        }
        if (scope == Scope.DIMENSION) {
            return this.dimension.equals(dimension);
        }
        return this.player != null && this.player.equals(player);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("source", this.source);
        tag.putString("scope", this.scope.name());
        tag.putString("dimension", this.dimension.toString());
        if (this.player != null) {
            tag.putUUID("player", this.player);
        }
        tag.putString("weather", this.weather.id());
        tag.putInt("priority", this.priority);
        tag.putLong("expiresAt", this.expiresAt);
        tag.putLong("sequence", this.sequence);
        tag.putBoolean("declarative", this.declarative);
        if (this.id != null) {
            tag.putString("id", this.id);
        }
        if (this.transitionTicks > 0L) {
            tag.putLong("transitionTicks", this.transitionTicks);
        }
        return tag;
    }

    @Nullable
    public static Claim load(CompoundTag tag) {
        String scopeName = tag.getString("scope");
        Scope scope = switch (scopeName) {
            case "DIMENSION" -> Scope.DIMENSION;
            case "PLAYER" -> Scope.PLAYER;
            default -> null;
        };
        ResourceLocation dimension = ResourceIds.tryParse(tag.getString("dimension"));
        WeatherType weather = WeatherType.parse(tag.getString("weather"));
        if (scope == null || dimension == null || weather == null) {
            return null;
        }
        UUID player = tag.hasUUID("player") ? tag.getUUID("player") : null;
        if (scope == Scope.PLAYER && player == null) {
            return null;
        }
        return new Claim(
                tag.getString("source"),
                scope,
                dimension,
                player,
                weather,
                tag.getInt("priority"),
                tag.getLong("expiresAt"),
                tag.getLong("sequence"),
                tag.getBoolean("declarative"),
                tag.contains("id") ? tag.getString("id") : null,
                tag.contains("transitionTicks") ? tag.getLong("transitionTicks") : 0L
        );
    }
}
