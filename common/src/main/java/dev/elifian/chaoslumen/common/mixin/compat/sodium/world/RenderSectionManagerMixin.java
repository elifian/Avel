//#if MC >= 1.21.1
package dev.elifian.chaoslumen.common.mixin.compat.sodium.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.chaoslumen.common.compat.sodium.vertex.LumenSodiumChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class RenderSectionManagerMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;"
            + "COMPACT:Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"),
            require = 0, remap = false)
    private ChunkVertexType chaosLumen$useLumenVertexWhilePackIsInstalled(ChunkVertexType compactVertexType) {
        return LumenSodiumChunkVertex.chooseForNewSectionManager();
    }
}
//#endif
