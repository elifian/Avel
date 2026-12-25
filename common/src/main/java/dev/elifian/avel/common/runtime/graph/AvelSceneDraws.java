package dev.elifian.avel.common.runtime.graph;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/**
 * The one way host geometry reaches pack programs: vanilla {@code ShaderInstance} draws on 1.20.1 and 1.21.1, 26.3
 * host draws, Sodium terrain, Flywheel instances, ChaosLib retained and effect geometry, Distant Horizons and other
 * addon geometry. Each host adapter keeps only host mechanics (vertex input, indices, indirect commands, culling) and
 * calls begin and end around the draws of one program bind.
 *
 * <p>Everything here runs on the render thread, does one array read per begin and allocates nothing once a key has
 * been seen. Batches never advance the frame: phases do. A batch draws with the table of the open segment, of the
 * running scene step (shadow, custom views) or, for a class whose anchor is already closed, with that class's entry.
 */
public interface AvelSceneDraws {
    /**
     * Reports whether begin would bind a pack program for this key now: a pack frame is running, no draw is in
     * progress and a node draws the key's class. Host paths ask before they divert their own setup (26.3 draw
     * takeover, Sodium program takeover, DH layer claims). A true answer can still meet a null begin while the
     * variant compiles.
     */
    boolean covers(AvelDrawKey key);

    /**
     * Binds the pack program for the key into a pass the caller opened, or returns null and leaves the batch to the
     * host: no pack frame, no node for the class, or the variant still compiling or failed.
     *
     * <p>On success the pass has the variant's attachments in output order, the node's raster merged with the batch's
     * host state, every slot bound, and the attribute overrides for a key without uv0 (detached, reads 0) or light
     * (constant full light). The caller sets its vertex input before begin so those overrides apply to it.
     * Texture units the host captured on 26.3 and 1.x are restored by end.
     *
     * @param batch read during the call only
     */
    @Nullable AvelDrawBinding begin(ChaosGpuRenderPass pass, AvelDrawKey key, AvelHostBatch batch);

    /**
     * Writes the model-view and projection of the draws that follow, between begin and end; Sodium and DH change them
     * per section or container without rebinding. Neither matrix is kept.
     */
    void setMatrices(Matrix4fc modelView, Matrix4fc projection);

    /** Ends the bind begin returned; the caller closes its pass afterwards. */
    void end(AvelDrawBinding binding);
}
