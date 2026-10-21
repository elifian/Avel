//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.weather;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
import dev.elifian.avel.common.world.AvelWorld;
import dev.elifian.avel.common.world.hook.AvelSkyHooks;
import dev.elifian.avel.common.world.render.AvelWeatherColumns;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
    private static final String EXTRACT = "extractRenderState";

    @Inject(method = EXTRACT, at = @At("HEAD"))
    private void avel$beginWeatherColumns(ClientLevel level, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState, CallbackInfo ci) {
        AvelWeatherColumns.beginFrame(level, level.getGameTime(), cameraPos.x, cameraPos.z);
    }

    @WrapOperation(method = EXTRACT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int avel$cachedColumnHeight(ClientLevel level, Heightmap.Types type, int x, int z, Operation<Integer> original) {
        if (AvelWeatherColumns.hasMotionBlockingHeight(x, z)) return AvelWeatherColumns.motionBlockingHeight(x, z);
        return AvelWeatherColumns.rememberMotionBlockingHeight(x, z, original.call(level, type, x, z));
    }

    @WrapOperation(method = EXTRACT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(" + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation avel$cachedColumnPrecipitation(ClientLevel level, BlockPos position, Operation<Biome.Precipitation> original) {
        Biome.Precipitation cached = AvelWeatherColumns.cachedPrecipitation(position);
        return cached != null ? cached : AvelWeatherColumns.rememberPrecipitation(position, original.call(level, position));
    }

    @WrapOperation(method = EXTRACT, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/LightCoordsUtil;" + "getLightCoords(Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/core/BlockPos;)I"))
    private int avel$cachedColumnLight(BlockAndLightGetter level, BlockPos position, Operation<Integer> original) {
        if (AvelWeatherColumns.hasLightColor(position)) return AvelWeatherColumns.lightColor(position);
        return AvelWeatherColumns.rememberLightColor(position, original.call(level, position));
    }

    @ModifyArg(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;" + "Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(" + "Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)" + "Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
    private RenderPipeline avel$weatherPipeline(RenderPipeline pipeline) {
        if (AvelSkyHooks.isMaskingWeather()) return AvelHostPipelines.erasing(pipeline);
        return AvelWorld.writesWeatherDepth() ? AvelHostPipelines.depthWriting(pipeline) : pipeline;
    }
}
