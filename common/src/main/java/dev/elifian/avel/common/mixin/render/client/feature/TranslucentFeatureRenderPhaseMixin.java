//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.feature.phase.TranslucentFeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.TranslucentSubmit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TranslucentFeatureRenderPhase.class)
abstract class TranslucentFeatureRenderPhaseMixin {
    @Inject(method = "submit", at = @At("HEAD"))
    private void avel$recordSubmitIds(TranslucentSubmit submit, CallbackInfo ci) {
        AvelMaterialIds.recordSubmit(submit);
    }
}
