package dev.elifian.chaoslumen.common.mixin.render.client.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTextureSizes;
import java.nio.IntBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerTextureMixin {
    private static final int BASE_MIP_LEVEL = 0;

    @Inject(method = "_bindTexture", at = @At("HEAD"))
    private static void chaoslumen$trackBoundTexture(int textureId, CallbackInfo ci) {
        LumenTextureSizes.bound(GlStateManager._getActiveTexture(), textureId);
    }

    @Inject(method = "_texImage2D", at = @At("HEAD"))
    private static void chaoslumen$trackBaseLevelSize(int target, int mipLevel, int internalFormat, int width,
            int height, int border, int format, int type, IntBuffer pixels, CallbackInfo ci) {
        if (mipLevel == BASE_MIP_LEVEL) {
            LumenTextureSizes.allocated(target, GlStateManager._getActiveTexture(), width, height);
        }
    }

    @Inject(method = "_deleteTexture", at = @At("HEAD"))
    private static void chaoslumen$forgetDeletedTexture(int textureId, CallbackInfo ci) {
        LumenTextureSizes.deleted(textureId);
    }
}
