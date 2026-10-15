package dev.elifian.chaoslumen.common.api.geometry;

import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4f;

/** Lets mods with their own meshes (LOD renderers, custom terrain) draw them with the active shader pack. */
@ChaosApi.Since("0.1.0")
public interface LumenGeometry {
    void register(LumenGeometrySource source);

    /**
     * Binds the pack program of the layer together with the pack render targets and the source depth buffer.
     * Returns null when no pack is active, the frame is not drawing world geometry or the pack lacks the program.
     */
    LumenGeometryDraw begin(String sourceId, LumenGeometryLayer layer);

    /** GL texture of the source depth buffer, cleared every frame; 0 while no pack is active. */
    int depthTexture(String sourceId, boolean opaqueOnly);

    /** Writes the current camera projection with replaced clip planes; false outside a pack frame. */
    boolean projection(float nearPlane, float farPlane, Matrix4f destination);

    /** Current camera model-view rotation; false outside a pack frame. */
    boolean modelView(Matrix4f destination);

    /** Shadow map model-view and projection; false outside the shadow pass. */
    boolean shadowView(Matrix4f modelView, Matrix4f projection);
}
