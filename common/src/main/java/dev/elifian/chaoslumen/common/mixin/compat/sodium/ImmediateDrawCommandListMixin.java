package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

//#if MC >= 1.21.1
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList", remap = false)
//#else
//$$ @Mixin(targets = "me.jellysquid.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList", remap = false)
//#endif
abstract class ImmediateDrawCommandListMixin {
    @ModifyArg(method = "multiDrawElementsBaseVertex", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL32C;nglMultiDrawElementsBaseVertex(IJIJIJ)V"), index = 0, remap = false)
    private int chaosLumen$drawPatchesWhenTessellating(int mode) {
        return ChaosGlInterop.drawMode(mode);
    }
}
