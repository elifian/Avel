package dev.elifian.chaoslumen.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslib.common.engine.gpu.gl.ChaosGlInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

//#if MC >= 1.21.1
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList", remap = false)
//#else
//$$ @Mixin(targets = "me.jellysquid.mods.sodium.client.gl.device.GLRenderDevice$ImmediateDrawCommandList",
        //$$ remap = false)
//#endif
abstract class ImmediateDrawCommandListMixin {
    @ModifyExpressionValue(method = "multiDrawElementsBaseVertex", at = @At(value = "INVOKE",
//#if MC >= 1.21.1
            target = "Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlPrimitiveType;getId()I"), remap = false)
//#else
            //$$ target = "Lme/jellysquid/mods/sodium/client/gl/tessellation/GlPrimitiveType;getId()I"), remap = false)
//#endif
    private int chaosLumen$drawPatchesWhenTessellating(int mode) {
        return ChaosGlInterop.drawMode(mode);
    }
}
