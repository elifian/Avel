//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.lwjgl.lwjgl3.LWJGL3Service", remap = false)
abstract class LWJGL3ServiceMixin {
    @WrapOperation(method = "glDrawElements", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glDrawElements(IIIJ)V"), remap = false)
    private void avel$drawPatchesWhenTessellating(int mode, int count, int type, long indices, Operation<Void> glDrawElements) {
        glDrawElements.call(ChaosGlInterop.drawMode(mode), count, type, indices);
    }

    @Inject(method = {"glDrawArrays", "glDrawElements", "glDrawElementsBaseVertex", "glDrawElementsInstanced", "glMultiDrawElementsBaseVertex", "glMultiDrawElementsIndirect"}, at = @At("HEAD"), remap = false)
    private void avel$countDraw(CallbackInfo ci) {
        AvelRuntimeManager.get().profiler().countDraw();
    }
}
