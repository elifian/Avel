//#file-if MC >= 1.21.1
package dev.elifian.avel.common.mixin.compat.sodium.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.elifian.avel.common.compat.sodium.vertex.AvelSodiumChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC < 26.3
import dev.elifian.avel.common.compat.sodium.shadow.AvelSodiumShadow;
import java.util.ArrayDeque;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.TaskQueueType;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

@Mixin(value = RenderSectionManager.class, remap = false)
abstract class RenderSectionManagerMixin {
//#if MC < 26.3
    @Shadow
    private Map<TaskQueueType, ArrayDeque<RenderSection>> taskLists;
//#endif

//#if MC >= 26.3
    //$$ @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;getCurrent()Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"), require = 0, remap = false)
//#else
    @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats;COMPACT:Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexType;"), require = 0, remap = false)
//#endif
    private ChunkVertexType avel$useAvelVertexWhilePackIsInstalled(ChunkVertexType compactVertexType) {
        return AvelSodiumChunkVertex.chooseForNewSectionManager();
    }

//#if MC < 26.3
    @Inject(method = "updateChunks", at = @At("HEAD"), remap = false)
    private void avel$buildSectionsOnlyTheShadowSees(boolean updateImmediately, CallbackInfo ci) {
        AvelSodiumShadow.queueBuildsOfShadowSections(this.taskLists);
    }
//#endif
}
