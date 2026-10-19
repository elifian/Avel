//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderStateShard.class)
abstract class RenderStateShardMixin {
    @Inject(method = "setupRenderState", at = @At("TAIL"))
    private void avel$beginRenderTypeEmission(CallbackInfo ci) {
        if ((Object) this instanceof RenderType renderType) {
            AvelMaterialIds.beginRenderType(renderType);
        }
    }

    @Inject(method = "clearRenderState", at = @At("HEAD"))
    private void avel$endRenderTypeEmission(CallbackInfo ci) {
        if ((Object) this instanceof RenderType) {
            AvelMaterialIds.endRenderType();
        }
    }
}
