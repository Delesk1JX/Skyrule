package dev.delesk.skyrule.core;

import net.minecraft.resources.ResourceLocation;

/**
 * Resource id parsing. Kept in one place because the id class and its parse helpers differ between versions.
 */
public final class ResourceIds {
    private ResourceIds() {
    }

    public static ResourceLocation tryParse(String value) {
        return ResourceLocation.tryParse(value);
    }
}
