package dev.delesk.skyrule.neoforge.mixin;

import dev.delesk.skyrule.SkyruleRuntime;
import dev.delesk.skyrule.core.WeatherEngine;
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
