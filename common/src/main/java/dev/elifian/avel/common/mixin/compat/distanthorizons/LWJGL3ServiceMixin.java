//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.lwjgl.lwjgl3.LWJGL3Service", remap = false)
abstract class LWJGL3ServiceMixin {
    @ModifyArg(method = "glDrawElements", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glDrawElements(IIIJ)V"), index = 0, remap = false)
    private int avel$drawPatchesWhenTessellating(int mode) {
        return ChaosGlInterop.drawMode(mode);
    }

    @Inject(method = {"glDrawArrays", "glDrawElements", "glDrawElementsBaseVertex", "glDrawElementsInstanced", "glMultiDrawElementsBaseVertex", "glMultiDrawElementsIndirect"}, at = @At("HEAD"), remap = false)
    private void avel$countDraw(CallbackInfo ci) {
        AvelRuntimeManager.get().profiler().countDraw();
    }
}
