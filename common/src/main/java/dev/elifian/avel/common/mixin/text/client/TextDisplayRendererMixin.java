//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.text.client;

import dev.elifian.avel.common.world.text.AvelTextMeshCache;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.TextDisplayRenderer.class)
public abstract class TextDisplayRendererMixin {
    private static final String RENDER_INNER = "renderInner(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/world/entity/Display$TextDisplay$TextRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V";

    @Inject(method = RENDER_INNER, at = @At("HEAD"))
    private void avel$beginTextDisplay(CallbackInfo ci) {
        AvelTextMeshCache.enterLines();
    }

    @Inject(method = RENDER_INNER, at = @At("RETURN"))
    private void avel$endTextDisplay(CallbackInfo ci) {
        AvelTextMeshCache.leave();
    }
}
