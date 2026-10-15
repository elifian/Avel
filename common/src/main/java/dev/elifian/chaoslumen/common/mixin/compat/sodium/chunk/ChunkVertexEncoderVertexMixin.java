//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.chunk;

import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenStampedVertex;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChunkVertexEncoder.Vertex.class, remap = false)
abstract class ChunkVertexEncoderVertexMixin implements LumenStampedVertex {
    @Unique
    private long chaosLumen$stamp = LumenTerrainVertex.NO_STAMP;

    @Override
    public long chaosLumen$getStamp() {
        return this.chaosLumen$stamp;
    }

    @Override
    public void chaosLumen$setStamp(long stamp) {
        this.chaosLumen$stamp = stamp;
    }

    @Inject(method = "copyVertexTo", at = @At("HEAD"), require = 0, remap = false)
    private static void chaosLumen$copyStampAlongWithVertex(ChunkVertexEncoder.Vertex source,
            ChunkVertexEncoder.Vertex target, CallbackInfo ci) {
        LumenStampedVertex.copyStamp(source, target);
    }
}
//#endif
