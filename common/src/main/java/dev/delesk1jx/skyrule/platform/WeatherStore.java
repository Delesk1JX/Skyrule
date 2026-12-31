package dev.delesk1jx.skyrule.platform;

import dev.delesk1jx.skyrule.core.Claim;
import dev.delesk1jx.skyrule.core.SequenceRun;
import java.util.List;
import java.util.Map;

/**
 * Per-world claim storage. Each loader implements this on top of its own saved data class.
 */
public interface WeatherStore {
    List<Claim> claims();

    List<SequenceRun> sequences();

    /** Saved cooldowns: rule source -> cooldown key -> last fired game time. */
    Map<String, Map<String, Long>> cooldowns();

    long takeSequence();

    void markDirty();
}
