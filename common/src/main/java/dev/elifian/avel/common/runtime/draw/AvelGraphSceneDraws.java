package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.runtime.graph.AvelDrawBinding;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelHostBatch;
import dev.elifian.avel.common.runtime.graph.AvelSceneDraws;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;

/** Binds pack programs of the bound plan for host batches; one instance per bound plan, render thread only. */
public final class AvelGraphSceneDraws implements AvelSceneDraws {
    private static final String UV0_ATTRIBUTE = "UV0";
    private static final String LIGHT_ATTRIBUTE = "UV2";
    private static final int UNRESOLVED = -2;
    private static final int ABSENT = -1;
    /** Full block and sky light, as packed lightmap coordinates. */
    private static final int FULL_LIGHT = 240;

    /** The running pack frame a bind draws into; {@link AvelPlanSceneFrame} in play, a recording fake in tests. */
    public interface Frame {
        /** Reports whether world geometry is drawing inside a pack frame now. */
        boolean isDrawingGeometry();

        /** Returns the free scene step whose source is drawing (shadow, custom views), or -1. */
        int sceneStep();

        /** Reports whether a node of the step, or of the class's segment when the step is -1, draws the class this frame. */
        boolean drawsClass(int sceneStep, AvelGraphGeometry geometry);

        /** Returns the open region window as x, y, width and height, the viewport of segment draws inside it, or null. */
        int @Nullable [] window();

        /** Returns the scene step's entry for the key, or the entry of the key's segment member when the step is -1. */
        @Nullable AvelDrawBinding lookup(int sceneStep, AvelDrawKey key);

        /** Issues the barriers of the binding's step before its first batch. */
        void beforeBatch(int step);

        /** Sets the binding's attachments as the pass's render target, with {@code depth} in place of its depth when set. */
        ChaosGpuRenderTarget attach(ChaosGpuRenderPass pass, AvelDrawBinding binding, @Nullable ChaosGpuTexture depth);

        /** Binds every slot of the binding, the batch albedo included, into the pass whose pipeline is set. */
        void bind(ChaosGpuRenderPass pass, AvelDrawBinding binding, AvelHostBatch batch);

        /** Saves the render state and texture unit the host set before the batch. */
        void captureHostState();

        void restoreHostState();

        void writeDrawFlags(int flags);

        void writeMatrices(Matrix4fc modelView, Matrix4fc projection);
    }

    private final Frame frame;
    private int[] uv0Locations = new int[0];
    private int[] lightLocations = new int[0];
    private @Nullable AvelDrawBinding bound;

    public AvelGraphSceneDraws(Frame frame) {
        this.frame = frame;
    }

    @Override
    public boolean covers(AvelDrawKey key) {
        return this.bound == null && this.frame.isDrawingGeometry() && this.frame.drawsClass(this.frame.sceneStep(), key.geometry());
    }

    @Override
    public @Nullable AvelDrawBinding begin(ChaosGpuRenderPass pass, AvelDrawKey key, AvelHostBatch batch) {
        if (this.bound != null || !this.frame.isDrawingGeometry()) return null;
        AvelDrawBinding binding = this.frame.lookup(this.frame.sceneStep(), key);
        if (binding == null) return null;
        this.frame.beforeBatch(binding.step());
        this.frame.captureHostState();
        this.bound = binding;
        pass.setPipeline(binding.pipeline());
        ChaosGpuRenderTarget target = this.frame.attach(pass, binding, batch.depth());
        pass.setRenderState(mergeHostState(binding, batch, target, this.frame.window()));
        this.frame.bind(pass, binding, batch);
        overrideMissingAttributes(pass, key);
        this.frame.writeDrawFlags(batch.drawFlags());
        return binding;
    }

    @Override
    public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
        this.frame.writeMatrices(modelView, projection);
    }

    @Override
    public void end(AvelDrawBinding binding) {
        this.bound = null;
        this.frame.writeDrawFlags(0);
        this.frame.restoreHostState();
    }

    /**
     * Writes the batch's state into the fields the binding's own state leaves to the host: the default blend under the
     * node's per-output blends, depth when the raster takes it from the host, and always cull and polygon offset. Fields
     * the batch leaves unset stay as the device has them, which is how GL hosts on 1.x keep their live depth and cull.
     * The viewport is the region window when one is given, else the whole target.
     */
    static ChaosGpuRenderState mergeHostState(AvelDrawBinding binding, AvelHostBatch batch, ChaosGpuRenderTarget target, int @Nullable [] window) {
        ChaosGpuRenderState state = binding.renderState();
        ChaosGpuRenderState host = batch.state();
        if (binding.raster().blend().isHost()) state.blend(batch.blend());
        if (binding.raster().depthTest().isHost()) {
            if (host.has(ChaosGpuRenderState.DEPTH_TEST)) state.depthTest(host.depthCompare());
            else if (host.has(ChaosGpuRenderState.DEPTH_TEST_LEQUAL)) state.depthTest(ChaosGpuCompare.LESS_EQUAL);
            if (host.has(ChaosGpuRenderState.DEPTH_WRITE)) state.depthWrite(host.depthWriteEnabled());
        }
        if (host.has(ChaosGpuRenderState.CULL_MODE)) state.cullMode(host.cullMode());
        else if (host.has(ChaosGpuRenderState.CULL)) state.cullMode(ChaosGpuRenderState.CullMode.BACK);
        if (host.has(ChaosGpuRenderState.POLYGON_OFFSET)) state.polygonOffset(host.offsetFactor(), host.offsetUnits());
        return window == null ? state.viewport(0, 0, target.width(), target.height()) : state.viewport(window[0], window[1], window[2], window[3]);
    }

    /** A layout that declares uv0 or light the source does not supply reads zero uv0 and full light instead. */
    private void overrideMissingAttributes(ChaosGpuRenderPass pass, AvelDrawKey key) {
        if (key.hasUv0() && key.hasLight()) return;
        int slot = key.slot();
        if (this.uv0Locations.length <= slot) {
            int size = AvelDrawKey.count();
            this.uv0Locations = grown(this.uv0Locations, size);
            this.lightLocations = grown(this.lightLocations, size);
        }
        if (this.uv0Locations[slot] == UNRESOLVED) {
            List<String> attributes = key.layout().attributes();
            this.uv0Locations[slot] = key.hasUv0() ? ABSENT : attributes.indexOf(UV0_ATTRIBUTE);
            this.lightLocations[slot] = key.hasLight() ? ABSENT : attributes.indexOf(LIGHT_ATTRIBUTE);
        }
        if (this.uv0Locations[slot] >= 0) pass.disableAttribute(this.uv0Locations[slot]);
        if (this.lightLocations[slot] >= 0) pass.constantIntegerAttribute(this.lightLocations[slot], FULL_LIGHT, FULL_LIGHT);
    }

    private static int[] grown(int[] locations, int size) {
        int[] grown = Arrays.copyOf(locations, size);
        Arrays.fill(grown, locations.length, size, UNRESOLVED);
        return grown;
    }
}
