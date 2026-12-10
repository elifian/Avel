//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelShadowCull;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.engine_room.flywheel.api.backend.RenderContext;
import dev.engine_room.flywheel.backend.engine.uniform.FrameUniforms;
import dev.engine_room.flywheel.backend.engine.uniform.UniformBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FrameUniforms.class, remap = false)
abstract class FrameUniformsMixin {
    @Shadow
    @Final
    static UniformBuffer BUFFER;

    @Inject(method = "update", at = @At("TAIL"), require = 0, remap = false)
    private static void avel$keepOccludedInstances(RenderContext context, CallbackInfo info) {
        if (AvelWorld.isInstalled()) AvelFlywheelShadowCull.keepOccludedInstances(BUFFER.ptr());
    }
}
