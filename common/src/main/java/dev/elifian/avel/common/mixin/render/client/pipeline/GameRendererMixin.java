package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.gui.profiler.AvelProfilerOverlay;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.feature.colorblindness.AvelColorCorrection;
import dev.elifian.avel.common.runtime.feature.comfort.AvelComfortFilter;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
import dev.elifian.avel.common.world.hook.AvelHandHooks;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import com.llamalad7.mixinextras.sugar.Local;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
//$$ import net.minecraft.client.renderer.state.level.CameraRenderState;
//$$ import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
//$$ import net.minecraft.client.renderer.state.level.PlayerRenderState;
//$$ import org.joml.Matrix4f;
//#else
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
//#endif

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "render", at = @At("HEAD"))
    private void avel$onRenderTick(CallbackInfo ci) {
        AvelProfilerOverlay.beginFrame();
        AvelRuntimeManager runtime = AvelRuntimeManager.get();
        runtime.profiler().beginRender();
        runtime.renderTick();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void avel$finishRenderFrame(CallbackInfo ci) {
        AvelColorCorrection.get().applyToFrame();
        AvelProfilerOverlay.endFrame();
        AvelRuntimeManager.get().profiler().endRender();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void avel$endLevelFrame(CallbackInfo ci) {
        AvelFrameHooks.endFrame();
        AvelComfortFilter.get().applyToWorld();
    }

//#if MC >= 26.3
    //$$ private static final String RENDER_LEVEL = "Lnet/minecraft/client/renderer/LevelRenderer;render";
    //$$ private static final String SUBMIT_HANDS_WITH_ITEMS = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems";
//$$
    //$$ @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER_LEVEL))
    //$$ private void avel$beginLevelFrame(CallbackInfo ci, @Local CameraRenderState cameraState, @Local Matrix4f projectionMatrix) {
        //$$ GameRenderer gameRenderer = (GameRenderer) (Object) this;
        //$$ AvelFrameHooks.beginFrame(cameraState.viewRotationMatrix, projectionMatrix, gameRenderer.getMainCamera(), Minecraft.getInstance().level, Minecraft.getInstance().levelRenderer, gameRenderer.gameRenderState().levelRenderState.worldPartialTicks);
    //$$ }
//$$
    //$$ @WrapWithCondition(method = "renderItemInHand", at = @At(value = "INVOKE", target = SUBMIT_HANDS_WITH_ITEMS))
    //$$ private boolean avel$shouldVanillaDrawHands(FirstPersonHandsAndItemsRenderer renderer, float partialTicks, PoseStack poseStack, MultiBufferSource submitNodeCollector, PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handsState) {
        //$$ return AvelHandHooks.shouldVanillaDrawHands();
    //$$ }
//#else
    private static final String RENDER_HANDS_WITH_ITEMS = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V";
    private static final String RENDER_SCREEN_EFFECT = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderScreenEffect(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;)V";

    @WrapWithCondition(method = "renderItemInHand", at = @At(value = "INVOKE", target = RENDER_HANDS_WITH_ITEMS))
    private boolean avel$shouldVanillaDrawHands(ItemInHandRenderer renderer, float partialTick, PoseStack poseStack, MultiBufferSource.BufferSource bufferSource, LocalPlayer player, int packedLight) {
        return AvelHandHooks.shouldVanillaDrawHands();
    }

    @Inject(method = "renderItemInHand", at = @At(value = "INVOKE", target = RENDER_SCREEN_EFFECT))
    private void avel$enterFinalPhaseBeforeScreenEffects(CallbackInfo ci) {
        AvelWorldFrame.enterFinalPhase();
    }
//#endif
}
