//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.gl;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.world.hook.AvelShaderHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexBuffer.class)
abstract class VertexBufferMixin {
    @Shadow
    private VertexFormat format;

    @Shadow
    @Final
    private VertexBuffer.Usage usage;

    @Inject(method = "bind", at = @At("HEAD"))
    private void avel$trackBoundBuffer(CallbackInfo ci) {
        AvelShaderHooks.onVertexBufferBound((VertexBuffer) (Object) this, this.format, this.usage == VertexBuffer.Usage.STATIC);
    }

    @Inject(method = "unbind", at = @At("HEAD"))
    private static void avel$forgetBoundBuffer(CallbackInfo ci) {
        AvelShaderHooks.onVertexBufferUnbound();
    }
}
