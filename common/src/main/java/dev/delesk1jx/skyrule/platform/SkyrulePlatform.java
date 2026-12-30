package dev.delesk1jx.skyrule.platform;

import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Loader-specific and version-specific values, paths and game access the shared code needs.
 */
public interface SkyrulePlatform {
    Path configDirectory();

    WeatherStore loadStore(MinecraftServer server);

    float rainLevel(Level level);

    float thunderLevel(Level level);

    void setRainLevel(Level level, float previous, float current);

    void setThunderLevel(Level level, float previous, float current);

    // Weather is per dimension on older versions and one server-wide state in 26.1.2.
    ResourceLocation weatherKey(ResourceLocation dimension);

    boolean isRaining(Level level);

    boolean isThundering(Level level);

    void applyWeather(ServerLevel level, boolean raining, boolean thundering);

    boolean personalWeather();

    int commandPermissionLevel();

    boolean hasPlayerPermission(ServerPlayer player, int level);

    boolean hasCommandPermission(CommandSourceStack source, int level);

    int scriptHandlerInstructionLimit();

    int scriptLoadInstructionLimit();

    int scriptMaxCallDepth();
}
