package dev.elifian.avel.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.elifian.avel.common.compat.sodium.AvelSodiumCompat;
import dev.elifian.avel.common.world.terrain.AvelVanillaBlockVertex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import com.llamalad7.mixinextras.injector.ModifyReturnValue;
//$$ import com.mojang.blaze3d.vertex.ByteBufferBuilder;
//$$ import com.mojang.blaze3d.vertex.MeshData;
//$$ import com.mojang.blaze3d.vertex.VertexConsumer;
//$$ import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mutable;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#elseif MC >= 1.21.1
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#else
//$$ import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import com.mojang.blaze3d.vertex.VertexFormatElement;
//$$ import java.nio.ByteBuffer;
//$$ import net.minecraft.client.renderer.block.model.BakedQuad;
//$$ import org.lwjgl.system.MemoryUtil;
//#endif

//#if MC >= 1.21.1
@Mixin(BufferBuilder.class)
abstract class BufferBuilderMixin implements VertexConsumer {
//#else
//$$ @Mixin(value = BufferBuilder.class, priority = 900)
//$$ abstract class BufferBuilderMixin extends DefaultedVertexConsumer {
//#endif

    @Unique
    private boolean avel$extended;

//#if MC < 26.3
    @Unique
    private static final float[] AVEL_FULL_BRIGHTNESS = { 1.0f, 1.0f, 1.0f, 1.0f };

    @Unique
    private boolean avel$shouldMoveBrightnessIntoAlpha(BakedQuad quad, float[] brightness) {
        return this.avel$extended && AvelVanillaBlockVertex.shouldMoveBrightnessIntoAlpha(quad, brightness);
    }
//#endif

//#if MC >= 26.3
    //$$ @Shadow
    //$$ @Final
    //$$ @Mutable
    //$$ private int initialElementsToFill;
    //$$ @Shadow
    //$$ @Final
    //$$ @Mutable
    //$$ private boolean blockFormat;
    //$$ @Shadow
    //$$ @Final
    //$$ private int vertexSize;
    //$$ @Shadow
    //$$ private int vertices;
    //$$ @Shadow
    //$$ private long vertexPointer;
//$$
    //$$ @Inject(method = "<init>", at = @At("TAIL"))
    //$$ private void avel$keepBlockFastPathForExtendedFormat(ByteBufferBuilder buffer, PrimitiveTopology topology, VertexFormat format, CallbackInfo ci) {
        //$$ if (topology == PrimitiveTopology.QUADS && AvelVanillaBlockVertex.isExtended(format)) {
            //$$ this.avel$extended = true;
            //$$ this.initialElementsToFill &= ~AvelVanillaBlockVertex.extraElementsMask();
            //$$ this.blockFormat = true;
        //$$ }
    //$$ }
//$$
    //$$ @ModifyReturnValue(method = "beginVertex", at = @At("RETURN"))
    //$$ private long avel$finishQuadAndStampBlockContext(long vertexPointer) {
        //$$ if (!this.avel$extended) return vertexPointer;
        //$$ if (AvelVanillaBlockVertex.completesQuad(this.vertices - 1)) {
            //$$ AvelVanillaBlockVertex.writeQuadAttributesEndingAt(vertexPointer - this.vertexSize, this.vertexSize);
        //$$ }
        //$$ AvelVanillaBlockVertex.stampBlockContext(vertexPointer);
        //$$ return vertexPointer;
    //$$ }
//$$
    //$$ @Inject(method = "build", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;endLastVertex()V"))
    //$$ private void avel$writeLastQuadAttributes(CallbackInfoReturnable<MeshData> cir) {
        //$$ if (this.avel$extended && AvelVanillaBlockVertex.completesQuad(this.vertices)) {
            //$$ AvelVanillaBlockVertex.writeQuadAttributesEndingAt(this.vertexPointer, this.vertexSize);
        //$$ }
    //$$ }
//#elseif MC >= 1.21.1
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
    private void avel$keepBlockFastPathForExtendedFormat(ByteBufferBuilder buffer, VertexFormat.Mode mode, VertexFormat format, CallbackInfo ci) {
        if (mode == VertexFormat.Mode.QUADS && AvelVanillaBlockVertex.isExtended(format)) {
            this.avel$extended = true;
            this.initialElementsToFill &= ~AvelVanillaBlockVertex.extraElementsMask();
            this.fastFormat = !AvelSodiumCompat.isSodiumPresent();
        }
    }

    @ModifyReturnValue(method = "beginVertex", at = @At("RETURN"))
    private long avel$finishQuadAndStampBlockContext(long vertexPointer) {
        if (!this.avel$extended) return vertexPointer;
        if (AvelVanillaBlockVertex.completesQuad(this.vertices - 1)) {
            AvelVanillaBlockVertex.writeQuadAttributesEndingAt(vertexPointer - this.vertexSize, this.vertexSize);
        }
        AvelVanillaBlockVertex.stampBlockContext(vertexPointer);
        return vertexPointer;
    }

    @Inject(method = "build", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;endLastVertex()V"))
    private void avel$writeLastQuadAttributes(CallbackInfoReturnable<MeshData> cir) {
        if (this.avel$extended && AvelVanillaBlockVertex.completesQuad(this.vertices)) {
            AvelVanillaBlockVertex.writeQuadAttributesEndingAt(this.vertexPointer, this.vertexSize);
        }
    }

    @Override
    public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, float alpha, int[] lightmap, int packedOverlay, boolean readAlpha) {
        if (!avel$shouldMoveBrightnessIntoAlpha(quad, brightness)) {
            VertexConsumer.super.putBulkData(pose, quad, brightness, red, green, blue, alpha, lightmap, packedOverlay, readAlpha);
            return;
        }
        VertexConsumer.super.putBulkData(pose, quad, AVEL_FULL_BRIGHTNESS, red, green, blue, alpha, lightmap, packedOverlay, readAlpha);
        AvelVanillaBlockVertex.moveBrightnessIntoAlpha(this.vertexPointer, this.vertexSize, brightness);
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
    //$$ private void avel$keepBlockFastPathForExtendedFormat(VertexFormat.Mode mode, VertexFormat format, CallbackInfo ci) {
        //$$ this.avel$extended = mode == VertexFormat.Mode.QUADS && AvelVanillaBlockVertex.isExtended(format);
        //$$ if (this.avel$extended) {
            //$$ this.fastFormat = true;
            //$$ this.fullFormat = false;
        //$$ }
    //$$ }
//$$
    //$$ @Inject(method = "endVertex", at = @At("HEAD"))
    //$$ private void avel$fillExtraBytes(CallbackInfo ci) {
        //$$ if (!this.avel$extended || !avel$isAtExtraBytes()) return;
        //$$ long vertex = avel$currentVertexAddress();
        //$$ AvelVanillaBlockVertex.stampBlockContext(vertex);
        //$$ avel$skipExtraBytes();
        //$$ if (AvelVanillaBlockVertex.isLastCornerOfQuad(this.vertices)) {
            //$$ AvelVanillaBlockVertex.writeQuadAttributesEndingAt(vertex, AvelVanillaBlockVertex.EXTENDED_VERTEX_BYTES);
        //$$ }
    //$$ }
//$$
    //$$ @Override
    //$$ public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, int[] lightmap, int packedOverlay, boolean readExistingColor) {
        //$$ super.putBulkData(pose, quad, brightness, red, green, blue, lightmap, packedOverlay, readExistingColor);
    //$$ }
//$$
    //$$ @Inject(method = {"putBulkData(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;[FFFF[IIZ)V", "m_85995_(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;[FFFF[IIZ)V", "method_22920(Lnet/minecraft/class_4587$class_4665;Lnet/minecraft/class_777;[FFFF[IIZ)V"}, at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void avel$putExtendedBulkData(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, int[] lightmap, int packedOverlay, boolean readExistingColor, CallbackInfo ci) {
        //$$ if (!this.avel$extended) return;
        //$$ ci.cancel();
        //$$ if (!avel$shouldMoveBrightnessIntoAlpha(quad, brightness)) {
            //$$ super.putBulkData(pose, quad, brightness, red, green, blue, lightmap, packedOverlay, readExistingColor);
            //$$ return;
        //$$ }
        //$$ super.putBulkData(pose, quad, AVEL_FULL_BRIGHTNESS, red, green, blue, lightmap, packedOverlay, readExistingColor);
        //$$ long lastVertex = MemoryUtil.memAddress0(this.buffer) + this.nextElementByte - AvelVanillaBlockVertex.EXTENDED_VERTEX_BYTES;
        //$$ AvelVanillaBlockVertex.moveBrightnessIntoAlpha(lastVertex, AvelVanillaBlockVertex.EXTENDED_VERTEX_BYTES, brightness);
    //$$ }
//$$
    //$$ @Unique
    //$$ private boolean avel$isAtExtraBytes() {
        //$$ return this.elementIndex == 0 || this.elementIndex == AvelVanillaBlockVertex.firstExtraElementIndex();
    //$$ }
//$$
    //$$ @Unique
    //$$ private long avel$currentVertexAddress() {
        //$$ return MemoryUtil.memAddress0(this.buffer) + this.nextElementByte - AvelVanillaBlockVertex.BLOCK_VERTEX_BYTES;
    //$$ }
//$$
    //$$ @Unique
    //$$ private void avel$skipExtraBytes() {
        //$$ this.nextElementByte += AvelVanillaBlockVertex.EXTRA_BYTES;
        //$$ this.elementIndex = 0;
        //$$ this.currentElement = this.format.getElements().get(0);
    //$$ }
//#endif
}
