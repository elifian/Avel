package dev.elifian.avel.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.core.render.RenderThreadTaskHandler;
import dev.elifian.avel.common.profiler.AvelForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.compat.distanthorizons.AvelDhIntegration;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
abstract class ClientApiMixin {
    @WrapOperation(method = "renderLodLayer", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/render/RenderThreadTaskHandler;runRenderThreadTasks()V"), remap = false)
    private void avel$profileRenderThreadTasks(RenderThreadTaskHandler handler, Operation<Void> original) {
        AvelForeignRenderScopes.measure("Distant Horizons: render thread tasks (buffer uploads)", () -> original.call(handler));
    }

    @WrapOperation(method = "renderLodLayer", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/api/interfaces/render/IDhApiRenderProxy;clearRenderDataCache()Lcom/seibel/distanthorizons/api/objects/DhApiResult;"), remap = false)
    private DhApiResult<Boolean> avel$keepLodsOnPackToggle(IDhApiRenderProxy proxy, Operation<DhApiResult<Boolean>> original) {
        return DhApiResult.createSuccess();
    }

    //#if MC >= 26.3
    //$$ @Inject(method = "renderLodLayer", at = @At("HEAD"), cancellable = true, remap = false)
    //$$ private void avel$drawLayerOncePerFrame(boolean isDeferred, CallbackInfo callback) {
        //$$ if (!AvelDhIntegration.claimLodLayer(isDeferred)) callback.cancel();
    //$$ }
    //#endif
}
