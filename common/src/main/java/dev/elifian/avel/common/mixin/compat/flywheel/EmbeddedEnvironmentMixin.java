//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelPreviousMatrices;
import dev.engine_room.flywheel.backend.engine.embed.EmbeddedEnvironment;
import dev.engine_room.flywheel.backend.gl.shader.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EmbeddedEnvironment.class, remap = false)
abstract class EmbeddedEnvironmentMixin {
    @Shadow
    public int matrixIndex;

    @Inject(method = "setupDraw", at = @At("HEAD"), require = 0, remap = false)
    private void avel$selectPreviousMatrix(GlProgram program, CallbackInfo info) {
        AvelFlywheelPreviousMatrices.selectInstanced(this.matrixIndex);
    }
}
