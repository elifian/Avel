package dev.elifian.chaoslumen.common.mixin.render.client.gl;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderStateShard.class)
abstract class RenderStateShardMixin {
    @Inject(method = "setupRenderState", at = @At("TAIL"))
    private void chaoslumen$beginRenderTypeEmission(CallbackInfo ci) {
        if ((Object) this instanceof RenderType renderType) {
            LumenMaterialIds.beginRenderType(renderType);
        }
    }

    @Inject(method = "clearRenderState", at = @At("HEAD"))
    private void chaoslumen$endRenderTypeEmission(CallbackInfo ci) {
        if ((Object) this instanceof RenderType) {
            LumenMaterialIds.endRenderType();
        }
    }
}
