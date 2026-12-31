package dev.delesk1jx.skyrule.core;

import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

public final class Conditions {
    public static final Conditions NONE = new Conditions(Set.of(), null, false, Set.of(), -1, -1, -1, null, null, 1.0);

    public final Set<ResourceLocation> dimensions;
    @Nullable
    public final ResourceLocation biome;
    public final boolean biomeTag;
    public final Set<WeatherType> weather;
    public final int timeMin;
    public final int timeMax;
    public final int permission;
    @Nullable
    public final String tag;
    @Nullable
    public final Region region;
    public final double chance;

    public Conditions(Set<ResourceLocation> dimensions, @Nullable ResourceLocation biome, boolean biomeTag,
                      Set<WeatherType> weather, int timeMin, int timeMax, int permission, @Nullable String tag,
                      @Nullable Region region, double chance) {
        this.dimensions = dimensions;
        this.biome = biome;
        this.biomeTag = biomeTag;
        this.weather = weather;
        this.timeMin = timeMin;
        this.timeMax = timeMax;
        this.permission = permission;
        this.tag = tag;
        this.region = region;
        this.chance = chance;
    }

    /** True when the condition needs a player and can never pass for a playerless event. */
    public boolean needsPlayer() {
        return this.biome != null || this.permission >= 0 || this.tag != null || this.region != null;
    }

    @Nullable
    public ResourceLocation singleDimension() {
        return this.dimensions.size() == 1 ? this.dimensions.iterator().next() : null;
    }

    public boolean test(GameEvent event, WeatherEngine engine) {
        if (!this.dimensions.isEmpty() && !this.dimensions.contains(event.dimension)) {
            return false;
        }

        if (event.player != null) {
            if (this.biome != null) {
                ServerLevel level = event.player.serverLevel();
                Holder<Biome> holder = level.getBiome(event.player.blockPosition());
                if (this.biomeTag) {
                    if (!holder.is(TagKey.create(Registries.BIOME, this.biome))) {
                        return false;
                    }
                } else {
                    ResourceLocation current = holder.unwrapKey().map(ResourceKey::location).orElse(null);
                    if (!this.biome.equals(current)) {
                        return false;
                    }
                }
            }
            if (this.permission >= 0 && !dev.delesk1jx.skyrule.platform.Platform.get().hasPlayerPermission(event.player, this.permission)) {
                return false;
            }
            if (this.tag != null && !event.player.getTags().contains(this.tag)) {
                return false;
            }
            if (this.region != null && !this.region.contains(event.player.getX(), event.player.getY(), event.player.getZ())) {
                return false;
            }
        } else if (this.needsPlayer()) {
            return false;
        }

        if (!this.weather.isEmpty() && !this.weather.contains(engine.currentWeather(event.dimension))) {
            return false;
        }

        if (this.timeMin >= 0) {
            long time = Math.floorMod(engine.levelDayTime(event.dimension), 24000L);
            if (time < this.timeMin || time > this.timeMax) {
                return false;
            }
        }

        if (this.chance < 1.0 && engine.nextRandom() >= this.chance) {
            return false;
        }

        return true;
    }
}
