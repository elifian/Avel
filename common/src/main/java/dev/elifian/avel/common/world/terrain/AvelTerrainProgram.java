package dev.elifian.avel.common.world.terrain;

//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
//#endif
import org.joml.Matrix4fc;

public interface AvelTerrainProgram {
    String vertexSource(String layoutName);

    String fragmentSource(String layoutName);

    ChaosGpuPipeline pipeline(String layoutName);

    void bind(ChaosGpuRenderPass pass, String layoutName);

    void bind(ChaosGpuRenderPass pass);

//#if MC >= 26.3
    //$$ void bind(ChaosGpuRenderPass pass, String layoutName, ChaosGpuBlend hostBlend, ChaosGpuRenderState geometryState);
//$$
//#endif

    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    void unbind();
}
