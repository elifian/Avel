package dev.elifian.chaoslumen.common.mixin.compat.indigo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.compat.indigo.LumenIndigoShading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractBlockRenderContext", remap = false)
abstract class AbstractBlockRenderContextMixin {
    @WrapOperation(method = { "shadeQuad", "shadeFlatQuad" }, at = @At(value = "INVOKE",
            target = "Lnet/fabricmc/fabric/impl/client/indigo/renderer/helper/ColorHelper;multiplyRGB(IF)I",
            remap = false), require = 0, remap = false)
    private int chaosLumen$shadeVertexColor(int color, float shade, Operation<Integer> multiplyRgb) {
        return LumenIndigoShading.shadeVertexColor(color, shade);
    }
}
