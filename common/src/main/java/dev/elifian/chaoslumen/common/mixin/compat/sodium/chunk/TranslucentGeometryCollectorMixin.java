//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;

import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenStampedVertex;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TranslucentGeometryCollector.class, remap = false)
abstract class TranslucentGeometryCollectorMixin {
    @Inject(method = "appendQuad", at = @At("HEAD"), require = 0, remap = false)
    private void chaosLumen$stampQuadBeforeSorterCopiesIt(ChunkVertexEncoder.Vertex[] vertices, ModelQuadFacing facing,
            int packedNormal, CallbackInfoReturnable<Boolean> cir) {
        LumenStampedVertex.stampWithCurrentBlock(vertices);
    }
}
//#endif
