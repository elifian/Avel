package dev.elifian.chaoslumen.common.mixin.post.client;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererPostEffectAccessor {
    @Accessor("effectActive")
    boolean chaoslumen$isEffectActive();
}
