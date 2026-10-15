package dev.elifian.chaoslumen.common.mixin.render.client.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenBlendTracker;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerMixin {
    @Inject(method = "_enableBlend", at = @At("TAIL"))
    private static void chaoslumen$trackBlendEnabled(CallbackInfo ci) {
        LumenBlendTracker.enabled(true);
    }

    @Inject(method = "_disableBlend", at = @At("TAIL"))
    private static void chaoslumen$trackBlendDisabled(CallbackInfo ci) {
        LumenBlendTracker.enabled(false);
    }

    @Inject(method = "_blendFunc", at = @At("TAIL"))
    private static void chaoslumen$trackBlendFunction(int source, int destination, CallbackInfo ci) {
        LumenBlendTracker.blendFunc(source, destination);
    }

    @Inject(method = "_blendFuncSeparate", at = @At("TAIL"))
    private static void chaoslumen$trackSeparateBlendFunction(int sourceRgb, int destinationRgb, int sourceAlpha,
            int destinationAlpha, CallbackInfo ci) {
        LumenBlendTracker.blendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
    }

    @Inject(method = "_glUseProgram", at = @At("HEAD"))
    private static void chaoslumen$trackForeignProgram(int program, CallbackInfo ci) {
        LumenShaderHooks.onProgramBound();
    }

    @Inject(method = "_drawElements", at = @At("HEAD"))
    private static void chaoslumen$uploadInterceptedUniforms(int mode, int count, int type, long indices,
            CallbackInfo ci) {
        LumenShaderHooks.beforeDraw();
    }
}
