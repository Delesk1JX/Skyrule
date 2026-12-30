package dev.delesk1jx.skyrule.fabric.mixin;

import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.GameEvent;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
    @Shadow
    @Final
    private ServerPlayer player;

    @Shadow
    private AdvancementProgress getOrStartProgress(Advancement advancement) {
        throw new AssertionError();
    }

    @Unique
    private boolean skyrule$wasDone;

    @Inject(method = "award", at = @At("HEAD"))
    private void skyrule$beforeAward(Advancement advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        this.skyrule$wasDone = this.getOrStartProgress(advancement).isDone();
    }

    @Inject(method = "award", at = @At("RETURN"))
    private void skyrule$afterAward(Advancement advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (!this.skyrule$wasDone && this.getOrStartProgress(advancement).isDone()) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.ADVANCEMENT, this.player, advancement.getId().toString(), ""));
        }
    }
}
