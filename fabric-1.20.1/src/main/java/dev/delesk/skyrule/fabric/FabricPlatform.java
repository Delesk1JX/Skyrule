package dev.delesk.skyrule.fabric;

import dev.delesk.skyrule.platform.SkyrulePlatform;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.Level;

public final class FabricPlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public dev.delesk.skyrule.platform.WeatherStore loadStore(net.minecraft.server.MinecraftServer server) {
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
    public boolean personalWeather() {
        return FabricConfig.values().personalWeather;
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
}
