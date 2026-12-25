//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.distanthorizons;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import org.jspecify.annotations.Nullable;

/** The vertices of one LOD buffer built while a pack draws; Distant Horizons itself reads LODs from a record texture. */
public interface AvelDhVertexBuffer {
    @Nullable GpuBuffer avel$vertices();
}
