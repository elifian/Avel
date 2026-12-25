//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.geometry;

import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Renderers that ignore the passed buffers and fetch the main source (GeckoLib armor) must still land in the shadow buffers during a shadow draw.
 */
@Mixin(RenderBuffers.class)
public abstract class RenderBuffersMixin {
    @Inject(method = "bufferSource", at = @At("HEAD"), cancellable = true)
    private void avel$redirectToShadowBuffers(CallbackInfoReturnable<MultiBufferSource.BufferSource> cir) {
        MultiBufferSource.BufferSource shadowBuffers = AvelShadowEntities.drawingBuffers();
        if (shadowBuffers != null) cir.setReturnValue(shadowBuffers);
    }
}
