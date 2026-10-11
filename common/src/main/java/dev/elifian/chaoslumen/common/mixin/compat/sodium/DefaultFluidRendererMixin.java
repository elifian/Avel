//#file-if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslumen.common.world.LumenWorld;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = DefaultFluidRenderer.class, remap = false)
abstract class DefaultFluidRendererMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/DefaultFluidRenderer;updateQuad",
            ordinal = 2), require = 0)
    private float chaosLumen$dropSideShading(float brightness) {
        return LumenWorld.hasDirectionalShading() ? brightness : 1.0f;
    }
}
