package dev.elifian.avel.common.world.terrain;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import org.joml.Matrix4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//#endif

public interface AvelTerrainProgram {
    String vertexSource(String layoutName);

    String fragmentSource(String layoutName);

    ChaosGpuPipeline pipeline(String layoutName);

    void bind(ChaosGpuRenderPass pass, String layoutName);

    void bind(ChaosGpuRenderPass pass);

    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    void unbind();

//#if MC >= 26.3
    //$$ void bind(ChaosGpuRenderPass pass, String layoutName, ChaosGpuBlend hostBlend, ChaosGpuRenderState geometryState);
//#endif
}
