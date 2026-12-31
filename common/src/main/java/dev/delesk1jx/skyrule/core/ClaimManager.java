package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Owns the active claims and keeps lookup indexes by dimension and player, so finding a winner does
 * not scan every claim on each tick. All methods run on the server thread.
 */
public final class ClaimManager {
    private static final Comparator<Claim> ORDER = Comparator
            .comparingInt((Claim claim) -> claim.priority)
            .thenComparingLong(claim -> claim.sequence);

    private final WeatherStore store;
    private final Map<ResourceLocation, List<Claim>> byDimension = new HashMap<>();
    private final Map<UUID, List<Claim>> byPlayer = new HashMap<>();

    public ClaimManager(WeatherStore store) {
        this.store = store;
        for (Claim claim : store.claims()) {
            this.index(claim);
        }
    }

    private void index(Claim claim) {
        if (claim.scope == Scope.DIMENSION) {
            this.byDimension.computeIfAbsent(claim.dimension, key -> new ArrayList<>()).add(claim);
        } else if (claim.player != null) {
            this.byPlayer.computeIfAbsent(claim.player, key -> new ArrayList<>()).add(claim);
        }
    }

    private void unindex(Claim claim) {
        if (claim.scope == Scope.DIMENSION) {
            removeFrom(this.byDimension, claim.dimension, claim);
        } else if (claim.player != null) {
            removeFrom(this.byPlayer, claim.player, claim);
        }
    }

    private static <K> void removeFrom(Map<K, List<Claim>> map, K key, Claim claim) {
        List<Claim> bucket = map.get(key);
        if (bucket != null) {
            bucket.remove(claim);
            if (bucket.isEmpty()) {
                map.remove(key);
            }
        }
    }

    public List<Claim> claims() {
        return this.store.claims();
    }

    public boolean addClaim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player,
                            WeatherType weather, long durationTicks, int priority, boolean declarative,
                            @Nullable String id, long transitionTicks, long now) {
        if (scope == Scope.PLAYER && !Platform.get().personalWeather()) {
            return false;
        }
        ResourceLocation target = scope == Scope.DIMENSION ? Platform.get().weatherKey(dimension) : dimension;
        this.removeWhere(claim -> replaces(claim, source, scope, target, player, declarative, id));
        long expiresAt = durationTicks > 0L ? now + durationTicks : -1L;
        int effectivePriority = declarative ? Claim.DEFAULT_PRIORITY : priority;
        Claim claim = new Claim(source, scope, target, player, weather, effectivePriority, expiresAt,
                this.store.takeSequence(), declarative, id, transitionTicks);
        this.store.claims().add(claim);
        this.index(claim);
        this.store.markDirty();
        return true;
    }

    /** A new claim replaces older claims from the same source and target, but defaults and timed claims stay separate. */
    static boolean replacesExisting(Claim claim, String source, Scope scope, ResourceLocation target,
                                    @Nullable UUID player, boolean declarative) {
        return claim.source.equals(source)
                && claim.declarative == declarative
                && claim.matchesTarget(scope, target, player);
    }

    private static boolean replaces(Claim claim, String source, Scope scope, ResourceLocation target,
                                    @Nullable UUID player, boolean declarative, @Nullable String id) {
        if (claim.declarative != declarative || !claim.matchesTarget(scope, target, player)) {
            return false;
        }
        if (claim.source.equals(source)) {
            return true;
        }
        return id != null && id.equals(claim.id);
    }

    /**
     * Picks the highest-priority, then newest, unexpired claim for a target. The dimension is already
     * mapped through {@link Platform#weatherKey(ResourceLocation)} by the caller.
     */
    @Nullable
    static Claim selectWinner(Iterable<Claim> claims, Scope scope, @Nullable ResourceLocation target,
                              @Nullable UUID player, long now) {
        Claim best = null;
        for (Claim claim : claims) {
            if (claim.scope != scope || claim.expired(now) || !claim.matchesTarget(scope, target, player)) {
                continue;
            }
            if (best == null || ORDER.compare(claim, best) > 0) {
                best = claim;
            }
        }
        return best;
    }

    @Nullable
    public Claim winner(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        ResourceLocation target = scope == Scope.DIMENSION && dimension != null
                ? Platform.get().weatherKey(dimension) : dimension;
        List<Claim> bucket = this.bucket(scope, target, player);
        return bucket == null ? null : selectWinner(bucket, scope, target, player, now);
    }

    private @Nullable List<Claim> bucket(Scope scope, @Nullable ResourceLocation target, @Nullable UUID player) {
        if (scope == Scope.DIMENSION) {
            return target == null ? null : this.byDimension.get(target);
        }
        return player == null ? null : this.byPlayer.get(player);
    }

    public List<Claim> claimsFor(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        ResourceLocation target = scope == Scope.DIMENSION && dimension != null
                ? Platform.get().weatherKey(dimension) : dimension;
        List<Claim> bucket = this.bucket(scope, target, player);
        List<Claim> result = new ArrayList<>();
        if (bucket == null) {
            return result;
        }
        for (Claim claim : bucket) {
            if (!claim.expired(now) && claim.matchesTarget(scope, target, player)) {
                result.add(claim);
            }
        }
        result.sort(ORDER.reversed());
        return result;
    }

    public boolean controlsDimension(ResourceLocation dimension, long now) {
        List<Claim> bucket = this.byDimension.get(Platform.get().weatherKey(dimension));
        if (bucket == null) {
            return false;
        }
        for (Claim claim : bucket) {
            if (!claim.expired(now)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPersonalClaims(ServerPlayer player, long now) {
        return Platform.get().personalWeather() && this.winner(Scope.PLAYER, null, player.getUUID(), now) != null;
    }

    public boolean removeDeclarative() {
        return this.removeWhere(claim -> claim.declarative);
    }

    public boolean removeExpired(long now) {
        return this.removeWhere(claim -> claim.expired(now));
    }

    public boolean cancelDimensionClaims(ResourceLocation dimension, boolean includeDeclarative) {
        ResourceLocation target = Platform.get().weatherKey(dimension);
        return this.removeWhere(claim -> claim.scope == Scope.DIMENSION && claim.dimension.equals(target)
                && (includeDeclarative || !claim.declarative));
    }

    public boolean cancelPlayerClaims(UUID player) {
        return this.removeWhere(claim -> claim.scope == Scope.PLAYER && player.equals(claim.player));
    }

    public int cancelClaimsBySource(String source) {
        return this.removeWhereCount(claim -> !claim.declarative
                && (claim.source.equals(source) || claim.source.startsWith(source + "#")));
    }

    public int cancelClaimsById(String id) {
        return this.removeWhereCount(claim -> id.equals(claim.id));
    }

    private boolean removeWhere(Predicate<Claim> predicate) {
        return this.removeWhereCount(predicate) > 0;
    }

    private int removeWhereCount(Predicate<Claim> predicate) {
        int removed = 0;
        Iterator<Claim> iterator = this.store.claims().iterator();
        while (iterator.hasNext()) {
            Claim claim = iterator.next();
            if (predicate.test(claim)) {
                iterator.remove();
                this.unindex(claim);
                removed++;
            }
        }
        if (removed > 0) {
            this.store.markDirty();
        }
        return removed;
    }
}
