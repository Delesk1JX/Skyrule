package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.platform.Platform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import org.jetbrains.annotations.Nullable;

/**
 * Owns the active weather claims and keeps the game and the clients in sync with them.
 * All methods run on the server thread.
 */
public final class WeatherEngine {
    public static final ResourceLocation OVERWORLD = ResourceIds.tryParse("minecraft:overworld");
    private static final float LEVEL_STEP = 0.01F;
    private static final int BIOME_CHECK_INTERVAL = 10;
    private static final Comparator<Claim> ORDER = Comparator
            .comparingInt((Claim claim) -> claim.priority)
            .thenComparingLong(claim -> claim.sequence);

    private final MinecraftServer server;
    private final WeatherStore data;
    private final RuleRegistry registry = new RuleRegistry();
    private final Map<ResourceLocation, ForcedState> forced = new HashMap<>();
    private final Map<UUID, PersonalState> personal = new HashMap<>();
    private final Map<UUID, ResourceLocation> knownDimensions = new HashMap<>();
    private final Map<UUID, ResourceLocation> knownBiomes = new HashMap<>();
    private final Map<UUID, ResourceLocation> knownBiomeDimensions = new HashMap<>();
    private final java.util.Set<UUID> resyncRequests = new java.util.HashSet<>();

    public WeatherEngine(MinecraftServer server) {
        this.server = server;
        this.data = Platform.get().loadStore(server);
    }

    public static ResourceKey<Level> dimensionKey(ResourceLocation id) {
        return ResourceKey.create(Registries.DIMENSION, id);
    }

    public RuleRegistry registry() {
        return this.registry;
    }

    public long gameTime() {
        return this.server.overworld().getGameTime();
    }

    public double nextRandom() {
        return this.server.overworld().getRandom().nextDouble();
    }

    public int levelDayTime(ResourceLocation dimension) {
        ServerLevel level = this.server.getLevel(dimensionKey(dimension));
        return level == null ? 0 : (int) Math.floorMod(level.getDayTime(), 24000L);
    }

    // ---------------------------------------------------------------------
    // Claims
    // ---------------------------------------------------------------------

    private static ResourceLocation weatherKey(ResourceLocation dimension) {
        return Platform.get().weatherKey(dimension);
    }

    public void addClaim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                         long durationTicks, int priority, boolean declarative) {
        if (scope == Scope.PLAYER && !this.personalWeatherEnabled()) {
            return;
        }
        if (scope == Scope.DIMENSION) {
            dimension = weatherKey(dimension);
        }
        ResourceLocation target = dimension;
        long now = this.gameTime();
        this.data.claims().removeIf(claim ->
                replacesExisting(claim, source, scope, target, player, declarative));
        long expiresAt = durationTicks > 0L ? now + durationTicks : -1L;
        int effectivePriority = declarative ? Claim.DEFAULT_PRIORITY : priority;
        Claim claim = new Claim(source, scope, target, player, weather, effectivePriority, expiresAt,
                this.data.takeSequence(), declarative);
        this.data.claims().add(claim);
        this.data.markDirty();
    }

    public boolean cancelDimensionClaims(ResourceLocation dimension, boolean includeDeclarative) {
        ResourceLocation target = weatherKey(dimension);
        return this.data.claims().removeIf(claim -> claim.scope == Scope.DIMENSION && claim.dimension.equals(target)
                && (includeDeclarative || !claim.declarative)) && this.markDirty();
    }

    public boolean cancelPlayerClaims(UUID player) {
        return this.data.claims().removeIf(claim -> claim.scope == Scope.PLAYER && player.equals(claim.player)) && this.markDirty();
    }

    private boolean markDirty() {
        this.data.markDirty();
        return true;
    }

    /**
     * Swaps in freshly loaded rules and rebuilds the declarative claims from them.
     * Claims created by events keep running.
     */
    public void applyRules(RuleRegistry reloaded) {
        this.data.claims().removeIf(claim -> claim.declarative);
        this.registry.clear();
        for (RegisteredRule rule : reloaded.rules()) {
            this.registry.addRule(rule);
        }
        for (String warning : reloaded.warnings()) {
            this.registry.addWarning(warning);
        }
        for (DefaultSpec spec : reloaded.defaults()) {
            this.registry.addDefault(spec);
            this.addClaim(spec.source(), Scope.DIMENSION, spec.dimension(), null, spec.weather(), -1L,
                    Claim.DEFAULT_PRIORITY, true);
        }
        this.data.markDirty();
    }

    @Nullable
    public Claim winner(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        ResourceLocation target = scope == Scope.DIMENSION && dimension != null ? weatherKey(dimension) : dimension;
        return selectWinner(this.data.claims(), scope, target, player, now);
    }

    /**
     * Picks the highest-priority, then newest, unexpired claim for a target. The dimension is already
     * mapped through {@link #weatherKey(ResourceLocation)} by the caller.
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

    /** A new claim replaces older claims from the same source and target, but defaults and timed claims stay separate. */
    static boolean replacesExisting(Claim claim, String source, Scope scope, ResourceLocation target,
                                    @Nullable UUID player, boolean declarative) {
        return claim.source.equals(source)
                && claim.declarative == declarative
                && claim.matchesTarget(scope, target, player);
    }

    public boolean personalWeatherEnabled() {
        return Platform.get().personalWeather();
    }

    @Nullable
    public Claim winner(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player) {
        return this.winner(scope, dimension, player, this.gameTime());
    }

    public List<Claim> claimsFor(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        ResourceLocation target = scope == Scope.DIMENSION && dimension != null ? weatherKey(dimension) : dimension;
        List<Claim> result = new ArrayList<>();
        for (Claim claim : this.data.claims()) {
            if (claim.scope == scope && !claim.expired(now) && claim.matchesTarget(scope, target, player)) {
                result.add(claim);
            }
        }
        result.sort(ORDER.reversed());
        return result;
    }

    public boolean controlsDimension(ServerLevel level) {
        ResourceLocation target = weatherKey(level.dimension().location());
        long now = this.gameTime();
        for (Claim claim : this.data.claims()) {
            if (claim.scope == Scope.DIMENSION && !claim.expired(now) && claim.dimension.equals(target)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasPersonalClaims(ServerPlayer player) {
        return this.personalWeatherEnabled()
                && this.winner(Scope.PLAYER, null, player.getUUID()) != null;
    }

    public WeatherType currentWeather(ResourceLocation dimension) {
        Claim claim = this.winner(Scope.DIMENSION, dimension, null);
        if (claim != null) {
            return claim.weather;
        }
        ServerLevel level = this.server.getLevel(dimensionKey(dimension));
        return level == null ? WeatherType.CLEAR
                : WeatherType.of(Platform.get().isRaining(level), Platform.get().isThundering(level));
    }

    // ---------------------------------------------------------------------
    // Events
    // ---------------------------------------------------------------------

    public RuleRegistry.DispatchResult dispatch(GameEvent event) {
        return this.registry.dispatch(event, this, this.gameTime());
    }

    public void sendRuleMessage(GameEvent event, String text) {
        Component message = Component.literal(text);
        if (event.player != null) {
            event.player.sendSystemMessage(message);
            return;
        }
        ServerLevel level = this.server.getLevel(dimensionKey(event.dimension));
        if (level != null) {
            for (ServerPlayer player : level.players()) {
                player.sendSystemMessage(message);
            }
        }
    }

    /**
     * Called after vanilla sends the level's own weather to a joining, respawning or travelling player.
     * The next tick replaces it with the player's real view.
     */
    public void requestViewResync(ServerPlayer player) {
        this.resyncRequests.add(player.getUUID());
    }

    // ---------------------------------------------------------------------
    // Tick
    // ---------------------------------------------------------------------

    public void tick() {
        long now = this.gameTime();
        if (this.data.claims().removeIf(claim -> claim.expired(now))) {
            this.data.markDirty();
        }

        this.registry.tick(this, now);

        for (ServerLevel level : this.server.getAllLevels()) {
            this.tickForcedDimension(level, now);
        }
        this.tickPlayers(now);

        this.personal.keySet().removeIf(uuid -> this.server.getPlayerList().getPlayer(uuid) == null);
        this.knownDimensions.keySet().removeIf(uuid -> this.server.getPlayerList().getPlayer(uuid) == null);
        this.knownBiomes.keySet().removeIf(uuid -> this.server.getPlayerList().getPlayer(uuid) == null);
        this.knownBiomeDimensions.keySet().removeIf(uuid -> this.server.getPlayerList().getPlayer(uuid) == null);
        this.resyncRequests.removeIf(uuid -> this.server.getPlayerList().getPlayer(uuid) == null);
    }

    private void tickForcedDimension(ServerLevel level, long now) {
        ResourceLocation dimension = level.dimension().location();
        Claim winner = this.winner(Scope.DIMENSION, dimension, null, now);
        if (winner == null) {
            this.forced.remove(dimension);
            return;
        }

        ForcedState state = this.forced.get(dimension);
        if (state == null) {
            state = ForcedState.seed(level);
            this.forced.put(dimension, state);
        }

        WeatherType target = winner.weather;
        boolean targetRaining = target.raining();
        boolean targetThundering = target.thundering();

        Platform.get().applyWeather(level, targetRaining, targetThundering);

        float oldRain = state.rainLevel;
        float oldThunder = state.thunderLevel;
        state.rainLevel = approach(state.rainLevel, targetRaining ? 1.0F : 0.0F);
        state.thunderLevel = approach(state.thunderLevel, targetThundering ? 1.0F : 0.0F);

        Platform.get().setRainLevel(level, oldRain, state.rainLevel);
        Platform.get().setThunderLevel(level, oldThunder, state.thunderLevel);

        boolean rainingChanged = state.raining != targetRaining;
        boolean rainChanged = oldRain != state.rainLevel;
        boolean thunderChanged = oldThunder != state.thunderLevel;
        if (!rainingChanged && !rainChanged && !thunderChanged) {
            return;
        }

        if (rainingChanged) {
            state.raining = targetRaining;
            this.sendToNonPersonal(level, eventPacket(targetRaining, 0.0F));
        }
        if (rainingChanged || rainChanged) {
            this.sendToNonPersonal(level, new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel));
        }
        if (rainingChanged || thunderChanged) {
            this.sendToNonPersonal(level, new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel));
        }
    }

    private void tickPlayers(long now) {
        for (ServerPlayer player : this.server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            ServerLevel level = player.serverLevel();
            ResourceLocation dimension = level.dimension().location();
            Claim personalWinner = dev.delesk1jx.skyrule.platform.Platform.get().personalWeather()
                    ? this.winner(Scope.PLAYER, null, uuid, now) : null;
            PersonalState state = this.personal.get(uuid);
            boolean resync = this.resyncRequests.remove(uuid);
            ResourceLocation previousDimension = this.knownDimensions.get(uuid);
            boolean entered = previousDimension == null || !previousDimension.equals(dimension);

            if (personalWinner != null) {
                if (state == null || resync || entered) {
                    state = PersonalState.seed(this.currentView(level, dimension));
                    this.personal.put(uuid, state);
                    WeatherType target = personalWinner.weather;
                    state.raining = target.raining();
                    this.sendFullView(player, target.raining(), state.rainLevel, state.thunderLevel);
                }
                this.syncPersonal(player, state, personalWinner.weather);
            } else {
                boolean hadPersonal = state != null;
                if (hadPersonal) {
                    this.syncNormalView(player, state);
                    this.personal.remove(uuid);
                }
                ForcedState forcedState = this.forced.get(dimension);
                if (!hadPersonal && forcedState != null && (entered || resync)) {
                    this.sendFullView(player, forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
                }
            }
            this.knownDimensions.put(uuid, dimension);

            if (now % BIOME_CHECK_INTERVAL == 0L) {
                this.checkBiome(player, now);
            }
        }
    }

    private void checkBiome(ServerPlayer player, long now) {
        ResourceLocation biome = player.serverLevel().getBiome(player.blockPosition()).unwrapKey()
                .map(key -> key.location()).orElse(null);
        if (biome == null) {
            return;
        }
        ResourceLocation dimension = player.level().dimension().location();
        ResourceLocation previous = this.knownBiomes.put(player.getUUID(), biome);
        ResourceLocation previousDimension = this.knownBiomeDimensions.put(player.getUUID(), dimension);
        // A new dimension also brings a new biome. That is what dimension_change is for; only report
        // biome changes that happen inside the same dimension.
        if (previous != null && previousDimension != null && previousDimension.equals(dimension) && !previous.equals(biome)) {
            this.dispatch(GameEvent.biomeChange(player, previous, biome));
        }
    }

    private void syncPersonal(ServerPlayer player, PersonalState state, WeatherType target) {
        boolean targetRaining = target.raining();
        boolean targetThundering = target.thundering();
        boolean rainingChanged = state.raining != targetRaining;

        float oldRain = state.rainLevel;
        float oldThunder = state.thunderLevel;
        state.rainLevel = approach(state.rainLevel, targetRaining ? 1.0F : 0.0F);
        state.thunderLevel = approach(state.thunderLevel, targetThundering ? 1.0F : 0.0F);

        if (rainingChanged) {
            state.raining = targetRaining;
            player.connection.send(eventPacket(targetRaining, 0.0F));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel));
            return;
        }
        if (oldRain != state.rainLevel) {
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, state.rainLevel));
        }
        if (oldThunder != state.thunderLevel) {
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, state.thunderLevel));
        }
    }

    private void syncNormalView(ServerPlayer player, PersonalState previous) {
        ServerLevel level = player.serverLevel();
        ForcedState forcedState = this.forced.get(level.dimension().location());
        boolean raining;
        float rainLevel;
        float thunderLevel;
        if (forcedState != null) {
            raining = forcedState.raining;
            rainLevel = forcedState.rainLevel;
            thunderLevel = forcedState.thunderLevel;
        } else {
            raining = Platform.get().isRaining(level);
            rainLevel = Platform.get().rainLevel(level);
            thunderLevel = Platform.get().thunderLevel(level);
        }
        if (previous.raining != raining) {
            player.connection.send(eventPacket(raining, 0.0F));
        }
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rainLevel));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunderLevel));
    }

    private void sendFullView(ServerPlayer player, boolean raining, float rainLevel, float thunderLevel) {
        player.connection.send(eventPacket(raining, 0.0F));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, rainLevel));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, thunderLevel));
    }

    private void sendToNonPersonal(ServerLevel level, ClientboundGameEventPacket packet) {
        for (ServerPlayer player : level.players()) {
            if (!this.hasPersonalClaims(player)) {
                player.connection.send(packet);
            }
        }
    }

    private View currentView(ServerLevel level, ResourceLocation dimension) {
        ForcedState forcedState = this.forced.get(dimension);
        if (forcedState != null) {
            return new View(forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
        }
        return new View(Platform.get().isRaining(level), Platform.get().rainLevel(level), Platform.get().thunderLevel(level));
    }

    private static ClientboundGameEventPacket eventPacket(boolean raining, float param) {
        return new ClientboundGameEventPacket(raining ? ClientboundGameEventPacket.START_RAINING
                : ClientboundGameEventPacket.STOP_RAINING, param);
    }

    private static float approach(float value, float target) {
        if (value < target) {
            return Math.min(target, value + LEVEL_STEP);
        }
        if (value > target) {
            return Math.max(target, value - LEVEL_STEP);
        }
        return value;
    }

    // ---------------------------------------------------------------------
    // Vanilla packet routing (called from mixins)
    // ---------------------------------------------------------------------

    public static boolean isWeatherPacket(ClientboundGameEventPacket packet) {
        ClientboundGameEventPacket.Type type = packet.getEvent();
        return type == ClientboundGameEventPacket.START_RAINING
                || type == ClientboundGameEventPacket.STOP_RAINING
                || type == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE
                || type == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE;
    }

    /**
     * Called instead of the vanilla weather broadcast when Skyrule has something to say about the dimension.
     * Returns false to let vanilla send the packet normally.
     */
    public boolean routeVanillaWeatherPacket(ServerLevel level, ClientboundGameEventPacket packet) {
        ResourceLocation dimension = level.dimension().location();
        ForcedState forcedState = this.forced.get(dimension);
        if (forcedState != null) {
            for (ServerPlayer player : level.players()) {
                if (!this.hasPersonalClaims(player)) {
                    this.sendFullView(player, forcedState.raining, forcedState.rainLevel, forcedState.thunderLevel);
                }
            }
            return true;
        }

        boolean anyPersonal = false;
        for (ServerPlayer player : level.players()) {
            if (this.hasPersonalClaims(player)) {
                anyPersonal = true;
                break;
            }
        }
        if (!anyPersonal) {
            return false;
        }
        for (ServerPlayer player : level.players()) {
            if (!this.hasPersonalClaims(player)) {
                player.connection.send(packet);
            }
        }
        return true;
    }

    private record View(boolean raining, float rainLevel, float thunderLevel) {
    }

    private static final class ForcedState {
        boolean raining;
        float rainLevel;
        float thunderLevel;

        static ForcedState seed(ServerLevel level) {
            ForcedState state = new ForcedState();
            state.raining = Platform.get().isRaining(level);
            state.rainLevel = Platform.get().rainLevel(level);
            state.thunderLevel = Platform.get().thunderLevel(level);
            return state;
        }
    }

    private static final class PersonalState {
        boolean raining;
        float rainLevel;
        float thunderLevel;

        static PersonalState seed(View view) {
            PersonalState state = new PersonalState();
            state.raining = view.raining();
            state.rainLevel = view.rainLevel();
            state.thunderLevel = view.thunderLevel();
            return state;
        }
    }
}
