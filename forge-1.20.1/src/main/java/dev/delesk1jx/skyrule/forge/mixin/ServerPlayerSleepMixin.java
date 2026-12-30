package dev.delesk1jx.skyrule.forge.mixin;

import com.mojang.datafixers.util.Either;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.GameEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSleepMixin {
    @Inject(method = "startSleepInBed", at = @At("RETURN"))
    private void skyrule$afterStartSleep(BlockPos pos, CallbackInfoReturnable<Either<Player.BedSleepingProblem, Unit>> cir) {
        Either<Player.BedSleepingProblem, Unit> result = cir.getReturnValue();
        if (result != null && result.left().isEmpty()) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.SLEEP, (ServerPlayer) (Object) this, "", ""));
        }
    }
}
