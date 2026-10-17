//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import dev.elifian.avel.common.compat.sodium.vertex.AvelStampedVertex;
import dev.elifian.avel.common.world.terrain.AvelTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChunkVertexEncoder.Vertex.class, remap = false)
abstract class ChunkVertexEncoderVertexMixin implements AvelStampedVertex {
    @Unique
    private long avel$stamp = AvelTerrainVertex.NO_STAMP;

    @Override
    public long avel$getStamp() {
        return this.avel$stamp;
    }

    @Override
    public void avel$setStamp(long stamp) {
        this.avel$stamp = stamp;
    }

    @Inject(method = "copyVertexTo", at = @At("HEAD"), require = 0, remap = false)
    private static void avel$copyStampAlongWithVertex(ChunkVertexEncoder.Vertex source,
            ChunkVertexEncoder.Vertex target, CallbackInfo ci) {
        AvelStampedVertex.copyStamp(source, target);
    }
}
//#endif
