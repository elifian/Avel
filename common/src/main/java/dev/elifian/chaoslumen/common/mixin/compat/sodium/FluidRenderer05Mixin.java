//#file-if MC < 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium;

import dev.elifian.chaoslumen.common.world.LumenWorld;
import me.jellysquid.mods.sodium.client.render.chunk.compile.pipeline.FluidRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = FluidRenderer.class, remap = false)
abstract class FluidRenderer05Mixin {
    @ModifyArg(method = {"render", "renderVanilla"}, at = @At(value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/pipeline/FluidRenderer;updateQuad",
            ordinal = 2), require = 0)
    private float chaosLumen$dropSideShading(float brightness) {
        return LumenWorld.hasDirectionalShading() ? brightness : 1.0f;
    }
}
