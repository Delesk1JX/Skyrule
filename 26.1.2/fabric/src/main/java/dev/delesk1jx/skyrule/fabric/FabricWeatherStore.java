package dev.delesk1jx.skyrule.fabric;

import com.mojang.serialization.Codec;
import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.ClaimStorage;
import dev.delesk1jx.skyrule.core.SequenceRun;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class FabricWeatherStore extends SavedData implements WeatherStore {
    private static final Codec<FabricWeatherStore> CODEC = CompoundTag.CODEC.xmap(
            FabricWeatherStore::fromTag, FabricWeatherStore::toTag);

    public static final SavedDataType<FabricWeatherStore> TYPE = new SavedDataType<FabricWeatherStore>(
            Identifier.fromNamespaceAndPath("skyrule", "weather"), FabricWeatherStore::new, CODEC, null);

    private final List<Claim> claims = new ArrayList<>();
    private final List<SequenceRun> sequences = new ArrayList<>();
    private long nextSequence = 1L;

    private static FabricWeatherStore fromTag(CompoundTag tag) {
        FabricWeatherStore store = new FabricWeatherStore();
        long[] sequence = {1L};
        store.claims.addAll(ClaimStorage.read(tag, sequence));
        store.sequences.addAll(ClaimStorage.readSequences(tag));
        store.nextSequence = sequence[0];
        return store;
    }

    private CompoundTag toTag() {
        return ClaimStorage.writeSequences(ClaimStorage.write(new CompoundTag(), this.claims, this.nextSequence), this.sequences);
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

    public static FabricWeatherStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }
}
