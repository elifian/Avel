package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.avel.common.runtime.uniform.AvelBlendTracker;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerMixin {
    @Inject(method = "_enableBlend", at = @At("TAIL"))
    private static void avel$trackBlendEnabled(CallbackInfo ci) {
        AvelBlendTracker.enabled(true);
    }

    @Inject(method = "_disableBlend", at = @At("TAIL"))
    private static void avel$trackBlendDisabled(CallbackInfo ci) {
        AvelBlendTracker.enabled(false);
    }

    @Inject(method = "_blendFunc", at = @At("TAIL"))
    private static void avel$trackBlendFunction(int source, int destination, CallbackInfo ci) {
        AvelBlendTracker.blendFunc(source, destination);
    }

    @Inject(method = "_blendFuncSeparate", at = @At("TAIL"))
    private static void avel$trackSeparateBlendFunction(int sourceRgb, int destinationRgb, int sourceAlpha,
            int destinationAlpha, CallbackInfo ci) {
        AvelBlendTracker.blendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
    }

    @Inject(method = "_glUseProgram", at = @At("HEAD"))
    private static void avel$trackForeignProgram(int program, CallbackInfo ci) {
        AvelShaderHooks.onProgramBound();
    }

    @Inject(method = "_drawElements", at = @At("HEAD"))
    private static void avel$uploadInterceptedUniforms(int mode, int count, int type, long indices,
            CallbackInfo ci) {
        AvelShaderHooks.beforeDraw();
    }
}
