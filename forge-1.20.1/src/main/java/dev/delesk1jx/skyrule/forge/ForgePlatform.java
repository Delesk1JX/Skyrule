package dev.delesk1jx.skyrule.forge;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.delesk1jx.skyrule.forge.mixin.LevelAccessorMixin;
import dev.delesk1jx.skyrule.platform.SkyrulePlatform;
import dev.delesk1jx.skyrule.platform.WeatherStore;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ForgePlatform implements SkyrulePlatform {
    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public WeatherStore loadStore(MinecraftServer server) {
        return ForgeWeatherStore.get(server);
    }

    @Override
    public float rainLevel(Level level) {
        return ((LevelAccessorMixin) level).skyrule$rainLevel();
    }

    @Override
    public float thunderLevel(Level level) {
        return ((LevelAccessorMixin) level).skyrule$thunderLevel();
    }

    @Override
    public void setRainLevel(Level level, float previous, float current) {
        LevelAccessorMixin accessor = (LevelAccessorMixin) level;
        accessor.skyrule$setPreviousRainLevel(previous);
        accessor.skyrule$setRainLevel(current);
    }

    @Override
    public void setThunderLevel(Level level, float previous, float current) {
        LevelAccessorMixin accessor = (LevelAccessorMixin) level;
        accessor.skyrule$setPreviousThunderLevel(previous);
        accessor.skyrule$setThunderLevel(current);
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
        return ForgeConfig.PERSONAL_WEATHER.get();
    }

    @Override
    public String language() {
        return ForgeConfig.LANGUAGE.get();
    }

    @Override
    public boolean strictReload() {
        return ForgeConfig.STRICT_RELOAD.get();
    }

    @Override
    public boolean globalWeather() {
        return false;
    }

    @Override
    public int commandPermissionLevel() {
        return ForgeConfig.COMMAND_PERMISSION_LEVEL.get();
    }

    @Override
    public int scriptHandlerInstructionLimit() {
        return ForgeConfig.SCRIPT_HANDLER_INSTRUCTIONS.get();
    }

    @Override
    public int scriptLoadInstructionLimit() {
        return ForgeConfig.SCRIPT_LOAD_INSTRUCTIONS.get();
    }

    @Override
    public int scriptMaxCallDepth() {
        return ForgeConfig.SCRIPT_STACK_DEPTH.get();
    }
    @Override
    public boolean allowRuleCommands() {
        return ForgeConfig.ALLOW_RULE_COMMANDS.get();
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

