//#file-if MC < 26.3
package dev.elifian.avel.common.runtime.region;

import dev.elifian.avel.common.api.region.AvelRegionShape;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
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
import org.joml.Matrix3fc;

public final class AvelRegionMask {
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

    private final ChaosGpuExecutor executor;
    private final AvelTargets targets;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState depthState = ChaosGpuRenderState.create().depthWrite(true).depthTest(ChaosGpuCompare.ALWAYS).cullMode(ChaosGpuRenderState.CullMode.NONE).blend(ChaosGpuBlend.OFF);
    private final ChaosGpuRenderState colorState = AvelPassStates.overlayState(ChaosGpuBlend.OFF);
    private final Map<ChaosGpuTexture, ChaosGpuTexture> copies = new IdentityHashMap<>();
    private final List<ChaosGpuTexture> sources = new ArrayList<>();
    private final BiConsumer<ChaosGpuTexture, ChaosGpuTextureFormat> sourceCollector = this::collectSource;
    private ChaosGpuTexture maskDepth;
    private ChaosGpuTexture depthCopy;
    private ChaosGpuPipeline maskPipeline;
    private ChaosGpuPipeline restoreColorPipeline;
    private ChaosGpuPipeline restoreDepthPipeline;
    private int width;
    private int height;

    public AvelRegionMask(ChaosGpuExecutor executor, AvelTargets targets) {
        this.executor = executor;
        this.targets = targets;
    }

    public ChaosGpuTexture depth() {
        return this.maskDepth;
    }

    public void capture(int[] rect, AvelRegionShape shape) {
        this.width = this.targets.width();
        this.height = this.targets.height();
        ensurePipelines();
        ensureDepthTextures();
        collectSources();
        this.executor.captureHostState(this.hostState, HOST_STATE);
        try {
            for (ChaosGpuTexture source : this.sources) this.executor.copyTexture(source, this.copies.get(source), rect[0], rect[1], rect[2], rect[3]);
            this.executor.copyTexture(this.targets.depthTexture(AvelTargets.MAIN_DEPTH), this.depthCopy, rect[0], rect[1], rect[2], rect[3]);
            buildMask(rect, shape);
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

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
        this.copies.clear();
        this.sources.clear();
        closeTexture(this.maskDepth);
        closeTexture(this.depthCopy);
        this.maskDepth = null;
        this.depthCopy = null;
        closePipeline(this.maskPipeline);
        closePipeline(this.restoreColorPipeline);
        closePipeline(this.restoreDepthPipeline);
        this.maskPipeline = null;
        this.restoreColorPipeline = null;
        this.restoreDepthPipeline = null;
    }

    private void buildMask(int[] rect, AvelRegionShape shape) {
        ChaosGpuPipeline pipeline = this.maskPipeline;
        Matrix3fc matrix = shape.screenToSurface();
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel region mask");
        pass.retainRenderTarget();
        try {
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.targets.framebuffer(NO_COLORS, this.maskDepth));
            pass.setRenderState(this.depthState.viewport(rect[0], rect[1], rect[2], rect[3]));
            ChaosGpuTexture mask = shape.mask() == null ? this.targets.blackTexture() : this.executor.minecraftTexture(shape.mask());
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
            pass.setRenderTarget(this.targets.framebuffer(source, null));
            pass.setDrawBuffers(AvelAttachments.sequential(1));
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
            ChaosGpuRenderTarget target = this.targets.framebuffer(NO_COLORS, this.targets.depthTexture(AvelTargets.MAIN_DEPTH));
            pass.setRenderTarget(target);
            pass.setRenderState(this.depthState.viewport(rect[0], rect[1], rect[2], rect[3]));
            pass.bind(this.bindings.clear().texture2D(FIRST_UNIT, this.depthCopy).texture2D(SECOND_UNIT, this.maskDepth));
            pass.uniformInt(pipeline.uniform("avel_saved"), FIRST_UNIT);
            pass.uniformInt(pipeline.uniform("avel_mask"), SECOND_UNIT);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void collectSources() {
        this.sources.clear();
        this.targets.forEachRegionColor(this.sourceCollector);
        this.copies.entrySet().removeIf(entry -> {
            if (this.sources.contains(entry.getKey())) return false;
            entry.getValue().close();
            return true;
        });
    }

    private void collectSource(ChaosGpuTexture source, ChaosGpuTextureFormat format) {
        if (source.width() != this.width || source.height() != this.height) return;
        this.sources.add(source);
        if (this.copies.containsKey(source)) return;
        this.copies.put(source, createTexture("avel region copy", format));
    }

    private void ensureDepthTextures() {
        if (this.maskDepth != null && this.maskDepth.width() == this.width && this.maskDepth.height() == this.height) return;
        closeTexture(this.maskDepth);
        closeTexture(this.depthCopy);
        this.maskDepth = createTexture("avel region mask", ChaosGpuTextureFormat.DEPTH32F);
        this.depthCopy = createTexture("avel region depth copy", ChaosGpuTextureFormat.DEPTH32F);
    }

    private ChaosGpuTexture createTexture(String label, ChaosGpuTextureFormat format) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, format, this.width, this.height, 1);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private void ensurePipelines() {
        if (this.maskPipeline != null) return;
        String vertex = AvelShaderResources.load(VERTEX_SHADER);
        this.maskPipeline = createPipeline("avel region mask", vertex, MASK_SHADER, false);
        this.restoreColorPipeline = createPipeline("avel region restore", vertex, RESTORE_COLOR_SHADER, true);
        this.restoreDepthPipeline = createPipeline("avel region restore depth", vertex, RESTORE_DEPTH_SHADER, false);
    }

    private ChaosGpuPipeline createPipeline(String label, String vertex, String fragmentResource, boolean writesColor) {
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", vertex), ChaosGpuShaderSource.raw(label + " fragment", AvelShaderResources.load(fragmentResource)));
        return this.executor.createPipeline(writesColor ? descriptor.fragmentOutput(OUTPUT_NAME, OUTPUT_LOCATION) : descriptor);
    }

    private static void closeTexture(ChaosGpuTexture texture) {
        if (texture != null) texture.close();
    }

    private static void closePipeline(ChaosGpuPipeline pipeline) {
        if (pipeline != null) pipeline.close();
    }
}
