package dev.delesk1jx.skyrule.core;

import dev.delesk1jx.skyrule.platform.Platform;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Coordinates rules, active claims, sequences and the weather packets sent to clients.
 * All methods run on the server thread.
 */
public final class WeatherEngine {
    public static final ResourceLocation OVERWORLD = ResourceIds.tryParse("minecraft:overworld");

    private final MinecraftServer server;
    private final WeatherStore data;
    private final ClaimManager claims;
    private final SequenceManager sequences;
    private final RuleRegistry registry = new RuleRegistry();
    private final WeatherSynchronizer synchronizer = new WeatherSynchronizer();
    private final PlayerWeatherManager playerWeather = new PlayerWeatherManager(this.synchronizer);
    private final BiomeTracker biomeTracker = new BiomeTracker();
    private final WorldEventTracker worldEvents;

    public WeatherEngine(MinecraftServer server) {
        this.server = server;
        this.data = Platform.get().loadStore(server);
        this.claims = new ClaimManager(this.data);
        this.sequences = new SequenceManager(this.data, this.claims);
        this.worldEvents = new WorldEventTracker(server);
    }

    public static ResourceKey<Level> dimensionKey(ResourceLocation id) {
        return WeatherSynchronizer.dimensionKey(id);
    }

    public MinecraftServer server() {
        return this.server;
    }

    public RuleRegistry registry() {
        return this.registry;
    }

    public ClaimManager claims() {
        return this.claims;
    }

    public SequenceManager sequences() {
        return this.sequences;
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
    // Claims and sequences
    // ---------------------------------------------------------------------

    public void addClaim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                         long durationTicks, int priority, boolean declarative) {
        this.addClaim(source, scope, dimension, player, weather, durationTicks, priority, declarative, null, 0L);
    }

    public void addClaim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                         long durationTicks, int priority, boolean declarative, @Nullable String id) {
        this.addClaim(source, scope, dimension, player, weather, durationTicks, priority, declarative, id, 0L);
    }

    public void addClaim(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player, WeatherType weather,
                         long durationTicks, int priority, boolean declarative, @Nullable String id,
                         long transitionTicks) {
        this.claims.addClaim(source, scope, dimension, player, weather, durationTicks, priority, declarative, id,
                transitionTicks, this.gameTime());
    }

    public void startSequence(String source, Scope scope, ResourceLocation dimension, @Nullable UUID player,
                              List<SequenceStep> steps, boolean loop, boolean random, int priority) {
        this.sequences.start(this, source, scope, dimension, player, steps, loop, random, priority);
    }

    public boolean cancelDimensionClaims(ResourceLocation dimension, boolean includeDeclarative) {
        boolean changed = this.claims.cancelDimensionClaims(dimension, includeDeclarative);
        changed |= this.sequences.cancelDimensionClaims(dimension);
        return changed;
    }

    public boolean cancelPlayerClaims(UUID player) {
        boolean changed = this.claims.cancelPlayerClaims(player);
        changed |= this.sequences.cancelPlayerClaims(player);
        return changed;
    }

    public int cancelClaimsBySource(String source) {
        int removed = this.claims.cancelClaimsBySource(source);
        removed += this.sequences.cancelBySource(source);
        return removed;
    }

    public int cancelClaimsById(String id) {
        return this.claims.cancelClaimsById(id);
    }

    /**
     * Swaps in freshly loaded rules and rebuilds the declarative claims from them.
     * Claims and sequences created by events keep running.
     */
    public void applyRules(RuleRegistry reloaded) {
        this.claims.removeDeclarative();
        this.registry.clear();
        for (RegisteredRule rule : reloaded.rules()) {
            this.registry.addRule(rule);
        }
        for (String warning : reloaded.warnings()) {
            this.registry.addWarning(warning);
        }
        long now = this.gameTime();
        for (DefaultSpec spec : reloaded.defaults()) {
            this.registry.addDefault(spec);
            this.claims.addClaim(spec.source(), Scope.DIMENSION, spec.dimension(), null, spec.weather(), -1L,
                    Claim.DEFAULT_PRIORITY, true, null, 0L, now);
        }
        Map<String, Map<String, Long>> storedCooldowns = this.data.cooldowns();
        Set<String> activeCooldownSources = new HashSet<>();
        for (RegisteredRule rule : this.registry.rules()) {
            if (rule.cooldownTicks <= 0L) {
                continue;
            }
            rule.restoreCooldowns(storedCooldowns.get(rule.source));
            activeCooldownSources.add(rule.source);
        }
        storedCooldowns.keySet().removeIf(source -> !activeCooldownSources.contains(source));
        this.data.markDirty();
        this.biomeTracker.reset();
    }

    public void recordRuleCooldown(RegisteredRule rule) {
        if (rule.cooldownTicks <= 0L) {
            return;
        }
        this.data.cooldowns().put(rule.source, rule.cooldownSnapshot());
        this.data.markDirty();
    }

    public boolean runCommand(@Nullable ServerPlayer player, ResourceLocation dimension, String command, boolean asPlayer) {
        if (!Platform.get().allowRuleCommands()) {
            return false;
        }
        ServerLevel level;
        if (asPlayer) {
            if (player == null) {
                return false;
            }
            level = player.serverLevel();
        } else {
            level = this.server.getLevel(dimensionKey(dimension));
            if (level == null) {
                level = this.server.overworld();
            }
        }
        return Platform.get().runRuleCommand(level, player, command, asPlayer);
    }

    public boolean strikeLightning(ResourceLocation dimension, double x, double y, double z, boolean damage) {
        ServerLevel level = this.server.getLevel(dimensionKey(dimension));
        if (level == null) {
            return false;
        }
        LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
        bolt.setPos(x, y, z);
        bolt.setVisualOnly(!damage);
        return level.addFreshEntity(bolt);
    }

    @Nullable
    public Claim winner(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        return this.claims.winner(scope, dimension, player, now);
    }

    @Nullable
    public Claim winner(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player) {
        return this.claims.winner(scope, dimension, player, this.gameTime());
    }

    public List<Claim> claimsFor(Scope scope, @Nullable ResourceLocation dimension, @Nullable UUID player, long now) {
        return this.claims.claimsFor(scope, dimension, player, now);
    }

    public boolean controlsDimension(ServerLevel level) {
        return this.claims.controlsDimension(level.dimension().location(), this.gameTime());
    }

    public boolean hasPersonalClaims(ServerPlayer player) {
        return this.claims.hasPersonalClaims(player, this.gameTime());
    }

    public boolean personalWeatherEnabled() {
        return Platform.get().personalWeather();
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

    public WeatherType weatherForPlayer(ServerPlayer player) {
        if (this.personalWeatherEnabled()) {
            Claim personal = this.claims.winner(Scope.PLAYER, null, player.getUUID(), this.gameTime());
            if (personal != null) {
                return personal.weather;
            }
        }
        return this.currentWeather(player.level().dimension().location());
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
        this.playerWeather.requestResync(player);
    }

    // ---------------------------------------------------------------------
    // Tick
    // ---------------------------------------------------------------------

    public void tick() {
        long now = this.gameTime();
        this.claims.removeExpired(now);
        this.sequences.tick(this, now);
        this.registry.tick(this, now);
        this.synchronizer.tickDimensions(this, now);
        this.playerWeather.tickPlayers(this, now);
        this.biomeTracker.tick(this, now);
        this.worldEvents.tick(this, now);
    }

    // ---------------------------------------------------------------------
    // Forecast and explanation helpers
    // ---------------------------------------------------------------------

    public List<ForecastEntry> forecast(ResourceLocation dimension, int maxEntries) {
        return WeatherForecast.build(this, dimension, maxEntries);
    }

    // ---------------------------------------------------------------------
    // Vanilla packet routing (called from mixins)
    // ---------------------------------------------------------------------

    public static boolean isWeatherPacket(ClientboundGameEventPacket packet) {
        return WeatherSynchronizer.isWeatherPacket(packet);
    }

    /**
     * Called instead of the vanilla weather broadcast when Skyrule has something to say about the dimension.
     * Returns false to let vanilla send the packet normally.
     */
    public boolean routeVanillaWeatherPacket(ServerLevel level, ClientboundGameEventPacket packet) {
        return this.synchronizer.routeVanillaWeatherPacket(this, level, packet);
    }
}
