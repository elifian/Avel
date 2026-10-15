package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslumen.common.world.LumenViewEffects;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC < 1.21.1
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Mixin(GameRenderer.class)
abstract class GameRendererBobbingMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;", ordinal =
            0))
    private Matrix4f chaoslumen$composeViewEffectsOnIdentity(Matrix4f projection) {
        return LumenViewEffects.composeViewEffectsOnIdentity(projection);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;resetProjectionMatrix(Lorg/joml/Matrix4f;)V"))
    private void chaoslumen$restorePureProjection(GameRenderer renderer, Matrix4f projection,
            Operation<Void> original) {
        LumenViewEffects.restorePureProjection(projection);
        original.call(renderer, projection);
    }

//#if MC >= 1.21.1
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;", remap = false))
    private Matrix4f chaoslumen$prependViewEffectsToCameraRotation(Matrix4f cameraRotation) {
        return LumenViewEffects.prependViewEffects(cameraRotation);
    }
//#else
    //$$ @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            //$$ target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;"
            //$$ + "Lnet/minecraft/world/entity/Entity;ZZF)V",
            //$$ shift = At.Shift.AFTER))
    //$$ private void chaoslumen$prependViewEffectsToCameraRotation(float partialTick, long finishNanos,
            //$$ PoseStack poseStack,
            //$$ CallbackInfo ci) {
        //$$ LumenViewEffects.prependViewEffects(poseStack);
    //$$ }
//#endif
}
