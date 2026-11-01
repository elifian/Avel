//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.compat.sodium.vertex.AvelSodiumChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class RenderSectionManagerMixin {
//#if MC >= 26.3
    //$$ @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;" + "getCurrent()Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"),
//#else
    @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;" + "COMPACT:Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"),
//#endif
            require = 0, remap = false)
    private ChunkVertexType avel$useAvelVertexWhilePackIsInstalled(ChunkVertexType compactVertexType) {
        return AvelSodiumChunkVertex.chooseForNewSectionManager();
    }
}
//#endif
