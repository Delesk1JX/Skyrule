package dev.delesk1jx.skyrule.fabric.mixin;

import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.Bosses;
import dev.delesk1jx.skyrule.core.GameEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fires boss_spawn for newly added entities, not for entities loaded from disk with a chunk. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSpawnMixin {
    @Inject(method = "addFreshEntity", at = @At("RETURN"))
    private void skyrule$bossSpawn(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValue()) {
            return;
        }
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        if (Bosses.isBoss(id)) {
            ServerLevel level = (ServerLevel) (Object) this;
            SkyruleRuntime.dispatch(GameEvent.world(GameEvent.Type.BOSS_SPAWN, level.dimension().identifier(), id, ""));
        }
    }
}
