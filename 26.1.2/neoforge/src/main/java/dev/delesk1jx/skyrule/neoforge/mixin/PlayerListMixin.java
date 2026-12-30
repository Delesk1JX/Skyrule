package dev.delesk1jx.skyrule.neoforge.mixin;

import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "sendLevelInfo(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At("TAIL"))
    private void skyrule$resyncViewAfterLevelInfo(ServerPlayer player, ServerLevel level, CallbackInfo ci) {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine != null) {
            engine.requestViewResync(player);
        }
    }

    @Inject(method = "broadcastAll(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/resources/ResourceKey;)V",
            at = @At("HEAD"), cancellable = true)
    private void skyrule$routeWeatherPacket(Packet<?> packet, ResourceKey<Level> dimension, CallbackInfo ci) {
        if (!(packet instanceof ClientboundGameEventPacket weatherPacket) || !WeatherEngine.isWeatherPacket(weatherPacket)) {
            return;
        }
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            return;
        }
        ServerLevel level = this.server.getLevel(dimension);
        if (level == null) {
            return;
        }
        if (engine.routeVanillaWeatherPacket(level, weatherPacket)) {
            ci.cancel();
        }
    }
}
