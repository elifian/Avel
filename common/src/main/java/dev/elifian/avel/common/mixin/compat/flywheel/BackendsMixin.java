//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelBackend;
import dev.engine_room.flywheel.backend.Backends;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Backends.class, remap = false)
abstract class BackendsMixin {
    @Inject(method = "init", at = @At("TAIL"), require = 0, remap = false)
    private static void avel$registerPackBackend(CallbackInfo info) {
        AvelFlywheelBackend.register();
    }
}
