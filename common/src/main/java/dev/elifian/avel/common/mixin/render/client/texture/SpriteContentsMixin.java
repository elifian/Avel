package dev.elifian.avel.common.mixin.render.client.texture;

import dev.elifian.avel.common.runtime.texture.AvelSpriteAnimation;
import net.minecraft.client.renderer.texture.SpriteContents;
//#if MC < 26.3
import net.minecraft.client.renderer.texture.SpriteTicker;
//#endif
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.class)
abstract class SpriteContentsMixin implements AvelSpriteAnimation.Sprite {
    @Unique
    private AvelSpriteAnimation avel$animation;

    @Inject(method = "createAnimatedTexture", at = @At("RETURN"))
    private void avel$mirrorAnimation(FrameSize frameSize, int width, int height, AnimationMetadataSection metadata, CallbackInfoReturnable<?> cir) {
        boolean isAnimated = cir.getReturnValue() != null;
        if (isAnimated) {
            this.avel$animation = AvelSpriteAnimation.of(metadata, frameSize.width(), frameSize.height(), width, height);
        }
    }

//#if MC >= 26.3
    //$$ @Inject(method = "createAnimationState", at = @At("RETURN"))
    //$$ private void avel$bindMirrorToTicker(CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
//#else
    @Inject(method = "createTicker", at = @At("RETURN"))
    private void avel$bindMirrorToTicker(CallbackInfoReturnable<SpriteTicker> cir) {
//#endif
        if (this.avel$animation != null && cir.getReturnValue() instanceof AvelSpriteAnimation.Ticker ticker) {
            ticker.avel$bind(this.avel$animation);
        }
    }

    @Override
    public AvelSpriteAnimation avel$animation() {
        return this.avel$animation;
    }
}
