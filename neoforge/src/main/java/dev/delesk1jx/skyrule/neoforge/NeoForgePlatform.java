package dev.delesk1jx.skyrule.neoforge;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.delesk1jx.skyrule.platform.SkyrulePlatform;
import java.nio.file.Path;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLPaths;

public final class NeoForgePlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public dev.delesk1jx.skyrule.platform.WeatherStore loadStore(net.minecraft.server.MinecraftServer server) {
        return NeoForgeWeatherStore.get(server);
    }

    @Override
    public float rainLevel(Level level) {
        return level.rainLevel;
    }

    @Override
    public float thunderLevel(Level level) {
        return level.thunderLevel;
    }

    @Override
    public void setRainLevel(Level level, float previous, float current) {
        level.oRainLevel = previous;
        level.rainLevel = current;
    }

    @Override
    public void setThunderLevel(Level level, float previous, float current) {
        level.oThunderLevel = previous;
        level.thunderLevel = current;
    }

    @Override
    public net.minecraft.resources.ResourceLocation weatherKey(net.minecraft.resources.ResourceLocation dimension) {
        return dimension;
    }

    @Override
    public boolean isRaining(Level level) {
        return level.getLevelData().isRaining();
    }

    @Override
    public boolean isThundering(Level level) {
        return level.getLevelData().isThundering();
    }

    @Override
    public void applyWeather(net.minecraft.server.level.ServerLevel level, boolean raining, boolean thundering) {
        level.setWeatherParameters(0, 0, raining, thundering);
    }

    @Override
    public boolean hasPlayerPermission(net.minecraft.server.level.ServerPlayer player, int level) {
        return player.hasPermissions(level);
    }

    @Override
    public boolean hasCommandPermission(net.minecraft.commands.CommandSourceStack source, int level) {
        return source.hasPermission(level);
    }

    @Override
    public boolean personalWeather() {
        return NeoForgeConfig.PERSONAL_WEATHER.get();
    }

    @Override
    public String language() {
        return NeoForgeConfig.LANGUAGE.get();
    }

    @Override
    public boolean strictReload() {
        return NeoForgeConfig.STRICT_RELOAD.get();
    }

    @Override
    public boolean globalWeather() {
        return false;
    }

    @Override
    public int commandPermissionLevel() {
        return NeoForgeConfig.COMMAND_PERMISSION_LEVEL.get();
    }

    @Override
    public int scriptHandlerInstructionLimit() {
        return NeoForgeConfig.SCRIPT_HANDLER_INSTRUCTIONS.get();
    }

    @Override
    public int scriptLoadInstructionLimit() {
        return NeoForgeConfig.SCRIPT_LOAD_INSTRUCTIONS.get();
    }

    @Override
    public int scriptMaxCallDepth() {
        return NeoForgeConfig.SCRIPT_STACK_DEPTH.get();
    }
    @Override
    public boolean allowRuleCommands() {
        return NeoForgeConfig.ALLOW_RULE_COMMANDS.get();
    }

    @Override
    public boolean runRuleCommand(ServerLevel level, @Nullable ServerPlayer player, String command, boolean asPlayer) {
        if (asPlayer) {
            if (player == null) {
                return false;
            }
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
            return true;
        }
        CommandSourceStack source = level.getServer().createCommandSourceStack()
                .withLevel(level)
                .withPermission(2);
        level.getServer().getCommands().performPrefixedCommand(source, command);
        return true;
    }
}

