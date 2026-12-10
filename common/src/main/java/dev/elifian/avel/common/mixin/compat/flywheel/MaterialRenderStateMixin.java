//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.compat.flywheel.AvelFlywheelDraws;
import dev.elifian.avel.common.compat.flywheel.AvelFlywheelMaterialHooks;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MaterialRenderState.class, remap = false)
abstract class MaterialRenderStateMixin implements AvelFlywheelMaterialHooks {
    @Inject(method = "setup", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void avel$reusePackDraw(Material material, CallbackInfo info) {
        if (AvelFlywheelDraws.beforeSetup(material)) info.cancel();
    }

    @Inject(method = "setup", at = @At("RETURN"), require = 0, remap = false)
    private static void avel$bindPackDraw(Material material, CallbackInfo info) {
        AvelFlywheelDraws.afterSetup(material);
    }

    @Inject(method = "setupOit", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void avel$setupOitDraw(Material material, CallbackInfo info) {
        if (AvelFlywheelDraws.beforeOitSetup(material)) info.cancel();
    }

    @Inject(method = "reset", at = @At("HEAD"), require = 0, remap = false)
    private static void avel$endPackDraws(CallbackInfo info) {
        AvelFlywheelDraws.beforeReset();
    }
}
