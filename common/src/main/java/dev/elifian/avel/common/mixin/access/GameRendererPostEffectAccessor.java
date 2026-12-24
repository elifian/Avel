package dev.elifian.avel.common.mixin.access;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererPostEffectAccessor {
    @Accessor("effectActive")
    boolean avel$isEffectActive();
}
