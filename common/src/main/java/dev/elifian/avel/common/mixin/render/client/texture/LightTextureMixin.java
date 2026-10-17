package dev.elifian.avel.common.mixin.render.client.texture;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.avel.common.world.render.AvelLightmapPixels;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    private static final float VANILLA_FLICKER_BASE = 1.5f;

    @Shadow
    @Final
    private NativeImage lightPixels;

    @Shadow
    private float blockLightRedFlicker;

    @Inject(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void avel$applyLightmapGenerators(float partialTick, CallbackInfo ci) {
        AvelLightmapPixels.applyGenerators(this.lightPixels, partialTick,
                this.blockLightRedFlicker + VANILLA_FLICKER_BASE);
    }
}
