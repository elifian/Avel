//#file-if MC >= 26.3
package dev.elifian.avel.common.compat.sodium;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;

public interface AvelSodiumRegion {
    ChaosGpuVertexInput avel$vertexInput(GpuBuffer geometry);
}
