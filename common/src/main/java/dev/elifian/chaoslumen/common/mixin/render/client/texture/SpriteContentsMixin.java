package dev.elifian.chaoslumen.common.mixin.render.client.texture;

import dev.elifian.chaoslumen.common.runtime.texture.LumenSpriteAnimation;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteTicker;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.class)
abstract class SpriteContentsMixin implements LumenSpriteAnimation.Sprite {
    @Unique
    private LumenSpriteAnimation chaoslumen$animation;

    @Inject(method = "createAnimatedTexture", at = @At("RETURN"))
    private void chaoslumen$mirrorAnimation(FrameSize frameSize, int width, int height,
            AnimationMetadataSection metadata, CallbackInfoReturnable<?> cir) {
        boolean isAnimated = cir.getReturnValue() != null;
        if (isAnimated) {
            this.chaoslumen$animation = LumenSpriteAnimation.of(metadata, frameSize.width(), frameSize.height(), width,
                    height);
        }
    }

    @Inject(method = "createTicker", at = @At("RETURN"))
    private void chaoslumen$bindMirrorToTicker(CallbackInfoReturnable<SpriteTicker> cir) {
        if (this.chaoslumen$animation != null && cir.getReturnValue() instanceof LumenSpriteAnimation.Ticker ticker) {
            ticker.chaoslumen$bind(this.chaoslumen$animation);
        }
    }

    @Override
    public LumenSpriteAnimation chaoslumen$animation() {
        return this.chaoslumen$animation;
    }
}
