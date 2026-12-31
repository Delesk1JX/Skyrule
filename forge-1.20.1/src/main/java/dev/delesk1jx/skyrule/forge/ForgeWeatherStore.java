package dev.delesk1jx.skyrule.forge;

import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.ClaimStorage;
import dev.delesk1jx.skyrule.core.SequenceRun;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

public final class ForgeWeatherStore extends SavedData implements WeatherStore {
    private static final String DATA_NAME = "skyrule_weather";

    private final List<Claim> claims = new ArrayList<>();
    private final List<SequenceRun> sequences = new ArrayList<>();
    private long nextSequence = 1L;

    private static ForgeWeatherStore create() {
        return new ForgeWeatherStore();
    }

    private static ForgeWeatherStore load(CompoundTag tag) {
        ForgeWeatherStore store = new ForgeWeatherStore();
        long[] sequence = {1L};
        store.claims.addAll(ClaimStorage.read(tag, sequence));
        store.sequences.addAll(ClaimStorage.readSequences(tag));
        store.nextSequence = sequence[0];
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        return ClaimStorage.writeSequences(ClaimStorage.write(tag, this.claims, this.nextSequence), this.sequences);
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
    public long takeSequence() {
        long sequence = this.nextSequence++;
        this.setDirty();
        return sequence;
    }

    @Override
    public void markDirty() {
        this.setDirty();
    }

    public static ForgeWeatherStore get(net.minecraft.server.MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ForgeWeatherStore::load, ForgeWeatherStore::create, DATA_NAME);
    }
}
