package dev.delesk.skyrule.core;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

public final class WeatherSavedData extends SavedData {
    private static final String DATA_NAME = "skyrule_weather";

    private final List<Claim> claims = new ArrayList<>();
    private long nextSequence = 1L;

    public static WeatherSavedData create() {
        return new WeatherSavedData();
    }

    public static WeatherSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        WeatherSavedData data = new WeatherSavedData();
        data.nextSequence = Math.max(1L, tag.getLong("nextSequence"));
        ListTag list = tag.getList("claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Claim claim = Claim.load(list.getCompound(i));
            if (claim != null) {
                data.claims.add(claim);
                data.nextSequence = Math.max(data.nextSequence, claim.sequence + 1L);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Claim claim : this.claims) {
            list.add(claim.save());
        }
        tag.put("claims", list);
        tag.putLong("nextSequence", this.nextSequence);
        return tag;
    }

    public static String dataName() {
        return DATA_NAME;
    }

    public List<Claim> claims() {
        return this.claims;
    }

    public long takeSequence() {
        long sequence = this.nextSequence++;
        this.setDirty();
        return sequence;
    }
}
