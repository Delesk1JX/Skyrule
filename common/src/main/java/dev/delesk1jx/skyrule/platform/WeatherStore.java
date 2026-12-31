package dev.delesk1jx.skyrule.platform;

import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.SequenceRun;
import java.util.List;

/**
 * Per-world claim storage. Each loader implements this on top of its own saved data class.
 */
public interface WeatherStore {
    List<Claim> claims();

    List<SequenceRun> sequences();

    long takeSequence();

    void markDirty();
}
