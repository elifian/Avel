//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;

import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenStampedVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChunkMeshBufferBuilder.class, remap = false)
abstract class ChunkMeshBufferBuilderMixin {
    @Inject(method = "push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;"
            + "I)V",
            at = @At("HEAD"), require = 0, remap = false)
    private void chaosLumen$stampQuadWithCurrentBlock(ChunkVertexEncoder.Vertex[] vertices, int materialBits,
            CallbackInfo ci) {
        LumenStampedVertex.stampWithCurrentBlock(vertices);
    }
}
//#endif
