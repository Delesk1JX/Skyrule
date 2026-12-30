package dev.delesk.skyrule;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(Skyrule.MOD_ID)
public final class Skyrule {
    public static final String MOD_ID = "skyrule";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Skyrule(IEventBus modBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, SkyruleConfig.SPEC);
        NeoForge.EVENT_BUS.register(GameEvents.class);
    }
}
