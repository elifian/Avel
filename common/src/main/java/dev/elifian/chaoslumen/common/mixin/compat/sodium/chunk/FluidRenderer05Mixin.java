//#file-if MC < 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.world.LumenWorld;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FluidRenderer.class, remap = false)
abstract class FluidRenderer05Mixin {
    @ModifyExpressionValue(method = "render", at = {
            @At(value = "CONSTANT", args = "floatValue=0.8F"),
            @At(value = "CONSTANT", args = "floatValue=0.6F")
    }, require = 0)
    private float chaosLumen$dropSideShading(float brightness) {
        return LumenWorld.hasDirectionalShading() ? brightness : 1.0f;
    }
}
