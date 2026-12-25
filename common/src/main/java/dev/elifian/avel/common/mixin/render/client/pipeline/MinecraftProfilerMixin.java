package dev.elifian.avel.common.mixin.render.client.pipeline;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bounds one client frame for the profiler: from the client tick to the buffer swap, before the frame limiter waits. */
@Mixin(Minecraft.class)
abstract class MinecraftProfilerMixin {

    @Inject(method = "runTick", at = @At("HEAD"))
    private void avel$beginClientFrame(CallbackInfo ci) {
        AvelRuntimeManager.get().profiler().beginClientFrame();
    }

//#if MC >= 26.3
    //$$ @Inject(method = "renderFrame", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=frameLimiter"))
//#else
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V", shift = At.Shift.AFTER))
//#endif
    private void avel$endClientFrame(CallbackInfo ci) {
        AvelRuntimeManager.get().profiler().endClientFrame();
    }
}
