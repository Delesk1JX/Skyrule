package dev.delesk1jx.skyrule.fabric;

import dev.delesk1jx.skyrule.Skyrule;
import dev.delesk1jx.skyrule.SkyruleCommands;
import dev.delesk1jx.skyrule.SkyruleRuntime;
import dev.delesk1jx.skyrule.core.Bosses;
import dev.delesk1jx.skyrule.core.GameEvent;
import dev.delesk1jx.skyrule.core.WeatherEngine;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

public final class SkyruleFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricConfig.load();

        // SERVER_STARTING fires before the worlds are loaded on Fabric, so the engine starts on SERVER_STARTED.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            SkyruleRuntime.prepare(server);
            SkyruleRuntime.startEngine();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SkyruleRuntime.stop());
        ServerTickEvents.END_SERVER_TICK.register(SkyruleFabric::onEndTick);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> SkyruleCommands.register(dispatcher));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new FabricReloadListener());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.JOIN, handler.player, "", "")));
        ServerLivingEntityEvents.AFTER_DEATH.register(SkyruleFabric::onDeath);
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.RESPAWN, newPlayer, "", "")));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                SkyruleRuntime.dispatch(GameEvent.dimensionChange(player, origin.dimension().location(), destination.dimension().location())));
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                SkyruleRuntime.dispatch(GameEvent.blockBreak(serverPlayer, blockId));
            }
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (world instanceof ServerLevel && player instanceof ServerPlayer serverPlayer
                    && hand == InteractionHand.MAIN_HAND && !stack.isEmpty()) {
                String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                SkyruleRuntime.dispatch(GameEvent.itemUse(serverPlayer, itemId));
            }
            return InteractionResultHolder.pass(stack);
        });
    }

    private static void onDeath(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        ResourceLocation dimension = entity.level().dimension().location();
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer player ? player : null;
        if (entity instanceof ServerPlayer victim) {
            SkyruleRuntime.dispatch(GameEvent.of(GameEvent.Type.DEATH, victim, "", source.getMsgId()));
            if (killer != null && killer != victim) {
                SkyruleRuntime.dispatch(GameEvent.kill(GameEvent.Type.PLAYER_KILL, killer, dimension,
                        victim.getScoreboardName(), source.getMsgId()));
            }
            return;
        }
        String victimId = entityId(entity);
        if (Bosses.isBoss(victimId)) {
            SkyruleRuntime.dispatch(GameEvent.kill(GameEvent.Type.BOSS_DEATH, killer, dimension, victimId, source.getMsgId()));
        }
        if (killer != null) {
            SkyruleRuntime.dispatch(GameEvent.kill(GameEvent.Type.MOB_KILL, killer, dimension, victimId, source.getMsgId()));
        }
    }

    private static String entityId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    private static void onEndTick(MinecraftServer server) {
        WeatherEngine engine = SkyruleRuntime.engine();
        if (engine == null) {
            return;
        }
        try {
            engine.tick();
        } catch (RuntimeException exception) {
            Skyrule.LOGGER.error("[Skyrule] Weather tick failed", exception);
        }
    }
}
