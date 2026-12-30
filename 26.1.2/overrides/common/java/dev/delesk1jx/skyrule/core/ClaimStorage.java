package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * NBT layout for saved claims on 26.1.2, where CompoundTag getters return Optionals.
 */
public final class ClaimStorage {
    private ClaimStorage() {
    }

    public static List<Claim> read(CompoundTag tag, long[] nextSequenceOut) {
        List<Claim> claims = new ArrayList<>();
        long nextSequence = Math.max(1L, tag.getLong("nextSequence").orElse(0L));
        ListTag list = tag.getListOrEmpty("claims");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i).orElse(null);
            if (entry == null) {
                continue;
            }
            Claim claim = load(entry);
            if (claim != null) {
                claims.add(claim);
                nextSequence = Math.max(nextSequence, claim.sequence + 1L);
            }
        }
        nextSequenceOut[0] = nextSequence;
        return claims;
    }

    @Nullable
    private static Claim load(CompoundTag tag) {
        Scope scope = switch (tag.getString("scope").orElse("")) {
            case "DIMENSION" -> Scope.DIMENSION;
            case "PLAYER" -> Scope.PLAYER;
            default -> null;
        };
        Identifier dimension = ResourceIds.tryParse(tag.getString("dimension").orElse(""));
        WeatherType weather = WeatherType.parse(tag.getString("weather").orElse(""));
        if (scope == null || dimension == null || weather == null) {
            return null;
        }
        UUID player = null;
        String playerText = tag.getString("player").orElse(null);
        if (playerText != null && !playerText.isBlank()) {
            try {
                player = UUID.fromString(playerText);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        if (scope == Scope.PLAYER && player == null) {
            return null;
        }
        return new Claim(
                tag.getString("source").orElse(""),
                scope,
                dimension,
                player,
                weather,
                tag.getInt("priority").orElse(0),
                tag.getLong("expiresAt").orElse(-1L),
                tag.getLong("sequence").orElse(0L),
                tag.getBoolean("declarative").orElse(false)
        );
    }

    public static CompoundTag write(CompoundTag tag, List<Claim> claims, long nextSequence) {
        ListTag list = new ListTag();
        for (Claim claim : claims) {
            CompoundTag entry = new CompoundTag();
            entry.putString("source", claim.source);
            entry.putString("scope", claim.scope.name());
            entry.putString("dimension", claim.dimension.toString());
            if (claim.player != null) {
                entry.putString("player", claim.player.toString());
            }
            entry.putString("weather", claim.weather.id());
            entry.putInt("priority", claim.priority);
            entry.putLong("expiresAt", claim.expiresAt);
            entry.putLong("sequence", claim.sequence);
            entry.putBoolean("declarative", claim.declarative);
            list.addAndUnwrap(entry);
        }
        tag.put("claims", list);
        tag.putLong("nextSequence", nextSequence);
        return tag;
    }
}
