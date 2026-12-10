//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelDraws;
import dev.engine_room.flywheel.backend.gl.shader.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup$MultiDraw", remap = false)
abstract class MultiDrawMixin {
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/gl/GlCompat;safeMultiDrawElementsIndirect(Ldev/engine_room/flywheel/backend/gl/shader/GlProgram;IIIIJ)V"), require = 0, remap = false)
    private void avel$drawThroughPack(GlProgram program, int mode, int type, int start, int end, long stride, Operation<Void> original) {
        if (!AvelFlywheelDraws.drawIndirect(mode, type, start, end, stride)) {
            original.call(program, mode, type, start, end, stride);
        }
    }
}
