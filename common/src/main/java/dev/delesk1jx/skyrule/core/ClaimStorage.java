package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * NBT layout for the saved claims. Shared by every loader's saved data wrapper.
 */
public final class ClaimStorage {
    private ClaimStorage() {
    }

    public static List<Claim> read(CompoundTag tag, long[] nextSequenceOut) {
        List<Claim> claims = new ArrayList<>();
        long nextSequence = Math.max(1L, tag.getLong("nextSequence"));
        ListTag list = tag.getList("claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Claim claim = Claim.load(list.getCompound(i));
            if (claim != null) {
                claims.add(claim);
                nextSequence = Math.max(nextSequence, claim.sequence + 1L);
            }
        }
        nextSequenceOut[0] = nextSequence;
        return claims;
    }

    public static CompoundTag write(CompoundTag tag, List<Claim> claims, long nextSequence) {
        ListTag list = new ListTag();
        for (Claim claim : claims) {
            list.add(claim.save());
        }
        tag.put("claims", list);
        tag.putLong("nextSequence", nextSequence);
        return tag;
    }

    public static List<SequenceRun> readSequences(CompoundTag tag) {
        List<SequenceRun> runs = new ArrayList<>();
        ListTag list = tag.getList("sequences", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            SequenceRun run = loadSequence(list.getCompound(i));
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
                entry.putUUID("player", run.player);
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
                steps.add(stepTag);
            }
            entry.put("steps", steps);
            list.add(entry);
        }
        tag.put("sequences", list);
        return tag;
    }

    public static Map<String, Map<String, Long>> readCooldowns(CompoundTag tag) {
        Map<String, Map<String, Long>> result = new HashMap<>();
        ListTag list = tag.getList("cooldowns", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String source = entry.getString("source");
            if (source.isBlank()) {
                continue;
            }
            Map<String, Long> entries = new HashMap<>();
            ListTag items = entry.getList("entries", Tag.TAG_COMPOUND);
            for (int j = 0; j < items.size(); j++) {
                CompoundTag item = items.getCompound(j);
                if (item.contains("key") && item.contains("time")) {
                    entries.put(item.getString("key"), item.getLong("time"));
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
                items.add(item);
            }
            if (items.isEmpty()) {
                continue;
            }
            entry.put("entries", items);
            list.add(entry);
        }
        tag.put("cooldowns", list);
        return tag;
    }

    private static SequenceRun loadSequence(CompoundTag tag) {
        String source = tag.getString("source");
        Scope scope = switch (tag.getString("scope")) {
            case "DIMENSION" -> Scope.DIMENSION;
            case "PLAYER" -> Scope.PLAYER;
            default -> null;
        };
        ResourceLocation dimension = ResourceIds.tryParse(tag.getString("dimension"));
        if (source == null || source.isBlank() || scope == null || dimension == null) {
            return null;
        }
        UUID player = null;
        if (tag.hasUUID("player")) {
            player = tag.getUUID("player");
        }
        if (scope == Scope.PLAYER && player == null) {
            return null;
        }
        List<SequenceStep> steps = new ArrayList<>();
        ListTag stepList = tag.getList("steps", Tag.TAG_COMPOUND);
        for (int i = 0; i < stepList.size(); i++) {
            CompoundTag stepTag = stepList.getCompound(i);
            WeatherType weather = WeatherType.parse(stepTag.getString("weather"));
            if (weather != null) {
                long duration = stepTag.contains("duration") ? stepTag.getLong("duration") : -1L;
                steps.add(new SequenceStep(weather, duration));
            }
        }
        if (steps.isEmpty()) {
            return null;
        }
        List<Integer> order = new ArrayList<>();
        int[] storedOrder = tag.contains("order") ? tag.getIntArray("order") : new int[0];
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
        int position = tag.contains("position") ? tag.getInt("position") : 0;
        position = Math.max(0, Math.min(order.size() - 1, position));
        return new SequenceRun(source, scope, dimension, player, tag.getInt("priority"), steps,
                tag.getBoolean("loop"), tag.getBoolean("random"), order, position, tag.getLong("stepEndsAt"));
    }
}
