package dev.elifian.chaoslumen.common.mixin.compat.chaoslib;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.chaoslib.common.engine.ChaosEngine;
import dev.elifian.chaoslib.common.platform.render.ChaosWorldRenderContext;
import dev.elifian.chaoslumen.common.profiler.LumenForeignRenderScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChaosEngine.class, remap = false)
abstract class ChaosEngineProfileMixin {
    @WrapOperation(method = "onWorldRenderStage", at = @At(value = "INVOKE",
            target = "Ldev/elifian/chaoslib/common/engine/ChaosEngine;"
            + "renderEntityScene(Ldev/elifian/chaoslib/common/platform/render/ChaosWorldRenderContext;)V"))
    private static void chaoslumen$profileEntityScene(ChaosWorldRenderContext context, Operation<Void> original) {
        LumenForeignRenderScopes.measure("ChaosLib retained entities", () -> original.call(context));
    }
}
