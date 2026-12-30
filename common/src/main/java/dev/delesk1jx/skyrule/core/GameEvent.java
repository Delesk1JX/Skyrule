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
        INTERVAL("interval");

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
}
