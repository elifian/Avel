//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.scene.client;

import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererSceneMixin {
    @Shadow
    private static float fogRed;
    @Shadow
    private static float fogGreen;
    @Shadow
    private static float fogBlue;

    @Inject(method = "setupColor", at = @At("RETURN"))
    private static void avel$overrideFogColor(CallbackInfo ci) {
        float[] overriddenColor = AvelSceneHooks.overrideFogColor(fogRed, fogGreen, fogBlue);
        if (overriddenColor != null) {
            fogRed = overriddenColor[AvelSceneHooks.RED];
            fogGreen = overriddenColor[AvelSceneHooks.GREEN];
            fogBlue = overriddenColor[AvelSceneHooks.BLUE];
        }
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private static void avel$overrideFogRange(CallbackInfo ci) {
        AvelSceneHooks.overrideFogRange();
    }
}
