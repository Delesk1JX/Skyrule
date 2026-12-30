package dev.delesk1jx.skyrule.core;

import net.minecraft.resources.Identifier;

public final class ResourceIds {
    private ResourceIds() {
    }

    public static Identifier tryParse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Identifier.parse(value);
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
