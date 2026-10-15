package dev.elifian.chaoslumen.common.mixin.compat.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.render.RenderThreadTaskHandler;
import dev.elifian.chaoslumen.common.profiler.LumenForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
abstract class ClientApiMixin {
    @WrapOperation(method = "renderLodLayer", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/RenderThreadTaskHandler;runRenderThreadTasks()V"),
            remap = false)
    private void chaosLumen$profileRenderThreadTasks(RenderThreadTaskHandler handler, Operation<Void> original) {
        LumenForeignRenderScopes.measure("Distant Horizons: render thread tasks (buffer uploads)",
                () -> original.call(handler));
    }
}
