package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.view.LumenViewsImpl;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 1.21.1
import net.minecraft.client.DeltaTracker;
//#endif

@Mixin(GameRenderer.class)
abstract class GameRendererViewMixin {
    private static final String RENDER_SCREEN_EFFECT =
            "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderScreenEffect(Lnet/minecraft/client/Minecraft;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;)V";

//#if MC >= 1.21.1
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void chaoslumen$renderExtraViewsFirst(GameRenderer renderer, DeltaTracker deltaTracker,
            Operation<Void> original) {
        views().renderDueViews(deltaTracker.getGameTimeDeltaPartialTick(true),
                () -> original.call(renderer, deltaTracker));
        original.call(renderer, deltaTracker);
    }
//#else
    //$$ @WrapOperation(method = "render", at = @At(value = "INVOKE",
            //$$ target = "Lnet/minecraft/client/renderer/GameRenderer;"
            //$$ + "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V"))
    //$$ private void chaoslumen$renderExtraViewsFirst(GameRenderer renderer, float partialTick, long finishNanos,
            //$$ PoseStack poseStack, Operation<Void> original) {
        //$$ views().renderDueViews(partialTick,
                //$$ () -> original.call(renderer, partialTick, finishNanos, new PoseStack()));
        //$$ original.call(renderer, partialTick, finishNanos, poseStack);
    //$$ }
//#endif

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
    private void chaoslumen$rollExtraViewInsteadOfHurtBob(GameRenderer renderer, PoseStack poseStack,
            float partialTick, Operation<Void> original) {
        if (!views().applyViewRoll(poseStack)) {
            original.call(renderer, poseStack, partialTick);
        }
    }

    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
    private boolean chaoslumen$bobOnlyMainView(GameRenderer renderer, PoseStack poseStack, float partialTick) {
        return !views().isRenderingView();
    }

    @WrapWithCondition(method = "renderItemInHand", at = @At(value = "INVOKE", target = RENDER_SCREEN_EFFECT))
    private boolean chaoslumen$drawScreenEffectsOnlyInMainView(Minecraft minecraft, PoseStack poseStack) {
        return !views().isRenderingView();
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$useExtraViewFov(Camera camera, float partialTick, boolean useFovSetting,
            CallbackInfoReturnable<Double> cir) {
        Double fov = views().viewFov();
        if (fov != null) {
            cir.setReturnValue(fov);
        }
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"))
    private void chaoslumen$fitProjectionToExtraView(double fov, CallbackInfoReturnable<Matrix4f> cir) {
        views().adjustProjectionAspect(cir.getReturnValue());
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$hideBlockOutlineInExtraViews(CallbackInfoReturnable<Boolean> cir) {
        if (views().isRenderingView()) {
            cir.setReturnValue(false);
        }
    }

    private static LumenViewsImpl views() {
        return LumenRuntimeManager.get().views();
    }
}
