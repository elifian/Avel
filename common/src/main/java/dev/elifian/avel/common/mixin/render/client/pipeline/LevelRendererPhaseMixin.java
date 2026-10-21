//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.elifian.avel.common.world.AvelWorldPhase;
import dev.elifian.avel.common.world.hook.AvelFrameHooks;
import dev.elifian.avel.common.world.hook.AvelHandHooks;
import dev.elifian.avel.common.world.hook.AvelPhaseHooks;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import java.util.Optional;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererPhaseMixin {
    private static final String PREPARED_FRAME = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;";
    private static final String CLASSIC_TRANSPARENCY = "executeClassicTransparency";

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow
    @Final
    private WeatherEffectRenderer weatherEffectRenderer;

    @Inject(method = "render", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=setupFrameGraph"))
    private void avel$enterTerrainSetup(CallbackInfo ci) {
        AvelPhaseHooks.onTerrainSetupSection();
    }

    @Inject(method = "prepareTranslucents", at = @At("HEAD"))
    private void avel$prepareMainPass(CallbackInfo ci) {
        AvelSkyHooks.ensureSkySection();
        AvelHandHooks.prepareHands();
        AvelPhaseHooks.prepareMainPass();
    }

    @Inject(method = "executeSolid", at = @At("HEAD"))
    private void avel$enterOpaqueTerrain(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, CallbackInfo ci) {
        AvelPhaseHooks.onSolidSection(renderPass);
    }

    @Inject(method = "executeSolid", at = @At(value = "INVOKE", target = PREPARED_FRAME + "executeSolid(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void avel$enterEntities(CallbackInfo ci) {
        AvelPhaseHooks.onEntitiesSection();
    }

    @Inject(method = CLASSIC_TRANSPARENCY, at = @At("HEAD"))
    private void avel$enterTranslucents(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, CallbackInfo ci) {
        AvelPhaseHooks.onTranslucentSection(renderPass);
    }

    @Inject(method = CLASSIC_TRANSPARENCY, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup"))
    private void avel$enterTranslucentTerrain(CallbackInfo ci) {
        AvelPhaseHooks.enterPhase(AvelWorldPhase.TERRAIN_TRANSLUCENT);
    }

    @Inject(method = CLASSIC_TRANSPARENCY, at = @At(value = "INVOKE", target = PREPARED_FRAME + "executeTranslucentAfterTerrain(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void avel$enterParticles(CallbackInfo ci) {
        AvelPhaseHooks.onParticlesSection();
    }

    @WrapWithCondition(method = CLASSIC_TRANSPARENCY, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CloudRenderer;" + "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private boolean avel$drawClouds(CloudRenderer renderer, CloudStatus cloudStatus, RenderPass renderPass) {
        AvelPhaseHooks.enterPhase(AvelWorldPhase.CLOUDS);
        return AvelSkyHooks.shouldDrawClouds(renderPass);
    }

    @WrapOperation(method = CLASSIC_TRANSPARENCY, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;render(" + "Lnet/minecraft/client/renderer/state/level/WeatherRenderState;" + "Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void avel$drawWeather(WeatherEffectRenderer renderer, WeatherRenderState weatherState, RenderPass renderPass, Operation<Void> original) {
        AvelPhaseHooks.enterPhase(AvelWorldPhase.WEATHER);
        if (AvelSkyHooks.shouldDrawWeather(renderPass)) original.call(renderer, weatherState, renderPass);
    }

    @Inject(method = CLASSIC_TRANSPARENCY, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;render"))
    private void avel$enterWorldBorder(CallbackInfo ci) {
        AvelPhaseHooks.enterPhase(AvelWorldPhase.WORLD_BORDER);
    }

    @Inject(method = CLASSIC_TRANSPARENCY, at = @At("TAIL"))
    private void avel$endWorldGeometry(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, CallbackInfo ci) {
        AvelPhaseHooks.onLevelRenderEnd(renderPass);
    }

    @Inject(method = "executeOutline", at = @At("HEAD"))
    private void avel$enterFinal(CallbackInfo ci) {
        GpuTextureView weatherMask = AvelSkyHooks.beginWeatherMask();
        if (weatherMask != null) {
            try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Avel weather mask", weatherMask, Optional.empty())) {
                RenderSystem.bindDefaultUniforms(renderPass);
                this.weatherEffectRenderer.render(this.levelRenderState.weatherRenderState, renderPass);
            } finally {
                AvelSkyHooks.endWeatherMask();
            }
        }
        AvelFrameHooks.enterFinalPhase();
    }
}
