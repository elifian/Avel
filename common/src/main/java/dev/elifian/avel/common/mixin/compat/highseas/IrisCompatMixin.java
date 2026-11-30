package dev.elifian.avel.common.mixin.compat.highseas;

import dev.elifian.avel.common.runtime.host.AvelWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.maxenonyme.highseas.client.IrisCompat", remap = false)
abstract class IrisCompatMixin {
    @Inject(method = "isShaderPackActive", at = @At("HEAD"), cancellable = true, remap = false)
    private static void avel$reportPack(CallbackInfoReturnable<Boolean> info) {
        if (AvelWorld.isInstalled()) info.setReturnValue(true);
    }
}
