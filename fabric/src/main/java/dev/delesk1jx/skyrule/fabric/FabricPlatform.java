package dev.delesk1jx.skyrule.fabric;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.delesk1jx.skyrule.platform.SkyrulePlatform;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.Level;

public final class FabricPlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public dev.delesk1jx.skyrule.platform.WeatherStore loadStore(net.minecraft.server.MinecraftServer server) {
        return FabricWeatherStore.get(server);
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
        return FabricConfig.values().personalWeather;
    }

    @Override
    public String language() {
        return FabricConfig.values().language;
    }

    @Override
    public boolean strictReload() {
        return FabricConfig.values().strictReload;
    }

    @Override
    public boolean globalWeather() {
        return false;
    }

    @Override
    public int commandPermissionLevel() {
        return FabricConfig.values().commandPermissionLevel;
    }

    @Override
    public int scriptHandlerInstructionLimit() {
        return FabricConfig.values().scriptHandlerInstructionLimit;
    }

    @Override
    public int scriptLoadInstructionLimit() {
        return FabricConfig.values().scriptLoadInstructionLimit;
    }

    @Override
    public int scriptMaxCallDepth() {
        return FabricConfig.values().scriptMaxCallDepth;
    }
    @Override
    public boolean allowRuleCommands() {
        return FabricConfig.values().allowRuleCommands;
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

