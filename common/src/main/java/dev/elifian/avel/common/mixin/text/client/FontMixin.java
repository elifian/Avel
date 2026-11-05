//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.text.client;

import dev.elifian.avel.common.world.text.AvelTextMeshCache;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public abstract class FontMixin {
    @Shadow
    public abstract int drawInBatch(Component text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, Font.DisplayMode mode, int background, int light);

    @Shadow
    public abstract int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, Font.DisplayMode mode, int background, int light);

    @Shadow
    public abstract void drawInBatch8xOutline(FormattedCharSequence text, float x, float y, int color, int outlineColor, Matrix4f matrix, MultiBufferSource buffer, int light);

    @Inject(method = "drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I", at = @At("HEAD"), cancellable = true)
    private void avel$replayComponent(Component text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, Font.DisplayMode mode, int background, int light, CallbackInfoReturnable<Integer> cir) {
        if (!AvelTextMeshCache.isCachingComponents()) return;
        int status = AvelTextMeshCache.replayComponent(text, x, y, color, dropShadow, mode, background, matrix, buffer, light);
        if (status == AvelTextMeshCache.RECORD) {
            AvelTextMeshCache.Recorder recorder = AvelTextMeshCache.beginRecording();
            try {
                recorder.complete(this.drawInBatch(text, x, y, color, dropShadow, AvelTextMeshCache.IDENTITY, recorder, mode, background, 0));
            } finally {
                AvelTextMeshCache.finishRecording(recorder);
            }
            status = AvelTextMeshCache.replayProbe(matrix, buffer, light);
        }
        if (status == AvelTextMeshCache.HIT) cir.setReturnValue(AvelTextMeshCache.replayedWidth());
    }

    @Inject(method = "drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I", at = @At("HEAD"), cancellable = true)
    private void avel$replayLine(FormattedCharSequence text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, Font.DisplayMode mode, int background, int light, CallbackInfoReturnable<Integer> cir) {
        if (!AvelTextMeshCache.isCachingLines()) return;
        int status = AvelTextMeshCache.replayLine(text, x, y, color, dropShadow, mode, background, matrix, buffer, light);
        if (status == AvelTextMeshCache.RECORD) {
            AvelTextMeshCache.Recorder recorder = AvelTextMeshCache.beginRecording();
            try {
                recorder.complete(this.drawInBatch(text, x, y, color, dropShadow, AvelTextMeshCache.IDENTITY, recorder, mode, background, 0));
            } finally {
                AvelTextMeshCache.finishRecording(recorder);
            }
            status = AvelTextMeshCache.replayProbe(matrix, buffer, light);
        }
        if (status == AvelTextMeshCache.HIT) cir.setReturnValue(AvelTextMeshCache.replayedWidth());
    }

    @Inject(method = "drawInBatch8xOutline(Lnet/minecraft/util/FormattedCharSequence;FFIILorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void avel$replayOutline(FormattedCharSequence text, float x, float y, int color, int outlineColor, Matrix4f matrix, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (!AvelTextMeshCache.isCachingLines()) return;
        int status = AvelTextMeshCache.replayOutline(text, x, y, color, outlineColor, matrix, buffer, light);
        if (status == AvelTextMeshCache.RECORD) {
            AvelTextMeshCache.Recorder recorder = AvelTextMeshCache.beginRecording();
            try {
                this.drawInBatch8xOutline(text, x, y, color, outlineColor, AvelTextMeshCache.IDENTITY, recorder, 0);
                recorder.complete(0);
            } finally {
                AvelTextMeshCache.finishRecording(recorder);
            }
            status = AvelTextMeshCache.replayProbe(matrix, buffer, light);
        }
        if (status == AvelTextMeshCache.HIT) ci.cancel();
    }
}
