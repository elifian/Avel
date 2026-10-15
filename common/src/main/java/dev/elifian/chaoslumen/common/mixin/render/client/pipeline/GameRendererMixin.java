package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.features.colorblindness.LumenColorCorrection;
import dev.elifian.chaoslumen.common.features.comfort.LumenComfortFilter;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.world.hook.LumenFrameHooks;
import dev.elifian.chaoslumen.common.world.hook.LumenHandHooks;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    private static final String RENDER_HANDS_WITH_ITEMS =
            "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/"
            + "PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;"
            + "Lnet/minecraft/client/player/LocalPlayer;I)V";
    private static final String RENDER_SCREEN_EFFECT =
            "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderScreenEffect(Lnet/minecraft/client/Minecraft;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;)V";

    @Inject(method = "render", at = @At("HEAD"))
    private void chaoslumen$onRenderTick(CallbackInfo ci) {
        LumenRuntimeManager.get().renderTick();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void chaoslumen$correctColorBlindness(CallbackInfo ci) {
        LumenColorCorrection.get().applyToFrame();
    }

    @WrapWithCondition(method = "renderItemInHand", at = @At(value = "INVOKE", target = RENDER_HANDS_WITH_ITEMS))
    private boolean chaoslumen$shouldVanillaDrawHands(ItemInHandRenderer renderer, float partialTick,
            PoseStack poseStack, MultiBufferSource.BufferSource bufferSource, LocalPlayer player, int packedLight) {
        return LumenHandHooks.shouldVanillaDrawHands();
    }

    @Inject(method = "renderItemInHand", at = @At(value = "INVOKE", target = RENDER_SCREEN_EFFECT))
    private void chaoslumen$enterFinalPhaseBeforeScreenEffects(CallbackInfo ci) {
        LumenFrameHooks.enterFinalPhase();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void chaoslumen$endLevelFrame(CallbackInfo ci) {
        LumenFrameHooks.endFrame();
        LumenComfortFilter.get().applyToWorld();
    }
}
