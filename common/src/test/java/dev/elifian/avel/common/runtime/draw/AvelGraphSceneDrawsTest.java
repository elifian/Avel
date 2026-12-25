package dev.elifian.avel.common.runtime.draw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.runtime.graph.AvelDrawBinding;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelHostBatch;
import dev.elifian.avel.common.runtime.graph.AvelSlotTable;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState.CullMode;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import org.junit.jupiter.api.Test;

final class AvelGraphSceneDrawsTest {
    private static final int STEP = 3;
    private static final int WIDTH = 640;
    private static final int HEIGHT = 360;
    private static final AvelVertexLayout LAYOUT = new AvelVertexLayout("scene_draws_test", List.of("Position", "Color", "UV0", "UV2", "Normal"), "", false, AvelVertexLayout.NO_CALLER_TEXTURE_UNITS, AvelVertexLayout.ANY_GLSL_VERSION);
    private static final AvelDrawKey FULL_KEY = AvelDrawKey.of(AvelGraphGeometry.ENTITIES, AvelProgramFamily.TEXTURED, null, LAYOUT, AvelAlphaTest.OFF, List.of(), true, true);
    private static final AvelDrawKey BARE_KEY = AvelDrawKey.of(AvelGraphGeometry.ENTITIES, AvelProgramFamily.TEXTURED, null, LAYOUT, AvelAlphaTest.CUTOUT, List.of(), false, false);

    private final List<String> events = new ArrayList<>();

    @Test
    void hostBlendFillsTheDefaultUnderTheNodesPerOutputBlends() {
        FakeBinding binding = new FakeBinding(AvelGraphRaster.SCENE);
        binding.state.blend(0, ChaosGpuBlend.OFF).blend(1, ChaosGpuBlend.ADDITIVE);
        AvelHostBatch batch = batch(ChaosGpuBlend.ALPHA, ChaosGpuRenderState.create().depthTest(ChaosGpuCompare.LESS).depthWrite(false).cullMode(CullMode.NONE).polygonOffset(1.0f, 2.0f), 0);

        new AvelGraphSceneDraws(new RecordingFrame(binding)).begin(recordingPass(), FULL_KEY, batch);

        ChaosGpuRenderState state = binding.state;
        assertSame(ChaosGpuBlend.ALPHA, state.blend());
        assertSame(ChaosGpuBlend.OFF, state.blend(0));
        assertSame(ChaosGpuBlend.ADDITIVE, state.blend(1));
        assertSame(ChaosGpuBlend.ALPHA, state.blend(2));
        assertEquals(ChaosGpuCompare.LESS, state.depthCompare());
        assertFalse(state.depthWriteEnabled());
        assertEquals(CullMode.NONE, state.cullMode());
        assertEquals(2.0f, state.offsetUnits());
        assertEquals(WIDTH, state.viewportWidth());
        assertEquals(HEIGHT, state.viewportHeight());
    }

    @Test
    void nodeDepthStaysWhileCullStillFollowsTheHost() {
        FakeBinding binding = new FakeBinding(new AvelGraphRaster(AvelGraphBlend.HOST, Map.of(), new AvelGraphDepthTest(AvelGraphDepthTest.Compare.LESS_EQUAL, true)));
        binding.state.depthTest(ChaosGpuCompare.LESS_EQUAL).depthWrite(true);
        AvelHostBatch batch = batch(ChaosGpuBlend.OFF, ChaosGpuRenderState.create().depthTest(ChaosGpuCompare.ALWAYS).depthWrite(false).cullMode(CullMode.FRONT), 0);

        new AvelGraphSceneDraws(new RecordingFrame(binding)).begin(recordingPass(), FULL_KEY, batch);

        assertEquals(ChaosGpuCompare.LESS_EQUAL, binding.state.depthCompare());
        assertEquals(true, binding.state.depthWriteEnabled());
        assertEquals(CullMode.FRONT, binding.state.cullMode());
    }

    @Test
    void batchHostFieldsLeftUnsetKeepTheLiveDeviceState() {
        FakeBinding binding = new FakeBinding(AvelGraphRaster.SCENE);

        new AvelGraphSceneDraws(new RecordingFrame(binding)).begin(recordingPass(), FULL_KEY, batch(ChaosGpuBlend.ALPHA, ChaosGpuRenderState.create(), 0));

        assertFalse(binding.state.has(ChaosGpuRenderState.DEPTH_TEST));
        assertFalse(binding.state.has(ChaosGpuRenderState.DEPTH_WRITE));
        assertFalse(binding.state.has(ChaosGpuRenderState.CULL_MODE));
        assertFalse(binding.state.has(ChaosGpuRenderState.POLYGON_OFFSET));
    }

    @Test
    void beginBindsInOrderAndOverridesAttributesTheSourceLacks() {
        FakeBinding binding = new FakeBinding(AvelGraphRaster.SCENE);
        AvelHostBatch batch = batch(ChaosGpuBlend.OFF, ChaosGpuRenderState.create(), 5);
        AvelGraphSceneDraws draws = new AvelGraphSceneDraws(new RecordingFrame(binding));

        assertSame(binding, draws.begin(recordingPass(), BARE_KEY, batch));
        assertNull(draws.begin(recordingPass(), FULL_KEY, batch));
        draws.end(binding);

        assertEquals(List.of("beforeBatch 3", "captureHostState", "setPipeline", "attach", "setRenderState", "bind", "disableAttribute [2]", "constantIntegerAttribute [3, 240, 240]", "writeDrawFlags 5", "writeDrawFlags 0", "restoreHostState"), this.events);
    }

    @Test
    void missingEntryLeavesTheBatchToTheHostUntouched() {
        AvelGraphSceneDraws draws = new AvelGraphSceneDraws(new RecordingFrame(null));

        assertNull(draws.begin(recordingPass(), FULL_KEY, batch(ChaosGpuBlend.OFF, ChaosGpuRenderState.create(), 0)));
        assertEquals(List.of(), this.events);
    }

    private static AvelHostBatch batch(ChaosGpuBlend blend, ChaosGpuRenderState state, int drawFlags) {
        AvelHostBatch batch = new AvelHostBatch();
        batch.set(blend, state, null, drawFlags, null);
        return batch;
    }

    private ChaosGpuRenderPass recordingPass() {
        return (ChaosGpuRenderPass) Proxy.newProxyInstance(ChaosGpuRenderPass.class.getClassLoader(), new Class<?>[] {ChaosGpuRenderPass.class}, (proxy, method, args) -> {
            boolean hasValueArgs = args != null && method.getName().endsWith("Attribute");
            this.events.add(hasValueArgs ? method.getName() + " " + Arrays.toString(args) : method.getName());
            return null;
        });
    }

    private static final class FakeBinding implements AvelDrawBinding {
        private final AvelGraphRaster raster;
        private final ChaosGpuRenderState state = ChaosGpuRenderState.create();
        private final ChaosGpuPipeline pipeline = (ChaosGpuPipeline) Proxy.newProxyInstance(ChaosGpuPipeline.class.getClassLoader(), new Class<?>[] {ChaosGpuPipeline.class}, (proxy, method, args) -> null);

        private FakeBinding(AvelGraphRaster raster) {
            this.raster = raster;
        }

        @Override
        public AvelGraphGeometry geometry() {
            return AvelGraphGeometry.ENTITIES;
        }

        @Override
        public int step() {
            return STEP;
        }

        @Override
        public ChaosGpuPipeline pipeline() {
            return this.pipeline;
        }

        @Override
        public AvelSlotTable slots() {
            return null;
        }

        @Override
        public AvelGraphRaster raster() {
            return this.raster;
        }

        @Override
        public ChaosGpuRenderState renderState() {
            return this.state;
        }

        @Override
        public int[] colorAttachments() {
            return new int[] {0, 1, 2};
        }

        @Override
        public int depthAttachment() {
            return -1;
        }
    }

    private final class RecordingFrame implements AvelGraphSceneDraws.Frame {
        private final AvelDrawBinding binding;

        private RecordingFrame(AvelDrawBinding binding) {
            this.binding = binding;
        }

        @Override
        public boolean isDrawingGeometry() {
            return true;
        }

        @Override
        public int sceneStep() {
            return -1;
        }

        @Override
        public int[] window() {
            return null;
        }

        @Override
        public boolean drawsClass(int sceneStep, AvelGraphGeometry geometry) {
            return this.binding != null;
        }

        @Override
        public AvelDrawBinding lookup(int sceneStep, AvelDrawKey key) {
            return this.binding;
        }

        @Override
        public void beforeBatch(int step) {
            AvelGraphSceneDrawsTest.this.events.add("beforeBatch " + step);
        }

        @Override
        public ChaosGpuRenderTarget attach(ChaosGpuRenderPass pass, AvelDrawBinding binding, @Nullable ChaosGpuTexture depth) {
            AvelGraphSceneDrawsTest.this.events.add("attach");
            return stubTarget();
        }

        @Override
        public void bind(ChaosGpuRenderPass pass, AvelDrawBinding binding, AvelHostBatch batch) {
            AvelGraphSceneDrawsTest.this.events.add("bind");
        }

        @Override
        public void captureHostState() {
            AvelGraphSceneDrawsTest.this.events.add("captureHostState");
        }

        @Override
        public void restoreHostState() {
            AvelGraphSceneDrawsTest.this.events.add("restoreHostState");
        }

        @Override
        public void writeDrawFlags(int flags) {
            AvelGraphSceneDrawsTest.this.events.add("writeDrawFlags " + flags);
        }

        @Override
        public void writeMatrices(Matrix4fc modelView, Matrix4fc projection) {
            AvelGraphSceneDrawsTest.this.events.add("writeMatrices");
        }

        private ChaosGpuRenderTarget stubTarget() {
            return (ChaosGpuRenderTarget) Proxy.newProxyInstance(ChaosGpuRenderTarget.class.getClassLoader(), new Class<?>[] {ChaosGpuRenderTarget.class}, (proxy, method, args) -> switch (method.getName()) {
                case "width" -> WIDTH;
                case "height" -> HEIGHT;
                default -> null;
            });
        }
    }
}
