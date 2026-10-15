package dev.elifian.chaoslumen.common.mixin.render.client.pipeline;

import dev.elifian.chaoslumen.common.profiler.LumenForeignRenderScopes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.world.LumenFrustumCulling;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import dev.elifian.chaoslumen.common.world.hook.LumenFrameHooks;
import dev.elifian.chaoslumen.common.world.hook.LumenPhaseHooks;
import dev.elifian.chaoslumen.common.world.hook.LumenSkyHooks;
import dev.elifian.chaoslumen.common.world.render.LumenEntityBatching;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.21.1
import net.minecraft.client.DeltaTracker;
//#endif
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, priority = 1100)
public abstract class LevelRendererMixin {
    private static final String PROFILER_POP_PUSH =
            "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V";

    @Shadow
    private Frustum cullingFrustum;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void chaoslumen$beginLevelFrame(
//#if MC >= 1.21.1
            DeltaTracker deltaTracker,
//#else
            //$$ PoseStack poseStack,
            //$$ float partialTick,
            //$$ long finishNanoTime,
//#endif
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
//#if MC >= 1.21.1
            Matrix4f frustumMatrix,
//#endif
            Matrix4f projectionMatrix,
            CallbackInfo ci) {
//#if MC >= 1.21.1
        LumenFrameHooks.beginFrame(frustumMatrix, projectionMatrix, camera,
                deltaTracker.getGameTimeDeltaPartialTick(false), deltaTracker.getGameTimeDeltaPartialTick(true));
//#else
        //$$ LumenFrameHooks.beginFrame(poseStack.last().pose(), projectionMatrix, camera, partialTick, partialTick);
//#endif
        this.cullingFrustum = LumenFrustumCulling.cullingFrustum(this.cullingFrustum, camera.getPosition());
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=sky"))
    private void chaoslumen$onSkySection(CallbackInfo ci) {
        LumenSkyHooks.onSkySection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=fog"))
    private void chaoslumen$onTerrainSetupSection(CallbackInfo ci) {
        LumenPhaseHooks.onTerrainSetupSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=terrain"))
    private void chaoslumen$enterOpaqueTerrainPhase(CallbackInfo ci) {
        LumenPhaseHooks.enterPhase(LumenWorldPhase.TERRAIN_OPAQUE);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=entities"))
    private void chaoslumen$enterEntitiesPhase(CallbackInfo ci) {
        LumenPhaseHooks.onEntitiesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=blockentities"))
    private void chaoslumen$enterBlockEntitiesPhase(CallbackInfo ci) {
        LumenEntityBatching.flush();
        LumenPhaseHooks.enterPhase(LumenWorldPhase.BLOCK_ENTITIES);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=destroyProgress"))
    private void chaoslumen$enterDestroyOverlayPhase(CallbackInfo ci) {
        LumenEntityBatching.end();
        LumenPhaseHooks.enterPhase(LumenWorldPhase.DESTROY_OVERLAY);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=solid_particles"), require = 0)
    private void chaoslumen$onLoaderSolidParticlesSection(CallbackInfo ci) {
        LumenPhaseHooks.onLoaderSolidParticlesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=translucent"))
    private void chaoslumen$onTranslucentSection(
//#if MC >= 1.21.1
            DeltaTracker deltaTracker,
//#else
            //$$ PoseStack poseStack,
            //$$ float partialTick,
            //$$ long finishNanoTime,
//#endif
            boolean renderBlockOutline,
            Camera camera,
            GameRenderer gameRenderer,
            LightTexture lightTexture,
//#if MC >= 1.21.1
            Matrix4f frustumMatrix,
//#endif
            Matrix4f projectionMatrix,
            CallbackInfo ci) {
//#if MC >= 1.21.1
        LumenPhaseHooks.onTranslucentSection(lightTexture, camera, deltaTracker.getGameTimeDeltaPartialTick(false));
//#else
        //$$ LumenPhaseHooks.onTranslucentSection(poseStack, lightTexture, camera, partialTick);
//#endif
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=string"))
    private void chaoslumen$enterTripwirePhase(CallbackInfo ci) {
        LumenPhaseHooks.enterPhase(LumenWorldPhase.TRIPWIRE);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH,
            args = "ldc=particles"))
    private void chaoslumen$onParticlesSection(CallbackInfo ci) {
        LumenPhaseHooks.onParticlesSection();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=clouds"))
    private void chaoslumen$enterCloudsPhase(CallbackInfo ci) {
        LumenPhaseHooks.enterPhase(LumenWorldPhase.CLOUDS);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = PROFILER_POP_PUSH, args = "ldc=weather"))
    private void chaoslumen$enterWeatherPhase(CallbackInfo ci) {
        LumenPhaseHooks.enterPhase(LumenWorldPhase.WEATHER);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderWorldBorder(Lnet/minecraft/client/Camera;)V"))
    private void chaoslumen$enterWorldBorderPhase(CallbackInfo ci) {
        LumenPhaseHooks.enterPhase(LumenWorldPhase.WORLD_BORDER);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void chaoslumen$onLevelRenderEnd(CallbackInfo ci) {
        LumenEntityBatching.end();
        LumenPhaseHooks.onLevelRenderEnd();
    }

//#if MC >= 1.21.1
    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"))
    private boolean chaoslumen$shouldDrawClouds(LevelRenderer renderer, PoseStack poseStack, Matrix4f frustumMatrix,
            Matrix4f projectionMatrix, float partialTick, double cameraX, double cameraY, double cameraZ) {
        return LumenSkyHooks.shouldDrawClouds();
    }
//#else
    //$$ @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE",
            //$$ target = "Lnet/minecraft/client/renderer/LevelRenderer;"
            //$$ + "renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V"))
    //$$ private boolean chaoslumen$shouldDrawClouds(LevelRenderer renderer, PoseStack poseStack,
            //$$ Matrix4f projectionMatrix,
            //$$ float partialTick, double cameraX, double cameraY, double cameraZ) {
        //$$ return LumenSkyHooks.shouldDrawClouds();
    //$$ }
//#endif

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;"
            + "renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V"))
    private void chaoslumen$drawWeather(LevelRenderer renderer, LightTexture lightTexture, float partialTick,
            double cameraX, double cameraY, double cameraZ, Operation<Void> original) {
        if (!LumenSkyHooks.shouldDrawWeather()) {
            return;
        }
        original.call(renderer, lightTexture, partialTick, cameraX, cameraY, cameraZ);
        if (LumenSkyHooks.beginWeatherMaskOverSkyOverride()) {
            try {
                original.call(renderer, lightTexture, partialTick, cameraX, cameraY, cameraZ);
            } finally {
                LumenSkyHooks.endWeatherMaskOverSkyOverride();
            }
        }
    }

    @ModifyExpressionValue(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;useShaderTransparency()Z"))
    private boolean chaoslumen$writeWeatherDepth(boolean writesDepth) {
        return writesDepth || LumenWorld.writesWeatherDepth();
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
    private Iterable<Entity> chaoslumen$groupEntitiesByType(ClientLevel level, Operation<Iterable<Entity>> original) {
        return LumenEntityBatching.groupedByType(original.call(level));
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;"
            + "endBatch(Lnet/minecraft/client/renderer/RenderType;)V"))
    private void chaoslumen$profileBatchFlush(MultiBufferSource.BufferSource source, RenderType type,
            Operation<Void> original) {
        LumenForeignRenderScopes.flush(() -> original.call(source, type));
    }
}
