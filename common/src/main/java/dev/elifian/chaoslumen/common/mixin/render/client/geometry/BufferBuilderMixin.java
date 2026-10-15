package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.chaoslumen.common.world.terrain.LumenVanillaBlockVertex;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
//#else
//$$ import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
//$$ import com.mojang.blaze3d.vertex.VertexFormatElement;
//$$ import java.nio.ByteBuffer;
//$$ import org.lwjgl.system.MemoryUtil;
//#endif

@Mixin(BufferBuilder.class)
//#if MC >= 1.21.1
abstract class BufferBuilderMixin implements VertexConsumer {
//#else
//$$ abstract class BufferBuilderMixin extends DefaultedVertexConsumer {
//#endif
    @Unique
    private static final float[] CHAOS_LUMEN_FULL_BRIGHTNESS = { 1.0f, 1.0f, 1.0f, 1.0f };

    @Unique
    private boolean chaosLumen$extended;

//#if MC >= 1.21.1
    @Shadow
    @Final
    @Mutable
    private int initialElementsToFill;
    @Shadow
    @Final
    @Mutable
    private boolean fastFormat;
    @Shadow
    @Final
    private int vertexSize;
    @Shadow
    private int vertices;
    @Shadow
    private long vertexPointer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void chaosLumen$keepBlockFastPathForExtendedFormat(ByteBufferBuilder buffer, VertexFormat.Mode mode,
            VertexFormat format, CallbackInfo ci) {
        if (mode == VertexFormat.Mode.QUADS && LumenVanillaBlockVertex.isExtended(format)) {
            this.chaosLumen$extended = true;
            this.initialElementsToFill &= ~LumenVanillaBlockVertex.extraElementsMask();
            this.fastFormat = true;
        }
    }

    @ModifyReturnValue(method = "beginVertex", at = @At("RETURN"))
    private long chaosLumen$stampBlockContext(long vertexPointer) {
        if (this.chaosLumen$extended) {
            LumenVanillaBlockVertex.stampBlockContext(vertexPointer);
        }
        return vertexPointer;
    }

    @Inject(method = "endLastVertex", at = @At("HEAD"))
    private void chaosLumen$writeCompletedQuadAttributes(CallbackInfo ci) {
        if (this.chaosLumen$extended && LumenVanillaBlockVertex.completesQuad(this.vertices)) {
            LumenVanillaBlockVertex.writeQuadAttributesEndingAt(this.vertexPointer, this.vertexSize);
        }
    }

    @Override
    public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue,
            float alpha, int[] lightmap, int packedOverlay, boolean readAlpha) {
        if (!chaosLumen$shouldMoveBrightnessIntoAlpha(quad, brightness)) {
            VertexConsumer.super.putBulkData(pose, quad, brightness, red, green, blue, alpha, lightmap, packedOverlay,
                    readAlpha);
            return;
        }
        VertexConsumer.super.putBulkData(pose, quad, CHAOS_LUMEN_FULL_BRIGHTNESS, red, green, blue, alpha, lightmap,
                packedOverlay, readAlpha);
        LumenVanillaBlockVertex.moveBrightnessIntoAlpha(this.vertexPointer, this.vertexSize, brightness);
    }
//#else
    //$$ @Shadow
    //$$ private ByteBuffer buffer;
    //$$ @Shadow
    //$$ private int nextElementByte;
    //$$ @Shadow
    //$$ private int vertices;
    //$$ @Shadow
    //$$ private int elementIndex;
    //$$ @Shadow
    //$$ private VertexFormatElement currentElement;
    //$$ @Shadow
    //$$ private VertexFormat format;
    //$$ @Shadow
    //$$ private boolean fastFormat;
    //$$ @Shadow
    //$$ private boolean fullFormat;
//$$
    //$$ @Inject(method = "begin", at = @At("TAIL"))
    //$$ private void chaosLumen$keepBlockFastPathForExtendedFormat(VertexFormat.Mode mode, VertexFormat format,
            //$$ CallbackInfo ci) {
        //$$ this.chaosLumen$extended = mode == VertexFormat.Mode.QUADS && LumenVanillaBlockVertex.isExtended(format);
        //$$ if (this.chaosLumen$extended) {
            //$$ this.fastFormat = true;
            //$$ this.fullFormat = false;
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "endVertex", at = @At("HEAD"))
    //$$ private void chaosLumen$fillExtraBytes(CallbackInfo ci) {
        //$$ if (!this.chaosLumen$extended || !chaosLumen$isAtExtraBytes()) {
            //$$ return;
        //$$ }
        //$$ long vertex = chaosLumen$currentVertexAddress();
        //$$ LumenVanillaBlockVertex.stampBlockContext(vertex);
        //$$ chaosLumen$skipExtraBytes();
        //$$ if (LumenVanillaBlockVertex.isLastCornerOfQuad(this.vertices)) {
            //$$ LumenVanillaBlockVertex.writeQuadAttributesEndingAt(vertex,
                    //$$ LumenVanillaBlockVertex.EXTENDED_VERTEX_BYTES);
        //$$ }
    //$$ }
//$$
    //$$ @Override
    //$$ public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green,
            //$$ float blue,
            //$$ int[] lightmap, int packedOverlay, boolean readExistingColor) {
        //$$ if (!chaosLumen$shouldMoveBrightnessIntoAlpha(quad, brightness)) {
            //$$ super.putBulkData(pose, quad, brightness, red, green, blue, lightmap, packedOverlay,
                    //$$ readExistingColor);
            //$$ return;
        //$$ }
        //$$ super.putBulkData(pose, quad, CHAOS_LUMEN_FULL_BRIGHTNESS, red, green, blue, lightmap, packedOverlay,
                //$$ readExistingColor);
        //$$ long lastVertex = MemoryUtil.memAddress0(this.buffer) + this.nextElementByte
                //$$ - LumenVanillaBlockVertex.EXTENDED_VERTEX_BYTES;
        //$$ LumenVanillaBlockVertex.moveBrightnessIntoAlpha(lastVertex, LumenVanillaBlockVertex.EXTENDED_VERTEX_BYTES,
                //$$ brightness);
    //$$ }
//$$
    //$$ @Unique
    //$$ private boolean chaosLumen$isAtExtraBytes() {
        //$$ return this.elementIndex == 0 || this.elementIndex == LumenVanillaBlockVertex.firstExtraElementIndex();
    //$$ }
//$$
    //$$ @Unique
    //$$ private long chaosLumen$currentVertexAddress() {
        //$$ return MemoryUtil.memAddress0(this.buffer) + this.nextElementByte
                //$$ - LumenVanillaBlockVertex.BLOCK_VERTEX_BYTES;
    //$$ }
//$$
    //$$ @Unique
    //$$ private void chaosLumen$skipExtraBytes() {
        //$$ this.nextElementByte += LumenVanillaBlockVertex.EXTRA_BYTES;
        //$$ this.elementIndex = 0;
        //$$ this.currentElement = this.format.getElements().get(0);
    //$$ }
//#endif

    @Unique
    private boolean chaosLumen$shouldMoveBrightnessIntoAlpha(BakedQuad quad, float[] brightness) {
        return this.chaosLumen$extended && LumenVanillaBlockVertex.shouldMoveBrightnessIntoAlpha(quad, brightness);
    }
}
