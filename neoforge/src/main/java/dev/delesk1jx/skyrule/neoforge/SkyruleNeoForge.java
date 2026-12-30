package dev.delesk1jx.skyrule.neoforge;

import dev.delesk1jx.skyrule.Skyrule;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Skyrule.MOD_ID)
public final class SkyruleNeoForge {
    public SkyruleNeoForge(IEventBus modBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, NeoForgeConfig.SPEC);
        NeoForge.EVENT_BUS.register(GameEvents.class);
    }
}
