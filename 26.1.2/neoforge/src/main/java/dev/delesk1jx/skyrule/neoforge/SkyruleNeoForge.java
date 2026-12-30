package dev.delesk1jx.skyrule.neoforge;

import dev.delesk1jx.skyrule.Skyrule;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(Skyrule.MOD_ID)
public final class SkyruleNeoForge {
    public SkyruleNeoForge() {
        NeoForgeJsonConfig.load();
        NeoForge.EVENT_BUS.register(GameEvents.class);
    }
}
