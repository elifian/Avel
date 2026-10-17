//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.world.AvelWorld;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DefaultFluidRenderer.class, remap = false)
abstract class DefaultFluidRendererMixin {
    @ModifyExpressionValue(method = "render", at = {
            @At(value = "CONSTANT", args = "floatValue=0.8F"),
            @At(value = "CONSTANT", args = "floatValue=0.6F")
    }, require = 0)
    private float avel$dropSideShading(float brightness) {
        return AvelWorld.hasDirectionalShading() ? brightness : 1.0f;
    }
}
