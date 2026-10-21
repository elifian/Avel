//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.render.client.terrain;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.world.terrain.AvelVanillaBlockVertex;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionRenderDispatcher.class)
abstract class SectionRenderDispatcherMixin {
    @ModifyExpressionValue(method = "lambda$new$0", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/vertex/VertexFormat;getVertexSize()I"))
    private int avel$alignForBothTerrainFormats(int vertexSize) {
        return AvelVanillaBlockVertex.terrainVertexAlignment();
    }
}
