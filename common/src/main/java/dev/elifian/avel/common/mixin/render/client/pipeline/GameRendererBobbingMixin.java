package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//#if MC >= 26.3
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
//#endif
import dev.elifian.avel.common.world.AvelViewEffects;
import net.minecraft.client.renderer.GameRenderer;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.ProjectionMatrixBuffer;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 26.3
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Mixin(GameRenderer.class)
abstract class GameRendererBobbingMixin {
//#if MC >= 26.3
    //$$ @ModifyExpressionValue(method = "renderLevel", at = @At(value = "NEW", target = "(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;", ordinal = 0, remap = false))
    //$$ private Matrix4f avel$composeViewEffectsOnIdentity(Matrix4f projection) {
        //$$ return AvelViewEffects.composeViewEffectsOnIdentity(projection);
    //$$ }
//$$
    //$$ @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)" + "Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    //$$ private GpuBufferSlice avel$restorePureProjection(ProjectionMatrixBuffer buffer, Matrix4f projection, Operation<GpuBufferSlice> original) {
        //$$ AvelViewEffects.restorePureProjection(projection);
        //$$ return original.call(buffer, projection);
    //$$ }
//$$
    //$$ @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render(" + "Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Z" + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;" + "Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V"))
    //$$ private void avel$prependViewEffectsToCameraRotation(CallbackInfo ci, @Local CameraRenderState cameraState) {
        //$$ AvelViewEffects.prependViewEffects(cameraState.viewRotationMatrix);
    //$$ }
//#else
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;", ordinal = 0))
    private Matrix4f avel$composeViewEffectsOnIdentity(Matrix4f projection) {
        return AvelViewEffects.composeViewEffectsOnIdentity(projection);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;resetProjectionMatrix(Lorg/joml/Matrix4f;)V"))
    private void avel$restorePureProjection(GameRenderer renderer, Matrix4f projection, Operation<Void> original) {
        AvelViewEffects.restorePureProjection(projection);
        original.call(renderer, projection);
    }
//#endif

//#if MC >= 1.21.1 && MC < 26.3
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;", remap = false))
    private Matrix4f avel$prependViewEffectsToCameraRotation(Matrix4f cameraRotation) {
        return AvelViewEffects.prependViewEffects(cameraRotation);
    }
//#elseif MC < 1.21.1
    //$$ @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;" + "Lnet/minecraft/world/entity/Entity;ZZF)V", shift = At.Shift.AFTER))
    //$$ private void avel$prependViewEffectsToCameraRotation(float partialTick, long finishNanos, PoseStack poseStack, CallbackInfo ci) {
        //$$ AvelViewEffects.prependViewEffects(poseStack);
    //$$ }
//#endif
}
