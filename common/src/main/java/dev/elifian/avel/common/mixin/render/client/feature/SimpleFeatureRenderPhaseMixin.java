//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.feature;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SimpleFeatureRenderPhase.class)
abstract class SimpleFeatureRenderPhaseMixin {
    @Inject(method = "submit", at = @At("HEAD"))
    private void avel$recordSubmitIds(SubmitNode submit, CallbackInfo ci) {
        AvelMaterialIds.recordSubmit(submit);
    }
}
