//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.seibel.distanthorizons.lwjgl.lwjgl3.LWJGL3Service", remap = false)
abstract class LWJGL3ServiceMixin {
    @WrapOperation(method = "glDrawElements", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL11C;glDrawElements(IIIJ)V"), remap = false)
    private void avel$drawPatchesWhenTessellating(int mode, int count, int type, long indices,
            Operation<Void> glDrawElements) {
        glDrawElements.call(ChaosGlInterop.drawMode(mode), count, type, indices);
    }
}
