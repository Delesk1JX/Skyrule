package dev.delesk.skyrule.neoforge;

import dev.delesk.skyrule.platform.SkyrulePlatform;
import java.nio.file.Path;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLPaths;

public final class NeoForgePlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public dev.delesk.skyrule.platform.WeatherStore loadStore(net.minecraft.server.MinecraftServer server) {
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
    public boolean personalWeather() {
        return NeoForgeConfig.PERSONAL_WEATHER.get();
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
}
