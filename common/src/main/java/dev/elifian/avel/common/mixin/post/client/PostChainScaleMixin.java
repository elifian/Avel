//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.post.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.runtime.frame.AvelWorldScaler;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PostChain.class)
abstract class PostChainScaleMixin {
    @Shadow
    @Final
    private RenderTarget screenTarget;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void avel$trackScaledChain(CallbackInfo info) {
        AvelWorldScaler.get().trackPostChain((PostChain) (Object) this, this.screenTarget);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void avel$forgetScaledChain(CallbackInfo info) {
        AvelWorldScaler.get().forgetPostChain((PostChain) (Object) this);
    }
}
