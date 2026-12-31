package dev.delesk1jx.skyrule.platform;

import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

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

    /** Server-side language code for command messages, for example {@code en_us} or {@code ru_ru}. */
    String language();

    /** Keep the previous rules and defaults when a reload has errors. */
    boolean strictReload();

    /** True on versions where weather is one state for the whole server. */
    boolean globalWeather();

    /** Allow command actions in JSON rules and Server.command in scripts. */
    boolean allowRuleCommands();

    /**
     * Runs a command from a rule or script. Without asPlayer the server source runs at permission level 2 in the
     * given level; with asPlayer the player's own command source is used.
     */
    boolean runRuleCommand(ServerLevel level, @Nullable ServerPlayer player, String command, boolean asPlayer);

    int commandPermissionLevel();

    boolean hasPlayerPermission(ServerPlayer player, int level);

    boolean hasCommandPermission(CommandSourceStack source, int level);

    int scriptHandlerInstructionLimit();

    int scriptLoadInstructionLimit();

    int scriptMaxCallDepth();
}
