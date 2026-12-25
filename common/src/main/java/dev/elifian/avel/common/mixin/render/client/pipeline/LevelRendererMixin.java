//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.runtime.AvelForeignRenderScopes;
import dev.elifian.avel.common.runtime.host.AvelWorld;
import dev.elifian.avel.common.runtime.host.AvelWorldFrame;
import dev.elifian.avel.common.world.AvelFrustumCulling;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
import dev.elifian.avel.common.world.hook.AvelPhaseHooks;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import dev.elifian.avel.common.world.render.AvelEntityBatching;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 1.21.1
import net.minecraft.client.DeltaTracker;
//#endif

@Mixin(value = LevelRenderer.class, priority = 1100)
public abstract class LevelRendererMixin {
    private static final String PROFILER_POP_PUSH = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V";

    @Shadow
    private Frustum cullingFrustum;

    @Shadow
    private ClientLevel level;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=sky"))
    private void avel$onSkySection(CallbackInfo ci) {
        AvelSkyHooks.onSkySection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=fog"))
    private void avel$onTerrainSetupSection(CallbackInfo ci) {
        AvelPhaseHooks.onTerrainSetupSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=terrain"))
    private void avel$enterOpaqueTerrainPhase(CallbackInfo ci) {
        AvelWorldFrame.enterPhase(AvelWorldPhase.TERRAIN_OPAQUE);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=entities"))
    private void avel$enterEntitiesPhase(CallbackInfo ci) {
        AvelPhaseHooks.onEntitiesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=blockentities"))
    private void avel$enterBlockEntitiesPhase(CallbackInfo ci) {
        AvelEntityBatching.flush();
        AvelWorldFrame.enterPhase(AvelWorldPhase.BLOCK_ENTITIES);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=destroyProgress"))
    private void avel$enterDestroyOverlayPhase(CallbackInfo ci) {
        AvelEntityBatching.end();
        AvelWorldFrame.enterPhase(AvelWorldPhase.DESTROY_OVERLAY);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=solid_particles"), require = 0)
    private void avel$onLoaderSolidParticlesSection(CallbackInfo ci) {
        AvelPhaseHooks.onLoaderSolidParticlesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=string"))
    private void avel$enterTripwirePhase(CallbackInfo ci) {
        AvelWorldFrame.enterPhase(AvelWorldPhase.TRIPWIRE);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=particles"))
    private void avel$onParticlesSection(CallbackInfo ci) {
        AvelPhaseHooks.onParticlesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=clouds"))
    private void avel$enterCloudsPhase(CallbackInfo ci) {
        AvelWorldFrame.enterPhase(AvelWorldPhase.CLOUDS);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=weather"))
    private void avel$enterWeatherPhase(CallbackInfo ci) {
        AvelWorldFrame.enterPhase(AvelWorldPhase.WEATHER);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderWorldBorder(Lnet/minecraft/client/Camera;)V"))
    private void avel$enterWorldBorderPhase(CallbackInfo ci) {
        AvelWorldFrame.enterPhase(AvelWorldPhase.WORLD_BORDER);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void avel$onLevelRenderEnd(CallbackInfo ci) {
        AvelEntityBatching.end();
        AvelPhaseHooks.onLevelRenderEnd();
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"))
    private void avel$drawWeather(LevelRenderer renderer, LightTexture lightTexture, float partialTick, double cameraX, double cameraY, double cameraZ, Operation<Void> original) {
        if (!AvelSkyHooks.shouldDrawWeather()) return;
        original.call(renderer, lightTexture, partialTick, cameraX, cameraY, cameraZ);
        if (AvelSkyHooks.beginWeatherMaskOverSkyOverride()) {
            try {
                original.call(renderer, lightTexture, partialTick, cameraX, cameraY, cameraZ);
            } finally {
                AvelSkyHooks.endWeatherMaskOverSkyOverride();
            }
        }
    }

    @ModifyExpressionValue(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;useShaderTransparency()Z"))
    private boolean avel$writeWeatherDepth(boolean writesDepth) {
        return writesDepth || AvelWorld.writesWeatherDepth();
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
    private Iterable<Entity> avel$groupEntitiesByType(ClientLevel level, Operation<Iterable<Entity>> original) {
        return AvelEntityBatching.groupedByType(original.call(level));
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch(Lnet/minecraft/client/renderer/RenderType;)V"))
    private void avel$profileBatchFlush(MultiBufferSource.BufferSource source, RenderType type, Operation<Void> original) {
        int scope = AvelForeignRenderScopes.beginFlush();
        original.call(source, type);
        AvelForeignRenderScopes.end(scope);
    }

//#if MC >= 1.21.1
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void avel$beginLevelFrame(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        AvelFrameHooks.beginFrame(frustumMatrix, projectionMatrix, camera, this.level, (LevelRenderer) (Object) this, deltaTracker.getGameTimeDeltaPartialTick(false), deltaTracker.getGameTimeDeltaPartialTick(true));
        this.cullingFrustum = AvelFrustumCulling.cullingFrustum(this.cullingFrustum, camera.getPosition());
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=translucent"))
    private void avel$onTranslucentSection(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        AvelPhaseHooks.onTranslucentSection(lightTexture, camera, deltaTracker.getGameTimeDeltaPartialTick(false));
    }

    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"))
    private boolean avel$shouldDrawClouds(LevelRenderer renderer, PoseStack poseStack, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double cameraX, double cameraY, double cameraZ) {
        return AvelSkyHooks.shouldDrawClouds();
    }
//#else
    //$$ @Inject(method = "renderLevel", at = @At("HEAD"))
    //$$ private void avel$beginLevelFrame(PoseStack poseStack, float partialTick, long finishNanoTime, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        //$$ AvelFrameHooks.beginFrame(poseStack.last().pose(), projectionMatrix, camera, this.level, (LevelRenderer) (Object) this, partialTick, partialTick);
        //$$ this.cullingFrustum = AvelFrustumCulling.cullingFrustum(this.cullingFrustum, camera.getPosition());
    //$$ }
//$$
    //$$ @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=translucent"))
    //$$ private void avel$onTranslucentSection(PoseStack poseStack, float partialTick, long finishNanoTime, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        //$$ AvelPhaseHooks.onTranslucentSection(poseStack, lightTexture, camera, partialTick);
    //$$ }
//$$
    //$$ @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V"))
    //$$ private boolean avel$shouldDrawClouds(LevelRenderer renderer, PoseStack poseStack, Matrix4f projectionMatrix, float partialTick, double cameraX, double cameraY, double cameraZ) {
        //$$ return AvelSkyHooks.shouldDrawClouds();
    //$$ }
//#endif
}
