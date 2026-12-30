package dev.delesk.skyrule.platform;

import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Loader-specific values, paths and field access the shared code needs.
 */
public interface SkyrulePlatform {
    Path configDirectory();

    WeatherStore loadStore(MinecraftServer server);

    float rainLevel(Level level);

    float thunderLevel(Level level);

    void setRainLevel(Level level, float previous, float current);

    void setThunderLevel(Level level, float previous, float current);

    boolean personalWeather();

    int commandPermissionLevel();

    int scriptHandlerInstructionLimit();

    int scriptLoadInstructionLimit();

    int scriptMaxCallDepth();
}
