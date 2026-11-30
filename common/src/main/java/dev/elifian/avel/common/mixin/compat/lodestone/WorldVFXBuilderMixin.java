//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.lodestone;

import dev.elifian.avel.common.runtime.shadow.AvelShadowEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lodestone VFX (Malum motes) ignore the renderer's buffers and batch into Lodestone's deferred layer, which would mix shadow-pass vertices into the main view.
 */
@Pseudo
@Mixin(targets = "team.lodestar.lodestone.systems.rendering.VFXBuilders$WorldVFXBuilder", remap = false)
abstract class WorldVFXBuilderMixin {
    @Inject(method = "getBufferSource", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$redirectToShadowBuffers(CallbackInfoReturnable<MultiBufferSource> cir) {
        MultiBufferSource.BufferSource shadowBuffers = AvelShadowEntities.drawingBuffers();
        if (shadowBuffers != null) cir.setReturnValue(shadowBuffers);
    }
}
