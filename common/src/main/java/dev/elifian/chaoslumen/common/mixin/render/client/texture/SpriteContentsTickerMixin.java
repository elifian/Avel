package dev.elifian.chaoslumen.common.mixin.render.client.texture;

import dev.elifian.chaoslumen.common.runtime.texture.LumenSpriteAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$Ticker")
abstract class SpriteContentsTickerMixin implements LumenSpriteAnimation.Ticker {
    @Shadow
    int frame;
    @Shadow
    int subFrame;
    @Unique
    private LumenSpriteAnimation chaoslumen$animation;

    @Override
    public void chaoslumen$bind(LumenSpriteAnimation animation) {
        this.chaoslumen$animation = animation;
    }

    @Inject(method = "tickAndUpload", at = @At("RETURN"))
    private void chaoslumen$reportFrameToMirror(int x, int y, CallbackInfo ci) {
        if (this.chaoslumen$animation != null) {
            this.chaoslumen$animation.ticked(this.frame, this.subFrame);
        }
    }
}
