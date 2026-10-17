package dev.elifian.avel.common.mixin.compat.flywheel;

import dev.elifian.avel.common.world.AvelWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.FlwLibLinkImpl", remap = false)
abstract class FlwLibLinkImplMixin {
    @Inject(method = "isShaderPackInUse", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$reportPack(CallbackInfoReturnable<Boolean> info) {
        if (AvelWorld.isInstalled()) {
            info.setReturnValue(true);
        }
    }

    @Inject(method = "isRenderingShadowPass", at = @At("HEAD"), cancellable = true, remap = false)
    private void avel$reportShadowPass(CallbackInfoReturnable<Boolean> info) {
        if (AvelWorld.isInstalled() && AvelWorld.runtime().isRenderingShadow()) {
            info.setReturnValue(true);
        }
    }
}
