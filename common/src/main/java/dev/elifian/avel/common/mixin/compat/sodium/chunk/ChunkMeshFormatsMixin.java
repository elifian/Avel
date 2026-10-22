//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.compat.sodium.chunk;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.compat.sodium.vertex.AvelSodiumChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChunkMeshFormats.class, remap = false)
abstract class ChunkMeshFormatsMixin {
    @ModifyReturnValue(method = "getCurrent", at = @At("RETURN"), remap = false)
    private static ChunkVertexType avel$useCurrentAvelVertexType(ChunkVertexType compactVertexType) {
        return AvelSodiumChunkVertex.currentVertexType();
    }
}
