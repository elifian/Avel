package dev.elifian.chaoslumen.common.mixin.compat.sodium.world;

import dev.elifian.chaoslumen.common.world.LumenWorld;
//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererMixin {
    @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true, remap = false)
    private void chaosLumen$keepShadowCastersOutsideCameraView(CallbackInfoReturnable<Boolean> cir) {
        if (LumenWorld.runtime().isRenderingShadow()) {
            cir.setReturnValue(true);
        }
    }
}
