package dev.elifian.chaoslumen.common.world.terrain;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import org.joml.Matrix4fc;

public interface LumenTerrainProgram {
    String vertexSource(String layoutName);

    String fragmentSource(String layoutName);

    ChaosGpuPipeline pipeline(String layoutName);

    void bind(ChaosGpuRenderPass pass, String layoutName);

    void bind(ChaosGpuRenderPass pass);

    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    void unbind();
}
