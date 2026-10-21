//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.vk;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererTargetAccessor {
    @Accessor("mainRenderTarget")
    RenderTarget avel$getMainRenderTarget();

    @Mutable
    @Accessor("mainRenderTarget")
    void avel$setMainRenderTarget(RenderTarget target);
}
