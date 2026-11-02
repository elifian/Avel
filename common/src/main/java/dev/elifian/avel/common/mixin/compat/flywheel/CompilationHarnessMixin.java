//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelDraws;
import dev.engine_room.flywheel.backend.compile.core.CompilationHarness;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CompilationHarness.class, remap = false)
abstract class CompilationHarnessMixin {
    @Inject(method = "delete", at = @At("HEAD"), remap = false)
    private void avel$forgetPrograms(CallbackInfo info) {
        AvelFlywheelDraws.forgetPrograms();
    }
}
