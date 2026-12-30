package dev.delesk1jx.skyrule.neoforge.mixin;

import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void skyrule$holdWeather(CallbackInfo ci) {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine != null && engine.controlsDimension((ServerLevel) (Object) this)) {
            ci.cancel();
        }
    }
}
