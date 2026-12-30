package dev.delesk1jx.skyrule.platform;

import java.util.ServiceLoader;

public final class Platform {
    private static final SkyrulePlatform INSTANCE = ServiceLoader.load(SkyrulePlatform.class)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No Skyrule platform implementation found"));

    private Platform() {
    }

    public static SkyrulePlatform get() {
        return INSTANCE;
    }
}
