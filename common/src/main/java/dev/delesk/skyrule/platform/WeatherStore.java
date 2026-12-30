package dev.delesk.skyrule.platform;

import dev.delesk.skyrule.core.Claim;
import java.util.List;

/**
 * Per-world claim storage. Each loader implements this on top of its own saved data class.
 */
public interface WeatherStore {
    List<Claim> claims();

    long takeSequence();

    void markDirty();
}
