package dev.delesk1jx.skyrule.neoforge;

import com.mojang.serialization.Codec;
import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.ClaimStorage;
import dev.delesk1jx.skyrule.core.SequenceRun;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class NeoForgeWeatherStore extends SavedData implements WeatherStore {
    private static final Codec<NeoForgeWeatherStore> CODEC = CompoundTag.CODEC.xmap(
            NeoForgeWeatherStore::fromTag, NeoForgeWeatherStore::toTag);

    public static final SavedDataType<NeoForgeWeatherStore> TYPE = new SavedDataType<NeoForgeWeatherStore>(
            Identifier.fromNamespaceAndPath("skyrule", "weather"), NeoForgeWeatherStore::new, CODEC, null);

    private final List<Claim> claims = new ArrayList<>();
    private final List<SequenceRun> sequences = new ArrayList<>();
    private final Map<String, Map<String, Long>> cooldowns = new HashMap<>();
    private long nextSequence = 1L;

    private static NeoForgeWeatherStore fromTag(CompoundTag tag) {
        NeoForgeWeatherStore store = new NeoForgeWeatherStore();
        long[] sequence = {1L};
        store.claims.addAll(ClaimStorage.read(tag, sequence));
        store.sequences.addAll(ClaimStorage.readSequences(tag));
        store.cooldowns.putAll(ClaimStorage.readCooldowns(tag));
        store.nextSequence = sequence[0];
        return store;
    }

    private CompoundTag toTag() {
        return ClaimStorage.writeCooldowns(ClaimStorage.writeSequences(ClaimStorage.write(new CompoundTag(), this.claims, this.nextSequence), this.sequences), this.cooldowns);
    }

    @Override
    public List<Claim> claims() {
        return this.claims;
    }

    @Override
    public List<SequenceRun> sequences() {
        return this.sequences;
    }

    @Override
    public Map<String, Map<String, Long>> cooldowns() {
        return this.cooldowns;
    }

    @Override
    public long takeSequence() {
        long sequence = this.nextSequence++;
        this.setDirty();
        return sequence;
    }

    @Override
    public void markDirty() {
        this.setDirty();
    }

    public static NeoForgeWeatherStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }
}

