package dev.elifian.chaoslumen.common.mixin.compat.distanthorizons;

import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "com.seibel.distanthorizons.lwjgl.lwjgl3.LWJGL3Service", remap = false)
abstract class LWJGL3ServiceMixin {
    @ModifyArg(method = "glDrawElements", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL11C;glDrawElements(IIIJ)V"), index = 0, remap = false)
    private int chaosLumen$drawPatchesWhenTessellating(int mode) {
        return ChaosGlInterop.drawMode(mode);
    }
}
