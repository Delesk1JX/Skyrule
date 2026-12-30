package dev.delesk.skyrule.fabric;

import dev.delesk.skyrule.Skyrule;
import dev.delesk.skyrule.SkyruleReloadListener;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.resources.ResourceLocation;

public final class FabricReloadListener extends SkyruleReloadListener implements IdentifiableResourceReloadListener {
    @Override
    public ResourceLocation getFabricId() {
        return new ResourceLocation(Skyrule.MOD_ID, "rules");
    }
}
