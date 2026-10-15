package dev.elifian.chaoslumen.common.mixin.render.client.gl;

import com.mojang.blaze3d.shaders.Uniform;
import dev.elifian.chaoslumen.common.world.hook.LumenShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Uniform.class)
public abstract class UniformMixin {
    @Inject(method = "upload", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$interceptUploadForPackProgram(CallbackInfo ci) {
        if (LumenShaderHooks.interceptUniformUpload((Uniform) (Object) this)) {
            ci.cancel();
        }
    }
}
