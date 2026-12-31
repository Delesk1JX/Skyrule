package dev.delesk1jx.skyrule.neoforge;

import dev.delesk1jx.skyrule.core.WeatherEngine;
import dev.delesk1jx.skyrule.platform.SkyrulePlatform;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

public final class NeoForgePlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public WeatherStore loadStore(MinecraftServer server) {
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

    // 26.1.2 keeps one weather state on the server, so every dimension shares it.
    @Override
    public Identifier weatherKey(Identifier dimension) {
        return WeatherEngine.OVERWORLD;
    }

    @Override
    public boolean isRaining(Level level) {
        return level instanceof ServerLevel serverLevel && serverLevel.getServer().getWeatherData().isRaining();
    }

    @Override
    public boolean isThundering(Level level) {
        return level instanceof ServerLevel serverLevel && serverLevel.getServer().getWeatherData().isThundering();
    }

    @Override
    public void applyWeather(ServerLevel level, boolean raining, boolean thundering) {
        level.getServer().setWeatherParameters(0, 0, raining, thundering);
    }

    @Override
    public boolean personalWeather() {
        return NeoForgeJsonConfig.values().personalWeather;
    }

    @Override
    public String language() {
        return NeoForgeJsonConfig.values().language;
    }

    @Override
    public boolean strictReload() {
        return NeoForgeJsonConfig.values().strictReload;
    }

    @Override
    public boolean globalWeather() {
        return true;
    }

    @Override
    public int commandPermissionLevel() {
        return NeoForgeJsonConfig.values().commandPermissionLevel;
    }

    @Override
    public boolean hasPlayerPermission(ServerPlayer player, int level) {
        return level <= 0 || player.permissions().hasPermission(permission(level));
    }

    @Override
    public boolean hasCommandPermission(CommandSourceStack source, int level) {
        return level <= 0 || source.permissions().hasPermission(permission(level));
    }

    private static Permission permission(int level) {
        return switch (level) {
            case 1 -> Permissions.COMMANDS_MODERATOR;
            case 2 -> Permissions.COMMANDS_GAMEMASTER;
            case 3 -> Permissions.COMMANDS_ADMIN;
            default -> Permissions.COMMANDS_OWNER;
        };
    }

    @Override
    public int scriptHandlerInstructionLimit() {
        return NeoForgeJsonConfig.values().scriptHandlerInstructionLimit;
    }

    @Override
    public int scriptLoadInstructionLimit() {
        return NeoForgeJsonConfig.values().scriptLoadInstructionLimit;
    }

    @Override
    public int scriptMaxCallDepth() {
        return NeoForgeJsonConfig.values().scriptMaxCallDepth;
    }
    @Override
    public boolean allowRuleCommands() {
        return NeoForgeJsonConfig.values().allowRuleCommands;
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
                .withPermission(LevelBasedPermissionSet.GAMEMASTER);
        level.getServer().getCommands().performPrefixedCommand(source, command);
        return true;
    }
}

