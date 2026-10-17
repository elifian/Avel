package dev.elifian.avel.common.compat.sodium.shadow;

//#if MC >= 1.21.1
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
//#else
//$$ import me.jellysquid.mods.sodium.client.render.chunk.lists.ChunkRenderList;
//#endif

public interface AvelShadowRenderRegion {
    ChunkRenderList avel$getShadowRenderList();
}
