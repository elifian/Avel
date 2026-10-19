//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.elifian.avel.common.runtime.texture.target.AvelTextureSizes;
import java.nio.IntBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerTextureMixin {
    private static final int BASE_MIP_LEVEL = 0;

    @Inject(method = "_bindTexture", at = @At("HEAD"))
    private static void avel$trackBoundTexture(int textureId, CallbackInfo ci) {
        AvelTextureSizes.bound(GlStateManager._getActiveTexture(), textureId);
    }

    @Inject(method = "_texImage2D", at = @At("HEAD"))
    private static void avel$trackBaseLevelSize(int target, int mipLevel, int internalFormat, int width, int height, int border, int format, int type, IntBuffer pixels, CallbackInfo ci) {
        if (mipLevel == BASE_MIP_LEVEL) {
            AvelTextureSizes.allocated(target, GlStateManager._getActiveTexture(), width, height);
        }
    }

    @Inject(method = "_deleteTexture", at = @At("HEAD"))
    private static void avel$forgetDeletedTexture(int textureId, CallbackInfo ci) {
        AvelTextureSizes.deleted(textureId);
    }
}
