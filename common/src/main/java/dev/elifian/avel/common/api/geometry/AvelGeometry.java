package dev.elifian.avel.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4f;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

/** Lets mods with their own meshes (LOD renderers, custom terrain) draw them with the active shader pack. */
@ChaosApi.Since("0.1.0")
public interface AvelGeometry {
    void register(AvelGeometrySource source);

    /**
     * Binds the pack program of the layer together with the pack render targets and the source depth buffer.
     * Returns null when no pack is active, the frame is not drawing world geometry or the pack lacks the program.
     */
    AvelGeometryDraw begin(String sourceId, AvelGeometryLayer layer);

//#if MC >= 26.3
    //$$ /** Source depth buffer, cleared every frame; null while no pack is active. */
    //$$ ChaosGpuTexture depthTexture(String sourceId, boolean opaqueOnly);
//#else
    /** GL texture of the source depth buffer, cleared every frame; 0 while no pack is active. */
    int depthTexture(String sourceId, boolean opaqueOnly);
//#endif

    /** Writes the current camera projection with replaced clip planes; false outside a pack frame. */
    boolean projection(float nearPlane, float farPlane, Matrix4f destination);

    /** Current camera model-view rotation; false outside a pack frame. */
    boolean modelView(Matrix4f destination);

    /** Shadow map model-view and projection; false outside the shadow pass. */
    boolean shadowView(Matrix4f modelView, Matrix4f projection);
}
