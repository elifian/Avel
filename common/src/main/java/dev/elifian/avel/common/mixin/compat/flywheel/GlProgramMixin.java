//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelDraws;
import dev.engine_room.flywheel.backend.gl.shader.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlProgram.class, remap = false)
abstract class GlProgramMixin {
    @Inject(method = "bind", at = @At("HEAD"), require = 0, remap = false)
    private void avel$trackProgram(CallbackInfo info) {
        AvelFlywheelDraws.onProgramBind(((GlProgram) (Object) this).handle());
    }
}
