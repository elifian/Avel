//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.api.region.AvelRegionShape;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3fc;

/**
 * Cuts a shaped region window out of its rectangle: saves the rectangle of the region-cleared color targets and the scene
 * depth before the region view draws, writes the mask depth (near inside the shape, far around it) and afterwards puts
 * the saved pixels back around the shape. Render thread only.
 */
public final class AvelRegionMask {
    /** The textures a shaped window is cut from. */
    public interface Targets {
        /** Hands every render-sized color texture a region window clears to collector, with its format. */
        void forEachRegionColor(BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> collector);

        /** The render-sized scene depth the view draws with. */
        ChaosGpuTexture sceneDepth();
    }

    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String MASK_SHADER = "runtime/region/mask.fsh";
    private static final String RESTORE_COLOR_SHADER = "runtime/region/restore_color.fsh";
    private static final String RESTORE_DEPTH_SHADER = "runtime/region/restore_depth.fsh";
    private static final String OUTPUT_NAME = "avel_fragColor";
    private static final int OUTPUT_LOCATION = 0;
    private static final int HOST_STATE = ChaosGpuHostState.TEXTURE_UNIT | ChaosGpuHostState.RESET_BINDINGS | ChaosGpuHostState.RENDER_STATE;
    private static final int FIRST_UNIT = 0;
    private static final int SECOND_UNIT = 1;
    private static final ChaosGpuTexture[] NO_COLORS = new ChaosGpuTexture[0];
    private static final int[] FIRST_DRAW_BUFFER = {0};

    private final ChaosGpuExecutor executor;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState depthState = ChaosGpuRenderState.create().depthWrite(true).depthTest(ChaosGpuCompare.ALWAYS).cullMode(ChaosGpuRenderState.CullMode.NONE).blend(ChaosGpuBlend.OFF);
    private final ChaosGpuRenderState colorState = ChaosGpuRenderState.create().depthWrite(false).colorWrite(true).depthTest(ChaosGpuCompare.ALWAYS).cullMode(ChaosGpuRenderState.CullMode.NONE).noScissor().blend(ChaosGpuBlend.OFF);
    private final Map<ChaosGpuTexture, ChaosGpuTexture> copies = new IdentityHashMap<>();
    private final Map<ChaosGpuTexture, ChaosGpuRenderTarget> restoreTargets = new IdentityHashMap<>();
    private final List<ChaosGpuTexture> sources = new ArrayList<>();
    private final BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> sourceCollector = this::collectSource;
    private ChaosGpuTexture maskDepth;
    private ChaosGpuRenderTarget maskTarget;
    private ChaosGpuTexture depthCopy;
    private ChaosGpuTexture sceneDepth;
    private ChaosGpuRenderTarget sceneDepthTarget;
    private @Nullable AvelPipelineBuild build;
    private ChaosGpuPipeline maskPipeline;
    private ChaosGpuPipeline restoreColorPipeline;
    private ChaosGpuPipeline restoreDepthPipeline;
    private int width;
    private int height;

    public AvelRegionMask(ChaosGpuExecutor executor) {
        this.executor = executor;
    }

    public ChaosGpuTexture depth() {
        return this.maskDepth;
    }

    /** Starts building the mask shaders on first ask; true once they have linked. */
    public boolean isReady() {
        if (this.maskPipeline != null) return true;
        if (this.build == null) {
            String vertex = AvelShaderResources.load(VERTEX_SHADER);
            this.build = new AvelPipelineBuild(this.executor, pipeline("avel region mask", vertex, MASK_SHADER, false), pipeline("avel region restore", vertex, RESTORE_COLOR_SHADER, true), pipeline("avel region restore depth", vertex, RESTORE_DEPTH_SHADER, false));
        }
        if (!this.build.isReady()) return false;
        ChaosGpuPipeline[] pipelines = this.build.finish();
        this.build = null;
        this.maskPipeline = pipelines[0];
        this.restoreColorPipeline = pipelines[1];
        this.restoreDepthPipeline = pipelines[2];
        return true;
    }

    /**
     * Saves the window rectangle of targets and writes the mask depth of shape there; rect is x, y, width and height.
     * Call once {@link #isReady()}.
     */
    public void capture(int[] rect, AvelRegionShape shape, Targets targets) {
        ChaosGpuTexture sceneDepth = targets.sceneDepth();
        this.width = sceneDepth.width();
        this.height = sceneDepth.height();
        ensureDepthTextures();
        ensureSceneDepthTarget(sceneDepth);
        collectSources(targets);
        this.executor.captureHostState(this.hostState, HOST_STATE);
        try {
            for (ChaosGpuTexture source : this.sources) {
                this.executor.copyTexture(source, this.copies.get(source), rect[0], rect[1], rect[2], rect[3]);
            }
            this.executor.copyTexture(sceneDepth, this.depthCopy, rect[0], rect[1], rect[2], rect[3]);
            buildMask(rect, shape);
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

    /** Puts the pixels saved by the last {@link #capture} back around its shape, inside rect. */
    public void restoreOutside(int[] rect) {
        this.executor.captureHostState(this.hostState, HOST_STATE);
        try {
            for (ChaosGpuTexture source : this.sources) restoreColor(source, rect);
            restoreDepth(rect);
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

    public void close() {
        for (ChaosGpuTexture copy : this.copies.values()) copy.close();
        for (ChaosGpuRenderTarget target : this.restoreTargets.values()) target.close();
        this.copies.clear();
        this.restoreTargets.clear();
        this.sources.clear();
        closeDepthTextures();
        closeTarget(this.sceneDepthTarget);
        this.sceneDepthTarget = null;
        this.sceneDepth = null;
        closePipeline(this.maskPipeline);
        closePipeline(this.restoreColorPipeline);
        closePipeline(this.restoreDepthPipeline);
        this.maskPipeline = null;
        this.restoreColorPipeline = null;
        this.restoreDepthPipeline = null;
        if (this.build != null) this.build.cancel();
        this.build = null;
    }

    private void buildMask(int[] rect, AvelRegionShape shape) {
        ChaosGpuPipeline pipeline = this.maskPipeline;
        Matrix3fc matrix = shape.screenToSurface();
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel region mask");
        pass.retainRenderTarget();
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.maskTarget);
            pass.setRenderState(this.depthState.viewport(rect[0], rect[1], rect[2], rect[3]));
            // The shader samples the mask only with avel_hasMask; any texture not attached here fills the unit otherwise.
            ChaosGpuTexture mask = shape.mask() == null ? this.depthCopy : this.executor.minecraftTexture(shape.mask());
            pass.bind(this.bindings.clear().texture2D(FIRST_UNIT, mask));
            pass.uniformInt(pipeline.uniform("avel_mask"), FIRST_UNIT);
            pass.uniformFloat3(pipeline.uniform("avel_row0"), matrix.m00(), matrix.m10(), matrix.m20());
            pass.uniformFloat3(pipeline.uniform("avel_row1"), matrix.m01(), matrix.m11(), matrix.m21());
            pass.uniformFloat3(pipeline.uniform("avel_row2"), matrix.m02(), matrix.m12(), matrix.m22());
            pass.uniformFloat2(pipeline.uniform("avel_size"), this.width, this.height);
            pass.uniformInt(pipeline.uniform("avel_oval"), shape.isOval() ? 1 : 0);
            pass.uniformInt(pipeline.uniform("avel_hasMask"), shape.mask() == null ? 0 : 1);
            pass.uniformFloat(pipeline.uniform("avel_flip"), shape.flipsMask() ? 1.0f : 0.0f);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void restoreColor(ChaosGpuTexture source, int[] rect) {
        ChaosGpuPipeline pipeline = this.restoreColorPipeline;
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel region restore");
        pass.retainRenderTarget();
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.restoreTargets.get(source));
            pass.setDrawBuffers(FIRST_DRAW_BUFFER);
            pass.setRenderState(this.colorState.viewport(rect[0], rect[1], rect[2], rect[3]));
            pass.bind(this.bindings.clear().texture2D(FIRST_UNIT, this.copies.get(source)).texture2D(SECOND_UNIT, this.maskDepth));
            pass.uniformInt(pipeline.uniform("avel_saved"), FIRST_UNIT);
            pass.uniformInt(pipeline.uniform("avel_mask"), SECOND_UNIT);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void restoreDepth(int[] rect) {
        ChaosGpuPipeline pipeline = this.restoreDepthPipeline;
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel region restore depth");
        pass.retainRenderTarget();
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.sceneDepthTarget);
            pass.setRenderState(this.depthState.viewport(rect[0], rect[1], rect[2], rect[3]));
            pass.bind(this.bindings.clear().texture2D(FIRST_UNIT, this.depthCopy).texture2D(SECOND_UNIT, this.maskDepth));
            pass.uniformInt(pipeline.uniform("avel_saved"), FIRST_UNIT);
            pass.uniformInt(pipeline.uniform("avel_mask"), SECOND_UNIT);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void collectSources(Targets targets) {
        this.sources.clear();
        targets.forEachRegionColor(this.sourceCollector);
        this.copies.entrySet().removeIf(entry -> {
            if (this.sources.contains(entry.getKey())) return false;
            entry.getValue().close();
            this.restoreTargets.remove(entry.getKey()).close();
            return true;
        });
    }

    private void collectSource(ChaosGpuTexture source, ChaosGpuTextureFormat format) {
        if (source.width() != this.width || source.height() != this.height) return;
        this.sources.add(source);
        if (this.copies.containsKey(source)) return;
        this.copies.put(source, createTexture("avel region copy", format));
        this.restoreTargets.put(source, this.executor.createRenderTarget("avel region restore", new ChaosGpuTexture[] {source}, null));
    }

    private void ensureDepthTextures() {
        if (this.maskDepth != null && this.maskDepth.width() == this.width && this.maskDepth.height() == this.height) return;
        closeDepthTextures();
        this.maskDepth = createTexture("avel region mask", ChaosGpuTextureFormat.DEPTH32F);
        this.maskTarget = this.executor.createRenderTarget("avel region mask", NO_COLORS, this.maskDepth);
        this.depthCopy = createTexture("avel region depth copy", ChaosGpuTextureFormat.DEPTH32F);
    }

    private void ensureSceneDepthTarget(ChaosGpuTexture sceneDepth) {
        if (this.sceneDepth == sceneDepth) return;
        closeTarget(this.sceneDepthTarget);
        this.sceneDepth = sceneDepth;
        this.sceneDepthTarget = this.executor.createRenderTarget("avel region restore depth", NO_COLORS, sceneDepth);
    }

    private void closeDepthTextures() {
        closeTarget(this.maskTarget);
        closeTexture(this.maskDepth);
        closeTexture(this.depthCopy);
        this.maskTarget = null;
        this.maskDepth = null;
        this.depthCopy = null;
    }

    private ChaosGpuTexture createTexture(String label, ChaosGpuTextureFormat format) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, format, this.width, this.height, 1);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private static ChaosGpuPipelineDescriptor pipeline(String label, String vertex, String fragmentResource, boolean writesColor) {
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", vertex), ChaosGpuShaderSource.raw(label + " fragment", AvelShaderResources.load(fragmentResource)));
        return writesColor ? descriptor.fragmentOutput(OUTPUT_NAME, OUTPUT_LOCATION) : descriptor;
    }

    private static void closeTexture(ChaosGpuTexture texture) {
        if (texture != null) texture.close();
    }

    private static void closeTarget(ChaosGpuRenderTarget target) {
        if (target != null) target.close();
    }

    private static void closePipeline(ChaosGpuPipeline pipeline) {
        if (pipeline != null) pipeline.close();
    }
}
