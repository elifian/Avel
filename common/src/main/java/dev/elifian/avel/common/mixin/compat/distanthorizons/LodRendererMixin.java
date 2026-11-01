package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.render.RenderBufferHandler;
import com.seibel.distanthorizons.core.render.RenderParams;
import com.seibel.distanthorizons.core.render.renderer.LodRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IProfilerWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhGenericRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhMetaRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhSsaoRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhTerrainRenderer;
import dev.elifian.avel.common.compat.distanthorizons.AvelDhIntegration;
import dev.elifian.avel.common.profiler.AvelForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
//$$ import com.seibel.distanthorizons.core.util.objects.SortedArraySet;
//#endif

@Mixin(targets = "com.seibel.distanthorizons.core.render.renderer.LodRenderer", remap = false)
abstract class LodRendererMixin {
    private static final String RENDER_TERRAIN = "renderTerrain(Lcom/seibel/distanthorizons/core/render/RenderParams;Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V";
    private static final String META_RENDERER = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhMetaRenderer;";
    private static final String PARAMS = "(Lcom/seibel/distanthorizons/core/render/RenderParams;)V";
    private static final String LOD_TERRAIN = "Lcom/seibel/distanthorizons/core/render/renderer/LodRenderer;renderTerrain(Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhTerrainRenderer;Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;Lcom/seibel/distanthorizons/core/render/RenderParams;ZLcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;)V";

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = META_RENDERER + "runRenderPassSetup" + PARAMS), remap = false)
    private void avel$profileSetup(IDhMetaRenderer renderer, RenderParams params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: pass setup", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;buildRenderList" + PARAMS), remap = false)
    private void avel$profileRenderList(RenderBufferHandler handler, RenderParams params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: build render list", () -> original.call(handler, params));
        AvelDhIntegration.renderListBuilt();
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = LOD_TERRAIN), remap = false)
    private void avel$profileLodTerrain(LodRenderer lodRenderer, IDhTerrainRenderer renderer, RenderBufferHandler handler, RenderParams params, boolean opaque, IProfilerWrapper profiler, Operation<Void> original) {
        //#if MC >= 26.3
        //$$ AvelForeignRenderScopes.measure(opaque ? "Distant Horizons: terrain" : "Distant Horizons: translucent terrain", () -> avel$drawTerrain(lodRenderer, renderer, handler, params, opaque, profiler, original));
        //#else
        AvelForeignRenderScopes.measure(opaque ? "Distant Horizons: terrain" : "Distant Horizons: translucent terrain", () -> original.call(lodRenderer, renderer, handler, params, opaque, profiler));
        //#endif
    }

    @Inject(method = "renderDeferred", at = @At("HEAD"), remap = false)
    private void avel$restoreRenderList(RenderParams params, IProfilerWrapper profiler, CallbackInfo callback) {
        AvelDhIntegration.beforeDeferredPass(params);
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhGenericRenderer;render(Lcom/seibel/distanthorizons/core/render/RenderParams;Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V"), remap = false)
    private void avel$profileGenericObjects(IDhGenericRenderer renderer, RenderParams params, IProfilerWrapper profiler, boolean opaque, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: generic objects", () -> original.call(renderer, params, profiler, opaque));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhSsaoRenderer;render" + PARAMS), remap = false)
    private void avel$skipSsaoUnderPack(IDhSsaoRenderer renderer, RenderParams params, Operation<Void> original) {
        if (AvelDhIntegration.isPackRendering()) return;
        AvelForeignRenderScopes.measure("Distant Horizons: SSAO", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = META_RENDERER + "runRenderPassCleanup" + PARAMS), remap = false)
    private void avel$profileCleanup(IDhMetaRenderer renderer, RenderParams params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: pass cleanup", () -> original.call(renderer, params));
    }

    //#if MC >= 26.3
    //$$ private static void avel$drawTerrain(LodRenderer lodRenderer, IDhTerrainRenderer renderer, RenderBufferHandler handler, RenderParams params, boolean opaque, IProfilerWrapper profiler, Operation<Void> original) {
        //$$ SortedArraySet<LodBufferContainer> containers = handler.getColumnRenderBuffers();
        //$$ if (containers != null && AvelDhIntegration.drawTerrain(params, opaque, containers)) return;
        //$$ original.call(lodRenderer, renderer, handler, params, opaque, profiler);
    //$$ }
    //#endif
}
