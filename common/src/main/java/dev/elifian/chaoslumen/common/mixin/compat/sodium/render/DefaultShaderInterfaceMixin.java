//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.compat.sodium.LumenSodiumProgramTakeover;
import net.caffeinemc.mods.sodium.client.gl.shader.uniform.GlUniformFloat2v;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.DefaultShaderInterface;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultShaderInterface.class, remap = false)
abstract class DefaultShaderInterfaceMixin {
    @Inject(method = "setProjectionMatrix", at = @At("HEAD"), cancellable = true, remap = false)
    private void chaosLumen$sendProjectionToPackProgram(Matrix4fc matrix, CallbackInfo ci) {
        if (LumenSodiumProgramTakeover.forwardProjectionMatrix(matrix)) {
            ci.cancel();
        }
    }

    @Inject(method = "setModelViewMatrix", at = @At("HEAD"), cancellable = true, remap = false)
    private void chaosLumen$sendModelViewToPackProgram(Matrix4fc matrix, CallbackInfo ci) {
        if (LumenSodiumProgramTakeover.forwardModelViewMatrix(matrix)) {
            ci.cancel();
        }
    }

    @Inject(method = "setRegionOffset", at = @At("HEAD"), cancellable = true, remap = false)
    private void chaosLumen$sendRegionOffsetToPackProgram(float x, float y, float z, CallbackInfo ci) {
        if (LumenSodiumProgramTakeover.forwardRegionOffset(x, y, z)) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "setupState", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gl/shader/uniform/GlUniformFloat2v;set(FF)V"), require = 0,
            remap = false)
    private void chaosLumen$captureTexCoordShrink(GlUniformFloat2v uniform, float u, float v,
            Operation<Void> setUniform) {
        LumenSodiumProgramTakeover.captureTexCoordShrink(u, v);
        setUniform.call(uniform, u, v);
    }
}
//#endif
