package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBuffer;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuVertexInput;
//#endif

/**
 * A bound pack program; until {@link #close()} the caller draws its geometry with it: GL draws on its own vertex array,
 * or {@code drawIndexed} under Vulkan.
 * Uniform locations refer to names from {@link AvelVertexFormat#declarations()}; -1 means the name is unused.
 * The first setter rebinds the pack program and its framebuffer; the caller must not replace either until {@link #close()}.
 */
@ChaosApi.Since("0.1.0")
public interface AvelGeometryDraw extends AutoCloseable {
    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    int uniform(String name);

    void uniform1f(int location, float value);

    void uniform3f(int location, float x, float y, float z);

    void uniform4f(int location, float x, float y, float z, float w);

    void uniform1i(int location, int value);

    void uniformMatrix4(int location, Matrix4fc matrix);

    @Override
    void close();

//#if MC >= 26.3
    //$$ /** Draws indexed triangles; attribute locations follow the order of {@link AvelVertexFormat#attributes()}. */
    //$$ void drawIndexed(ChaosGpuVertexInput vertices, ChaosGpuBuffer indices, boolean wideIndices, int indexCount);
//#endif
}
