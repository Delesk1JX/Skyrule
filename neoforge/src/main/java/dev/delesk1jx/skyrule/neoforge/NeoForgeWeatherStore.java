package dev.delesk1jx.skyrule.neoforge;

import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.ClaimStorage;
import dev.delesk1jx.skyrule.core.SequenceRun;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

public final class NeoForgeWeatherStore extends SavedData implements WeatherStore {
    private static final String DATA_NAME = "skyrule_weather";

    private final List<Claim> claims = new ArrayList<>();
    private final List<SequenceRun> sequences = new ArrayList<>();
    private final Map<String, Map<String, Long>> cooldowns = new HashMap<>();
    private long nextSequence = 1L;

    private static NeoForgeWeatherStore create() {
        return new NeoForgeWeatherStore();
    }

    private static NeoForgeWeatherStore load(CompoundTag tag, HolderLookup.Provider registries) {
        NeoForgeWeatherStore store = new NeoForgeWeatherStore();
        long[] sequence = {1L};
        store.claims.addAll(ClaimStorage.read(tag, sequence));
        store.sequences.addAll(ClaimStorage.readSequences(tag));
        store.cooldowns.putAll(ClaimStorage.readCooldowns(tag));
        store.nextSequence = sequence[0];
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return ClaimStorage.writeCooldowns(ClaimStorage.writeSequences(ClaimStorage.write(tag, this.claims, this.nextSequence), this.sequences), this.cooldowns);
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

    public static NeoForgeWeatherStore get(net.minecraft.server.MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<NeoForgeWeatherStore>(NeoForgeWeatherStore::create, NeoForgeWeatherStore::load, null),
                DATA_NAME);
    }
}

