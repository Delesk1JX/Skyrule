package dev.delesk.skyrule.core;

import net.minecraft.resources.ResourceLocation;

public record DefaultSpec(String source, ResourceLocation dimension, WeatherType weather) {
}
