package dev.elifian.chaoslumen.common.mixin.render.client.texture;

import com.mojang.blaze3d.platform.NativeImage;
import dev.elifian.chaoslumen.common.world.render.LumenLightmapPixels;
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
    private void chaoslumen$applyLightmapGenerators(float partialTick, CallbackInfo ci) {
        LumenLightmapPixels.applyGenerators(this.lightPixels, partialTick,
                this.blockLightRedFlicker + VANILLA_FLICKER_BASE);
    }
}
