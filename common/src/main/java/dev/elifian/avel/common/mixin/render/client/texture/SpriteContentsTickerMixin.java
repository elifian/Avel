package dev.elifian.avel.common.mixin.render.client.texture;

import dev.elifian.avel.common.runtime.texture.AvelSpriteAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//#if MC >= 26.3
//$$ @Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$AnimationState")
//#else
@Mixin(targets = "net.minecraft.client.renderer.texture.SpriteContents$Ticker")
//#endif
abstract class SpriteContentsTickerMixin implements AvelSpriteAnimation.Ticker {
    @Shadow
    int frame;
    @Shadow
    int subFrame;
    @Unique
    private AvelSpriteAnimation avel$animation;

    @Override
    public void avel$bind(AvelSpriteAnimation animation) {
        this.avel$animation = animation;
    }

//#if MC >= 26.3
    //$$ @Inject(method = "tick", at = @At("RETURN"))
    //$$ private void avel$reportFrameToMirror(CallbackInfo ci) {
        //$$ if (this.avel$animation != null) this.avel$animation.ticked(this.frame, this.subFrame);
    //$$ }
//#else
    @Inject(method = "tickAndUpload", at = @At("RETURN"))
    private void avel$reportFrameToMirror(int x, int y, CallbackInfo ci) {
        if (this.avel$animation != null) this.avel$animation.ticked(this.frame, this.subFrame);
    }
//#endif
}
