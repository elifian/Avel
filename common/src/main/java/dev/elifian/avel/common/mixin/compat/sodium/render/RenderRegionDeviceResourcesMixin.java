//#if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.compat.sodium.vertex.AvelSodiumChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RenderRegion.DeviceResources.class, remap = false)
abstract class RenderRegionDeviceResourcesMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;"
            + "COMPACT:Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"),
            require = 0, remap = false)
    private ChunkVertexType avel$sizeArenasForCurrentVertexType(ChunkVertexType compactVertexType) {
        return AvelSodiumChunkVertex.currentVertexType();
    }
}
//#endif
