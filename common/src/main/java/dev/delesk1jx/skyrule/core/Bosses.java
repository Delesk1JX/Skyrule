package dev.delesk1jx.skyrule.core;

import java.util.Set;

/** Built-in entity ids that count as bosses for boss_spawn and boss_death. */
public final class Bosses {
    private static final Set<String> IDS = Set.of(
            "minecraft:wither",
            "minecraft:ender_dragon",
            "minecraft:elder_guardian",
            "minecraft:warden"
    );

    private Bosses() {
    }

    public static boolean isBoss(String entityTypeId) {
        return IDS.contains(entityTypeId);
    }
}
