//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//#if MC >= 1.21.1
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList", remap = false)
//#else
//$$ @Mixin(targets = "me.jellysquid.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList", remap = false)
//#endif
abstract class ImmediateDrawCommandListMixin {

    @ModifyExpressionValue(method = "multiDrawElementsBaseVertex", at = @At(value = "INVOKE", target = PRIMITIVE_TYPE_ID), remap = false)
    private int avel$drawPatchesWhenTessellating(int mode) {
        return ChaosGlInterop.drawMode(mode);
    }

    @Inject(method = "multiDrawElementsBaseVertex", at = @At("HEAD"), remap = false)
    private void avel$countDraw(CallbackInfo ci) {
        AvelRuntimeManager.get().profiler().countDraw();
    }

//#if MC >= 1.21.1
    private static final String PRIMITIVE_TYPE_ID = "Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlPrimitiveType;getId()I";
//#else
    //$$ private static final String PRIMITIVE_TYPE_ID = "Lme/jellysquid/mods/sodium/client/gl/tessellation/GlPrimitiveType;getId()I";
//#endif
}
