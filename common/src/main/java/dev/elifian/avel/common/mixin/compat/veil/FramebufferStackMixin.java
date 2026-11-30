//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.compat.veil;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "foundry.veil.api.client.render.framebuffer.FramebufferStack", remap = false)
abstract class FramebufferStackMixin {
    @Inject(method = "push", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void avel$skipUnnamedPush(ResourceLocation name, CallbackInfo ci) {
        if (name == null && isAvelFrameActive()) ci.cancel();
    }

    @Inject(method = "pop", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void avel$skipUnnamedPop(ResourceLocation name, CallbackInfo ci) {
        if (name == null && isAvelFrameActive()) ci.cancel();
    }

    private static boolean isAvelFrameActive() {
        return AvelWorldFrame.isInFrame() && AvelWorld.isActive();
    }
}
