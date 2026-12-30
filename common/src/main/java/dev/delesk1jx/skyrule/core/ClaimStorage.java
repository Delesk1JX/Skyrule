package dev.delesk1jx.skyrule.core;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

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
}
