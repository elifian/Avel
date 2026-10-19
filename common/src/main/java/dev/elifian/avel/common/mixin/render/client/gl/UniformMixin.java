//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.shaders.Uniform;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Uniform.class)
public abstract class UniformMixin {
    @Inject(method = "upload", at = @At("HEAD"), cancellable = true)
    private void avel$interceptUploadForPackProgram(CallbackInfo ci) {
        if (AvelShaderHooks.interceptUniformUpload((Uniform) (Object) this)) {
            ci.cancel();
        }
    }
}
