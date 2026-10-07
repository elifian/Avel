package dev.elifian.chaoslumen.common.mixin.render.client;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslumen.common.world.LumenShaderHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexBuffer.class)
abstract class VertexBufferMixin {
    @Shadow
    private VertexFormat format;

    @Inject(method = "bind", at = @At("HEAD"))
    private void chaoslumen$trackBoundFormat(CallbackInfo ci) {
        LumenShaderHooks.onVertexBufferBound(this.format);
    }
}
