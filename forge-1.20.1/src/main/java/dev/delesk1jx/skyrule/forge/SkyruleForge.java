package dev.delesk1jx.skyrule.forge;

import dev.delesk1jx.skyrule.Skyrule;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(Skyrule.MOD_ID)
public final class SkyruleForge {
    public SkyruleForge() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ForgeConfig.SPEC);
        MinecraftForge.EVENT_BUS.register(ForgeEvents.class);
    }
}
