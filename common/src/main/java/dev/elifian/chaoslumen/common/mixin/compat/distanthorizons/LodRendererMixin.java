package dev.elifian.chaoslumen.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.render.RenderBufferHandler;
import com.seibel.distanthorizons.core.render.RenderParams;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IProfilerWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhGenericRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhMetaRenderer;
import com.seibel.distanthorizons.core.wrapperInterfaces.render.renderPass.IDhSsaoRenderer;
import dev.elifian.chaoslumen.common.compat.distanthorizons.LumenDhIntegration;
import dev.elifian.chaoslumen.common.profiler.LumenForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.core.render.renderer.LodRenderer", remap = false)
abstract class LodRendererMixin {
    private static final String RENDER_TERRAIN = "renderTerrain(Lcom/seibel/distanthorizons/core/render/RenderParams;"
            + "Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V";
    private static final String META_RENDERER = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/"
            + "IDhMetaRenderer;";
    private static final String PARAMS = "(Lcom/seibel/distanthorizons/core/render/RenderParams;)V";

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE",
            target = META_RENDERER + "runRenderPassSetup" + PARAMS),
            remap = false)
    private void chaosLumen$profileSetup(IDhMetaRenderer renderer, RenderParams params, Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: pass setup", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/RenderBufferHandler;buildRenderList" + PARAMS),
            remap = false)
    private void chaosLumen$profileRenderList(RenderBufferHandler handler, RenderParams params,
            Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: build render list", () -> original.call(handler, params));
        LumenDhIntegration.renderListBuilt();
    }

    @Inject(method = "renderDeferred", at = @At("HEAD"), remap = false)
    private void chaosLumen$restoreRenderList(RenderParams params, IProfilerWrapper profiler, CallbackInfo callback) {
        LumenDhIntegration.beforeDeferredPass(params);
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhGenericRenderer;render("
                    + "Lcom/seibel/distanthorizons/core/render/RenderParams;"
                    + "Lcom/seibel/distanthorizons/core/wrapperInterfaces/minecraft/IProfilerWrapper;Z)V"),
                    remap = false)
    private void chaosLumen$profileGenericObjects(IDhGenericRenderer renderer, RenderParams params,
            IProfilerWrapper profiler,
                                                  boolean opaque, Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: generic objects",
                () -> original.call(renderer, params, profiler, opaque));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/render/renderPass/IDhSsaoRenderer;render"
            + PARAMS),
            remap = false)
    private void chaosLumen$profileSsao(IDhSsaoRenderer renderer, RenderParams params, Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: SSAO", () -> original.call(renderer, params));
    }

    @WrapOperation(method = RENDER_TERRAIN, at = @At(value = "INVOKE",
            target = META_RENDERER + "runRenderPassCleanup" + PARAMS),
            remap = false)
    private void chaosLumen$profileCleanup(IDhMetaRenderer renderer, RenderParams params, Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: pass cleanup", () -> original.call(renderer, params));
    }
}
