package dev.delesk1jx.skyrule.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Watches player biomes and fires {@code biome_change}. The scan only runs when at least one
 * biome_change rule is loaded.
 */
final class BiomeTracker {
    private static final int CHECK_INTERVAL = 10;

    private final Map<UUID, ResourceLocation> knownBiomes = new HashMap<>();
    private final Map<UUID, ResourceLocation> knownBiomeDimensions = new HashMap<>();

    void reset() {
        this.knownBiomes.clear();
        this.knownBiomeDimensions.clear();
    }

    void tick(WeatherEngine engine, long now) {
        if (!engine.registry().hasRules(GameEvent.Type.BIOME_CHANGE)) {
            this.reset();
            return;
        }
        if (now % CHECK_INTERVAL != 0L) {
            return;
        }
        for (ServerPlayer player : engine.server().getPlayerList().getPlayers()) {
            this.checkBiome(engine, player);
        }
        this.knownBiomes.keySet().removeIf(uuid -> engine.server().getPlayerList().getPlayer(uuid) == null);
        this.knownBiomeDimensions.keySet().removeIf(uuid -> engine.server().getPlayerList().getPlayer(uuid) == null);
    }

    private void checkBiome(WeatherEngine engine, ServerPlayer player) {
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
            engine.dispatch(GameEvent.biomeChange(player, previous, biome));
        }
    }
}
