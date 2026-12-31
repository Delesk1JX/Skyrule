package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
                tag.getBoolean("declarative").orElse(false),
                tag.getString("id").orElse(null),
                tag.getLong("transitionTicks").orElse(0L)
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
            if (claim.id != null) {
                entry.putString("id", claim.id);
            }
            if (claim.transitionTicks > 0L) {
                entry.putLong("transitionTicks", claim.transitionTicks);
            }
            list.addAndUnwrap(entry);
        }
        tag.put("claims", list);
        tag.putLong("nextSequence", nextSequence);
        return tag;
    }

    public static List<SequenceRun> readSequences(CompoundTag tag) {
        List<SequenceRun> runs = new ArrayList<>();
        ListTag list = tag.getListOrEmpty("sequences");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i).orElse(null);
            if (entry == null) {
                continue;
            }
            SequenceRun run = loadSequence(entry);
            if (run != null) {
                runs.add(run);
            }
        }
        return runs;
    }

    public static CompoundTag writeSequences(CompoundTag tag, List<SequenceRun> sequences) {
        ListTag list = new ListTag();
        for (SequenceRun run : sequences) {
            CompoundTag entry = new CompoundTag();
            entry.putString("source", run.source);
            entry.putString("scope", run.scope.name());
            entry.putString("dimension", run.dimension.toString());
            if (run.player != null) {
                entry.putString("player", run.player.toString());
            }
            entry.putInt("priority", run.priority);
            entry.putBoolean("loop", run.loop);
            entry.putBoolean("random", run.random);
            entry.putInt("position", run.position);
            entry.putLong("stepEndsAt", run.stepEndsAt);
            int[] order = new int[run.order.size()];
            for (int index = 0; index < order.length; index++) {
                order[index] = run.order.get(index);
            }
            entry.putIntArray("order", order);
            ListTag steps = new ListTag();
            for (SequenceStep step : run.steps) {
                CompoundTag stepTag = new CompoundTag();
                stepTag.putString("weather", step.weather().id());
                stepTag.putLong("duration", step.durationTicks());
                steps.addAndUnwrap(stepTag);
            }
            entry.put("steps", steps);
            list.addAndUnwrap(entry);
        }
        tag.put("sequences", list);
        return tag;
    }

    public static Map<String, Map<String, Long>> readCooldowns(CompoundTag tag) {
        Map<String, Map<String, Long>> result = new HashMap<>();
        ListTag list = tag.getListOrEmpty("cooldowns");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i).orElse(null);
            if (entry == null) {
                continue;
            }
            String source = entry.getString("source").orElse("");
            if (source.isBlank()) {
                continue;
            }
            Map<String, Long> entries = new HashMap<>();
            ListTag items = entry.getListOrEmpty("entries");
            for (int j = 0; j < items.size(); j++) {
                CompoundTag item = items.getCompound(j).orElse(null);
                if (item == null) {
                    continue;
                }
                String key = item.getString("key").orElse(null);
                Long time = item.getLong("time").orElse(null);
                if (key != null && time != null) {
                    entries.put(key, time);
                }
            }
            if (!entries.isEmpty()) {
                result.put(source, entries);
            }
        }
        return result;
    }

    public static CompoundTag writeCooldowns(CompoundTag tag, Map<String, Map<String, Long>> cooldowns) {
        ListTag list = new ListTag();
        List<Map.Entry<String, Map<String, Long>>> sources = new ArrayList<>(cooldowns.entrySet());
        sources.sort(Comparator.comparing(Map.Entry::getKey));
        for (Map.Entry<String, Map<String, Long>> source : sources) {
            Map<String, Long> entries = source.getValue();
            if (source.getKey().isBlank() || entries == null || entries.isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putString("source", source.getKey());
            ListTag items = new ListTag();
            List<Map.Entry<String, Long>> keys = new ArrayList<>(entries.entrySet());
            keys.sort(Comparator.comparing(Map.Entry::getKey));
            for (Map.Entry<String, Long> key : keys) {
                if (key.getValue() == null) {
                    continue;
                }
                CompoundTag item = new CompoundTag();
                item.putString("key", key.getKey());
                item.putLong("time", key.getValue());
                items.addAndUnwrap(item);
            }
            if (items.isEmpty()) {
                continue;
            }
            entry.put("entries", items);
            list.addAndUnwrap(entry);
        }
        tag.put("cooldowns", list);
        return tag;
    }

    @Nullable
    private static SequenceRun loadSequence(CompoundTag tag) {
        String source = tag.getString("source").orElse("");
        Scope scope = switch (tag.getString("scope").orElse("")) {
            case "DIMENSION" -> Scope.DIMENSION;
            case "PLAYER" -> Scope.PLAYER;
            default -> null;
        };
        Identifier dimension = ResourceIds.tryParse(tag.getString("dimension").orElse(""));
        if (source.isBlank() || scope == null || dimension == null) {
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
        List<SequenceStep> steps = new ArrayList<>();
        ListTag stepList = tag.getListOrEmpty("steps");
        for (int i = 0; i < stepList.size(); i++) {
            CompoundTag stepTag = stepList.getCompound(i).orElse(null);
            if (stepTag == null) {
                continue;
            }
            WeatherType weather = WeatherType.parse(stepTag.getString("weather").orElse(""));
            if (weather != null) {
                long duration = stepTag.getLong("duration").orElse(-1L);
                steps.add(new SequenceStep(weather, duration));
            }
        }
        if (steps.isEmpty()) {
            return null;
        }
        List<Integer> order = new ArrayList<>();
        int[] storedOrder = tag.getIntArray("order").orElse(new int[0]);
        if (storedOrder.length == steps.size()) {
            for (int value : storedOrder) {
                if (value < 0 || value >= steps.size()) {
                    order.clear();
                    break;
                }
                order.add(value);
            }
        }
        if (order.isEmpty()) {
            for (int i = 0; i < steps.size(); i++) {
                order.add(i);
            }
        }
        int position = tag.getInt("position").orElse(0);
        position = Math.max(0, Math.min(order.size() - 1, position));
        return new SequenceRun(source, scope, dimension, player, tag.getInt("priority").orElse(0), steps,
                tag.getBoolean("loop").orElse(false), tag.getBoolean("random").orElse(false), order, position,
                tag.getLong("stepEndsAt").orElse(-1L));
    }
}
