package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslumen.common.world.hook.LumenSceneHooks;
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
    private static void chaoslumen$overrideFogColor(CallbackInfo ci) {
        float[] overriddenColor = LumenSceneHooks.overrideFogColor(fogRed, fogGreen, fogBlue);
        if (overriddenColor != null) {
            fogRed = overriddenColor[LumenSceneHooks.RED];
            fogGreen = overriddenColor[LumenSceneHooks.GREEN];
            fogBlue = overriddenColor[LumenSceneHooks.BLUE];
        }
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private static void chaoslumen$overrideFogRange(CallbackInfo ci) {
        LumenSceneHooks.overrideFogRange();
    }
}
