package dev.elifian.avel.common.runtime.frame;

import dev.elifian.avel.common.api.geometry.AvelGeometryDepthState;
import dev.elifian.avel.common.runtime.effect.AvelSceneDepthMerge;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Scene depth of the pack frame at render size, behind the plan's host depth resource on every version: vanilla draws
 * redirected on 1.x, scene draws and the passes reading depthtex0 share it, and it never is the main target's depth,
 * which stays at window size. Also holds the copy of it phase renderers read as translucent depth, and the depths
 * geometry sources such as Distant Horizons draw into, one full and one opaque-only per source. Render thread only.
 */
public final class AvelSceneDepth implements AvelSceneDepthMerge.Sources, AutoCloseable {
    private static final float FAR_DEPTH = 1.0f;
    /** Frames after a depth allocation until the depth is allocated once more, adopting a geometry source's depth. */
    private static final int REALLOCATION_DELAY_FRAMES = 3;
    private static final int NOT_REALLOCATING = -1;
    /** The first depth of the process adopts a geometry depth on its reallocation; later depths are created fresh. */
    private static boolean hasAllocatedDepth;
    private static final ChaosGpuTexture[] NO_COLORS = new ChaosGpuTexture[0];
    //#if MC < 26.3
    /** A pair flips the redirected scene color between two textures; a third covers a plan swap. */
    private static final int REDIRECT_TARGETS = 3;
    //#endif

    private final ChaosGpuExecutor executor;
    private final Map<String, GeometryDepth> geometryDepths = new HashMap<>();
    private @Nullable ChaosGpuTexture depth;
    private @Nullable ChaosGpuRenderTarget depthTarget;
    private @Nullable ChaosGpuTexture translucentDepth;
    private int framesSinceAllocation = NOT_REALLOCATING;
    private boolean adoptsGeometryDepth;
    private boolean drewForeignSceneGeometry;
    //#if MC < 26.3
    private final @Nullable ChaosGpuTexture[] redirectColors = new ChaosGpuTexture[REDIRECT_TARGETS];
    private final @Nullable ChaosGpuRenderTarget[] redirectTargets = new ChaosGpuRenderTarget[REDIRECT_TARGETS];
    private int nextRedirect;
    //#endif

    public AvelSceneDepth(ChaosGpuExecutor executor) {
        this.executor = executor;
    }

    /**
     * Brings the depth to the render size, once a frame before the depth is read; a recreated depth holds nothing defined
     * until {@link #clearFrame}. A size change drops the geometry depths, which follow the render size.
     */
    public void resize(int width, int height) {
        if (this.depth != null && this.depth.width() == width && this.depth.height() == height) {
            if (this.framesSinceAllocation >= 0 && ++this.framesSinceAllocation > REALLOCATION_DELAY_FRAMES) this.reallocate();
            return;
        }
        this.release();
        this.depth = this.createDepth("avel depthtex0", width, height);
        this.depthTarget = this.executor.createRenderTarget("avel depthtex0", NO_COLORS, this.depth);
        this.framesSinceAllocation = 0;
        this.adoptsGeometryDepth = !hasAllocatedDepth;
        hasAllocatedDepth = true;
    }

    /** The depth texture; set from the first {@link #resize} on and replaced by it, so read it per frame. */
    public ChaosGpuTexture texture() {
        return this.depth;
    }

    /** Clears the depth to far, inside the scissor the caller set; the caller keeps the host state. */
    public void clear() {
        this.executor.clearDepth(this.depthTarget, FAR_DEPTH);
    }

    /** Clears the depth and the geometry depths drawn last frame at frame start; the caller keeps the host state. */
    public void clearFrame() {
        this.clear();
        boolean drewForeign = false;
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            if (!geometry.isDrawn) continue;
            drewForeign |= geometry.isInScene;
            geometry.isDrawn = false;
            geometry.isInScene = false;
            this.clearGeometry(geometry);
        }
        this.drewForeignSceneGeometry = drewForeign;
    }

    /** Whether a geometry source drew into the scene the frame before the last {@link #clearFrame}; vanilla fade reads it. */
    public boolean drewForeignSceneGeometry() {
        return this.drewForeignSceneGeometry;
    }

    /** Returns the depth of source, created cleared at render size on first use. */
    public ChaosGpuTexture geometryDepth(String source, boolean opaqueOnly) {
        GeometryDepth geometry = this.geometry(source);
        return opaqueOnly ? geometry.opaque : geometry.full;
    }

    /** Returns the full depth of source, which its draws this frame go into. */
    public ChaosGpuTexture drawGeometryDepth(String source) {
        GeometryDepth geometry = this.geometry(source);
        geometry.isDrawn = true;
        return geometry.full;
    }

    public void clearGeometryDepth(String source) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        if (geometry != null) this.clearGeometry(geometry);
    }

    public void copyGeometryOpaqueDepth(String source) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        if (geometry != null) this.executor.copyTexture(geometry.full, geometry.opaque);
    }

    public @Nullable AvelGeometryDepthState geometryDepthState(String source) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        return geometry == null ? null : new AvelGeometryDepthState(geometry.isDrawn, geometry.isInScene, geometry.near, geometry.far);
    }

    public void setGeometryProjection(String source, Matrix4fc projection) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        if (geometry == null) return;
        geometry.inverseProjection.set(projection).invert();
        geometry.near = projection.m32() / (projection.m22() - 1.0f);
        geometry.far = projection.m32() / (projection.m22() + 1.0f);
        geometry.isCurrent = true;
    }

    /** Marks the depth source draws this frame as part of the scene depth, which the depth merge folds in. */
    public void markGeometryInScene(String source) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        if (geometry != null) geometry.isInScene = true;
    }

    @Override
    public float @Nullable [] sceneDepthRange() {
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            if (geometry.isInScene && geometry.isDrawn && geometry.far > 0.0f) {
                geometry.depthRange[0] = geometry.near;
                geometry.depthRange[1] = geometry.far;
                return geometry.depthRange;
            }
        }
        return null;
    }

    @Override
    public ChaosGpuTexture geometryDepth() {
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            if (geometry.isDrawn) return geometry.full;
        }
        return this.depth;
    }

    @Override
    public ChaosGpuTexture geometryOpaqueDepth() {
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            if (geometry.isDrawn) return geometry.opaque;
        }
        return this.depth;
    }

    /**
     * Returns the depth of the source whose projection was set this frame and writes its inverse projection into
     * inverseProjection, or null when none was set; taking it consumes it for the frame.
     */
    public @Nullable ChaosGpuTexture takeGeometryDepth(Matrix4f inverseProjection) {
        ChaosGpuTexture current = null;
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            if (geometry.isCurrent && current == null) {
                inverseProjection.set(geometry.inverseProjection);
                current = geometry.full;
            }
            geometry.isCurrent = false;
        }
        return current;
    }

    /** Copies the depth as it is now into the translucent depth and returns that copy. */
    public ChaosGpuTexture copyTranslucentDepth() {
        ChaosGpuTexture copy = this.translucentDepth();
        this.executor.copyTexture(this.depth, copy);
        return copy;
    }

    /** The translucent depth copy, created at the depth's size on first use and holding the last copy since. */
    public ChaosGpuTexture translucentDepth() {
        if (this.translucentDepth == null) this.translucentDepth = this.createDepth("avel translucent depth", this.depth.width(), this.depth.height());
        return this.translucentDepth;
    }

    @Override
    public void close() {
        this.release();
    }

    private ChaosGpuTexture createDepth(String label, int width, int height) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, ChaosGpuTextureFormat.DEPTH32F, width, height, 1);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private GeometryDepth geometry(String source) {
        GeometryDepth geometry = this.geometryDepths.get(source);
        if (geometry == null) {
            geometry = new GeometryDepth(this.createDepthTarget("avel " + source + " depth"), this.createDepthTarget("avel " + source + " opaque depth"));
            this.clearGeometry(geometry);
            this.geometryDepths.put(source, geometry);
        }
        return geometry;
    }

    private ChaosGpuRenderTarget createDepthTarget(String label) {
        return this.executor.createRenderTarget(label, NO_COLORS, this.createDepth(label, this.depth.width(), this.depth.height()));
    }

    private void clearGeometry(GeometryDepth geometry) {
        this.executor.clearDepth(geometry.fullTarget, FAR_DEPTH);
        this.executor.clearDepth(geometry.opaqueTarget, FAR_DEPTH);
    }

    /** Replaces the depth at the same size, by the first geometry source's full depth when the depth adopts one. */
    private void reallocate() {
        this.framesSinceAllocation = NOT_REALLOCATING;
        ChaosGpuTexture replaced = this.depth;
        ChaosGpuTexture adopted = this.adoptsGeometryDepth ? this.adoptGeometryDepth() : null;
        this.releaseTargets();
        this.depth = adopted != null ? adopted : this.createDepth("avel depthtex0", replaced.width(), replaced.height());
        this.depthTarget = this.executor.createRenderTarget("avel depthtex0", NO_COLORS, this.depth);
        replaced.close();
    }

    private @Nullable ChaosGpuTexture adoptGeometryDepth() {
        for (Map.Entry<String, GeometryDepth> entry : this.geometryDepths.entrySet()) {
            GeometryDepth geometry = entry.getValue();
            ChaosGpuTexture adopted = geometry.full;
            geometry.fullTarget.close();
            geometry.setFull(this.createDepthTarget("avel " + entry.getKey() + " depth"));
            this.executor.clearDepth(geometry.fullTarget, FAR_DEPTH);
            return adopted;
        }
        return null;
    }

    private void releaseTargets() {
        this.releaseRedirectTargets();
        if (this.depthTarget != null) this.depthTarget.close();
        this.depthTarget = null;
    }

    private void release() {
        this.releaseTargets();
        if (this.depth != null) this.depth.close();
        if (this.translucentDepth != null) this.translucentDepth.close();
        for (GeometryDepth geometry : this.geometryDepths.values()) {
            geometry.fullTarget.close();
            geometry.opaqueTarget.close();
            geometry.full.close();
            geometry.opaque.close();
        }
        this.geometryDepths.clear();
        this.depth = null;
        this.translucentDepth = null;
    }

    private static final class GeometryDepth {
        private final ChaosGpuRenderTarget opaqueTarget;
        private final ChaosGpuTexture opaque;
        private final Matrix4f inverseProjection = new Matrix4f();
        private final float[] depthRange = new float[2];
        private ChaosGpuRenderTarget fullTarget;
        private ChaosGpuTexture full;
        private boolean isDrawn;
        private boolean isInScene;
        /** Whether the source set its projection since the last {@link #takeGeometryDepth}. */
        private boolean isCurrent;
        private float near;
        private float far;

        private GeometryDepth(ChaosGpuRenderTarget fullTarget, ChaosGpuRenderTarget opaqueTarget) {
            this.setFull(fullTarget);
            this.opaqueTarget = opaqueTarget;
            this.opaque = opaqueTarget.depthAttachment();
        }

        private void setFull(ChaosGpuRenderTarget fullTarget) {
            this.fullTarget = fullTarget;
            this.full = fullTarget.depthAttachment();
        }
    }

    //#if MC < 26.3
    /** Returns the target of color with the depth, which vanilla draws go into while gbuffers draw; kept per texture. */
    public ChaosGpuRenderTarget redirectTarget(ChaosGpuTexture color) {
        for (int i = 0; i < REDIRECT_TARGETS; i++) {
            if (this.redirectColors[i] == color) return this.redirectTargets[i];
        }
        int slot = this.nextRedirect;
        this.nextRedirect = (slot + 1) % REDIRECT_TARGETS;
        if (this.redirectTargets[slot] != null) this.redirectTargets[slot].close();
        ChaosGpuRenderTarget target = this.executor.createRenderTarget("avel gbuffers redirect", new ChaosGpuTexture[] {color}, this.depth);
        this.redirectColors[slot] = color;
        this.redirectTargets[slot] = target;
        return target;
    }

    private void releaseRedirectTargets() {
        for (int i = 0; i < REDIRECT_TARGETS; i++) {
            if (this.redirectTargets[i] != null) this.redirectTargets[i].close();
            this.redirectTargets[i] = null;
            this.redirectColors[i] = null;
        }
    }
    //#else
    //$$ private void releaseRedirectTargets() {
    //$$ }
    //#endif
}
