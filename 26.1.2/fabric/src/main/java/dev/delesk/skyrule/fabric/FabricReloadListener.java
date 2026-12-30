package dev.delesk.skyrule.fabric;

import dev.delesk.skyrule.Skyrule;
import dev.delesk.skyrule.SkyruleReloadListener;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.resources.Identifier;

public final class FabricReloadListener extends SkyruleReloadListener implements IdentifiableResourceReloadListener {
    @Override
    public Identifier getFabricId() {
        return Identifier.fromNamespaceAndPath(Skyrule.MOD_ID, "rules");
    }
}
