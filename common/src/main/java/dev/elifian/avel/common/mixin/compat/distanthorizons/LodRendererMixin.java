package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiGenericRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiMetaRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiSsaoRenderer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiTerrainRenderer;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.core.render.RenderBufferHandler;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.render.renderer.LodRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IProfilerWrapper;
import dev.elifian.avel.common.compat.distanthorizons.AvelDhIntegration;
import dev.elifian.avel.common.runtime.AvelForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.core.render.renderer.LodRenderer", remap = false)
abstract class LodRendererMixin {
    private static final String RENDER_TERRAIN = "renderTerrain(Lcom/seibel/distanthorizons/core/render/RenderParam;Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V";
    private static final String META_RENDERER = "Lcom/seibel/distanthorizons/api/interfaces/render/renderDef/IDhApiMetaRenderer;";
    private static final String API_PARAMS = "(Lcom/seibel/distanthorizons/api/methods/events/sharedParameterObjects/DhApiRenderParam;)V";
    private static final String LOD_TERRAIN = "Lcom/seibel/distanthorizons/core/render/renderer/LodRenderer;renderTerrain(Lcom/seibel/distanthorizons/api/interfaces/render/renderDef/IDhApiTerrainRenderer;Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;Lcom/seibel/distanthorizons/core/render/RenderParam;Lcom/seibel/distanthorizons/api/enums/rendering/EDhApiTerrainRenderPass;)V";
    private static final String GENERIC_OBJECTS = "Lcom/seibel/distanthorizons/core/render/renderer/LodRenderer;renderGenericObjects(Lcom/seibel/distanthorizons/core/render/RenderParam;Lcom/seibel/distanthorizons/api/interfaces/render/IDhApiCustomRenderRegister;Lcom/seibel/distanthorizons/api/interfaces/render/renderDef/IDhApiGenericRenderer;Z)V";

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = META_RENDERER + "runRenderPassSetup" + API_PARAMS), remap = false)
    private void avel$profileSetup(IDhApiMetaRenderer renderer, DhApiRenderParam params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: pass setup", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;buildRenderList(Lcom/seibel/distanthorizons/core/render/RenderParam;)V"), remap = false)
    private void avel$profileRenderList(RenderBufferHandler handler, RenderParam params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: build render list", () -> original.call(handler, params));
        AvelDhIntegration.renderListBuilt(handler.lodQuadTree, params.exactCameraPosition.x, params.exactCameraPosition.z);
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = LOD_TERRAIN), remap = false)
    private void avel$profileLodTerrain(LodRenderer lodRenderer, IDhApiTerrainRenderer renderer, RenderBufferHandler handler, RenderParam params, EDhApiTerrainRenderPass pass, Operation<Void> original) {
        //#if MC >= 26.3
        //$$ AvelForeignRenderScopes.measure(pass == EDhApiTerrainRenderPass.TRANSPARENT ? "Distant Horizons: translucent terrain" : "Distant Horizons: terrain", () -> avel$drawTerrain(lodRenderer, renderer, handler, params, pass, original));
        //#else
        AvelForeignRenderScopes.measure(pass == EDhApiTerrainRenderPass.TRANSPARENT ? "Distant Horizons: translucent terrain" : "Distant Horizons: terrain", () -> original.call(lodRenderer, renderer, handler, params, pass));
        //#endif
    }

    @Inject(method = "renderDeferred", at = @At("HEAD"), remap = false)
    private void avel$restoreRenderList(RenderParam params, IProfilerWrapper profiler, CallbackInfo callback) {
        AvelDhIntegration.beforeDeferredPass(params);
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = GENERIC_OBJECTS), remap = false)
    private void avel$profileGenericObjects(LodRenderer lodRenderer, RenderParam params, IDhApiCustomRenderRegister register, IDhApiGenericRenderer renderer, boolean withSsao, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: generic objects", () -> original.call(lodRenderer, params, register, renderer, withSsao));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/api/interfaces/render/renderDef/IDhApiSsaoRenderer;render" + API_PARAMS), remap = false)
    private void avel$skipSsaoUnderPack(IDhApiSsaoRenderer renderer, DhApiRenderParam params, Operation<Void> original) {
        if (AvelDhIntegration.isPackRendering()) return;
        AvelForeignRenderScopes.measure("Distant Horizons: SSAO", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE", target = META_RENDERER + "runRenderPassCleanup" + API_PARAMS), remap = false)
    private void avel$profileCleanup(IDhApiMetaRenderer renderer, DhApiRenderParam params, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: pass cleanup", () -> original.call(renderer, params));
    }

    //#if MC >= 26.3
    //$$ private static void avel$drawTerrain(LodRenderer lodRenderer, IDhApiTerrainRenderer renderer, RenderBufferHandler handler, RenderParam params, EDhApiTerrainRenderPass pass, Operation<Void> original) {
        //$$ if (AvelDhIntegration.drawTerrain(params, pass)) return;
        //$$ original.call(lodRenderer, renderer, handler, params, pass);
    //$$ }
    //#endif
}
