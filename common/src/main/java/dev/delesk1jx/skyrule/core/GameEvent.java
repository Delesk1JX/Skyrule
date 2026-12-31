package dev.delesk1jx.skyrule.core;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class GameEvent {
    public enum Type {
        ADVANCEMENT("advancement"),
        DEATH("death"),
        RESPAWN("respawn"),
        JOIN("join"),
        SLEEP("sleep"),
        DIMENSION_CHANGE("dimension_change"),
        BIOME_CHANGE("biome_change"),
        COMMAND("command"),
        INTERVAL("interval"),
        BOSS_SPAWN("boss_spawn"),
        BOSS_DEATH("boss_death"),
        PLAYER_KILL("player_kill"),
        MOB_KILL("mob_kill"),
        BLOCK_BREAK("block_break"),
        ITEM_USE("item_use"),
        SUNRISE("sunrise"),
        SUNSET("sunset"),
        FULL_MOON("full_moon"),
        WEATHER_START("weather_start"),
        WEATHER_END("weather_end"),
        SERVER_START("server_start");

        private final String id;

        Type(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }
    }

    public final Type type;
    @Nullable
    public final ServerPlayer player;
    /** The dimension the conditions refer to and actions use by default. */
    public final ResourceLocation dimension;
    public final String id;
    public final String from;
    public final String to;
    public final String detail;

    public GameEvent(Type type, @Nullable ServerPlayer player, ResourceLocation dimension, String id, String from, String to, String detail) {
        this.type = type;
        this.player = player;
        this.dimension = dimension;
        this.id = id;
        this.from = from;
        this.to = to;
        this.detail = detail;
    }

    public static GameEvent of(Type type, ServerPlayer player, String id, String detail) {
        return new GameEvent(type, player, player.level().dimension().location(), id, "", "", detail);
    }

    public static GameEvent dimensionChange(ServerPlayer player, ResourceLocation from, ResourceLocation to) {
        return new GameEvent(Type.DIMENSION_CHANGE, player, to, to.toString(), from.toString(), to.toString(), "");
    }

    public static GameEvent biomeChange(ServerPlayer player, ResourceLocation from, ResourceLocation to) {
        return new GameEvent(Type.BIOME_CHANGE, player, player.level().dimension().location(), to.toString(), from.toString(), to.toString(), "");
    }

    public static GameEvent command(String id, @Nullable ServerPlayer player, ResourceLocation dimension) {
        ResourceLocation context = player != null ? player.level().dimension().location() : dimension;
        return new GameEvent(Type.COMMAND, player, context, id, "", "", "");
    }

    public static GameEvent interval(ResourceLocation dimension) {
        return new GameEvent(Type.INTERVAL, null, dimension, "", "", "", "");
    }

    /** An event without a player, tied to a dimension. */
    public static GameEvent world(Type type, ResourceLocation dimension, String id, String detail) {
        return new GameEvent(type, null, dimension, id, "", "", detail);
    }

    /** A kill event: the player is the killer, the id is the victim (entity type id or player name). */
    public static GameEvent kill(Type type, @Nullable ServerPlayer killer, ResourceLocation victimDimension, String victimId,
                                 String detail) {
        return new GameEvent(type, killer, victimDimension, victimId, "", "", detail);
    }

    public static GameEvent blockBreak(ServerPlayer player, String blockId) {
        return new GameEvent(Type.BLOCK_BREAK, player, player.level().dimension().location(), blockId, "", "", "");
    }

    public static GameEvent itemUse(ServerPlayer player, String itemId) {
        return new GameEvent(Type.ITEM_USE, player, player.level().dimension().location(), itemId, "", "", "");
    }

    public static GameEvent weatherChange(Type type, ResourceLocation dimension, WeatherType weather) {
        return new GameEvent(type, null, dimension, weather.id(), "", "", "");
    }

    public static GameEvent serverStart() {
        return new GameEvent(Type.SERVER_START, null, WeatherEngine.OVERWORLD, "", "", "", "");
    }
}
