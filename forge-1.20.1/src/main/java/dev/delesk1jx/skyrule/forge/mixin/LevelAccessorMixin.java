package dev.delesk1jx.skyrule.forge.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Level.class)
public interface LevelAccessorMixin {
    @Accessor("rainLevel")
    float skyrule$rainLevel();

    @Accessor("rainLevel")
    void skyrule$setRainLevel(float value);

    @Accessor("oRainLevel")
    void skyrule$setPreviousRainLevel(float value);

    @Accessor("thunderLevel")
    float skyrule$thunderLevel();

    @Accessor("thunderLevel")
    void skyrule$setThunderLevel(float value);

    @Accessor("oThunderLevel")
    void skyrule$setPreviousThunderLevel(float value);
}
