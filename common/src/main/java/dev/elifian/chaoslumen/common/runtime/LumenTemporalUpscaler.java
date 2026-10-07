package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.runtime.texture.LumenTargets;
import dev.elifian.chaoslumen.common.world.LumenFrameInput;
import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

final class LumenTemporalUpscaler {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String RECONSTRUCT_SHADER = "runtime/fsr/reconstruct.fsh";
    private static final String ACCUMULATE_SHADER = "runtime/fsr/accumulate.fsh";
    private static final String SCATTER_SHADER = "runtime/fsr/scatter.csh";
    private static final String SCATTERED_DEPTH_DEFINE = "#version 330\n#define LUMEN_SCATTERED_DEPTH";
    private static final int MAIN_DEPTH = 0;
    private static final int DEPTH_WITHOUT_TRANSLUCENTS = 1;
    private static final int COLOR_UNIT = 0;
    private static final int DEPTH_UNIT = 1;
    private static final int SOLID_DEPTH_UNIT = 2;
    private static final int TERRAIN_DEPTH_UNIT = 3;
    private static final int SWAY_UNIT = 4;
    private static final int MOTION_UNIT = 1;
    private static final int REACTIVE_UNIT = 2;
    private static final int HISTORY_UNIT = 3;
    private static final int PREVIOUS_DEPTH_UNIT = 4;
    private static final int IMAGE_UNIT = 0;
    private static final int WORK_GROUP_SIZE = 8;
    private static final int RECONSTRUCT_OUTPUTS = 2;
    private static final int ACCUMULATE_OUTPUTS = 1;
    private static final int SINGLE_LEVEL = 1;
    private static final int HISTORY_COUNT = 2;
    private static final float BASE_ACCUMULATION = 16.0F;
    private static final float MAX_ACCUMULATION = 64.0F;
    private static final double TELEPORT_DISTANCE_SQUARED = 16.0 * 16.0;
    private static final int BASE_PHASE_COUNT = 8;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState state = LumenPassStates.overlayState(ChaosGpuBlend.OFF);
    private final ChaosGpuTexture[] history = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderTarget[] historyTargets = new ChaosGpuRenderTarget[HISTORY_COUNT];
    private final ChaosGpuTexture[] motion = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderTarget[] reconstructTargets = new ChaosGpuRenderTarget[HISTORY_COUNT];
    private final Matrix4f inverseProjection = new Matrix4f();
    private ChaosGpuTexture reactive;
    private ChaosGpuTexture scatteredDepth;
    private ChaosGpuPipeline reconstructPipeline;
    private ChaosGpuPipeline scatterPipeline;
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f currentViewProjection = new Matrix4f();
    private final Matrix4f reprojection = new Matrix4f();
    private ChaosGpuPipeline pipeline;
    private boolean hasFailed;
    private boolean hasHistory;
    private boolean hasPreviousFrame;
    private int current;
    private int phase;
    private float jitterX;
    private float jitterY;
    private float maxAccumulation = BASE_ACCUMULATION;
    private double previousX;
    private double previousY;
    private double previousZ;

    LumenTemporalUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter) {
        this.executor = executor;
        this.problemReporter = problemReporter;
    }

    boolean isAvailable() {
        if (this.pipeline == null && !this.hasFailed) {
            createPipeline();
        }
        return !this.hasFailed;
    }

    void beginFrame(LumenFrameInput input, int inputWidth, int outputWidth) {
        float ratio = (float) outputWidth / Math.max(1, inputWidth);
        int phaseCount = Math.max(BASE_PHASE_COUNT, (int) Math.ceil(BASE_PHASE_COUNT * ratio * ratio));
        this.phase = (this.phase + 1) % phaseCount;
        this.maxAccumulation = Math.min(MAX_ACCUMULATION, BASE_ACCUMULATION * ratio * ratio);
        this.jitterX = halton(this.phase + 1, 2) - 0.5F;
        this.jitterY = halton(this.phase + 1, 3) - 0.5F;

        Vec3 position = input.camera.getPosition();
        this.currentViewProjection.set(input.projection).mul(input.modelView);
        this.inverseProjection.set(input.projection).invert();
        double dx = position.x - this.previousX;
        double dy = position.y - this.previousY;
        double dz = position.z - this.previousZ;
        if (!this.hasPreviousFrame || dx * dx + dy * dy + dz * dz > TELEPORT_DISTANCE_SQUARED) {
            this.hasHistory = false;
            this.previousViewProjection.set(this.currentViewProjection);
            dx = 0.0;
            dy = 0.0;
            dz = 0.0;
        }
        this.reprojection.set(this.currentViewProjection).invert()
                .translateLocal((float) dx, (float) dy, (float) dz)
                .mulLocal(this.previousViewProjection);
        this.previousViewProjection.set(this.currentViewProjection);
        this.previousX = position.x;
        this.previousY = position.y;
        this.previousZ = position.z;
        this.hasPreviousFrame = true;
    }

    float jitterX() {
        return this.jitterX;
    }

    float jitterY() {
        return this.jitterY;
    }

    ChaosGpuTexture resolve(ChaosGpuTexture color, LumenTargets targets, int outputWidth, int outputHeight) {
        ensureInputTextures(color.width(), color.height());
        ensureHistory(outputWidth, outputHeight);
        int previous = this.current;
        this.current = 1 - this.current;
        reconstruct(color, targets);
        if (this.scatterPipeline != null) {
            scatterPreviousDepth(color.width(), color.height());
        }
        accumulate(color, previous, outputWidth, outputHeight);
        this.hasHistory = true;
        return this.history[this.current];
    }

    private void reconstruct(ChaosGpuTexture color, LumenTargets targets) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("lumen fsr2 reconstruct");
        try {
            ChaosGpuPipeline pipeline = this.reconstructPipeline;
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.reconstructTargets[this.current]);
            pass.setDrawBuffers(LumenAttachments.sequential(this.scatterPipeline != null ? RECONSTRUCT_OUTPUTS + 1
                    : RECONSTRUCT_OUTPUTS));
            pass.setRenderState(this.state.viewport(0, 0, color.width(), color.height()));
            pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color)
                    .texture2D(DEPTH_UNIT, targets.depthTexture(MAIN_DEPTH))
                    .texture2D(SOLID_DEPTH_UNIT, targets.depthTexture(DEPTH_WITHOUT_TRANSLUCENTS))
                    .texture2D(TERRAIN_DEPTH_UNIT, targets.depthTexture(LumenTargets.DEPTH_OPAQUE_TERRAIN))
                    .texture2D(SWAY_UNIT, targets.swayMotionTexture()));
            pass.uniformInt(pipeline.uniform("lumen_sway"), SWAY_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_color"), COLOR_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_depth"), DEPTH_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_depthSolid"), SOLID_DEPTH_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_depthTerrain"), TERRAIN_DEPTH_UNIT);
            pass.uniformMatrix4(pipeline.uniform("lumen_reprojection"), this.reprojection);
            pass.uniformMatrix4(pipeline.uniform("lumen_inverseProjection"), this.inverseProjection);
            pass.uniformFloat2(pipeline.uniform("lumen_inputSize"), color.width(), color.height());
            pass.uniformFloat2(pipeline.uniform("lumen_jitter"), this.jitterX, this.jitterY);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void scatterPreviousDepth(int width, int height) {
        ChaosGpuComputePass pass = this.executor.beginComputePass("lumen fsr2 previous depth");
        try {
            pass.setPipeline(this.scatterPipeline);
            pass.bind(this.bindings.clear().texture2D(MOTION_UNIT, this.motion[this.current])
                    .image(IMAGE_UNIT, this.scatteredDepth, 0, true, ChaosGpuTextureFormat.R32UI));
            pass.uniformInt(this.scatterPipeline.uniform("lumen_motion"), MOTION_UNIT);
            pass.uniformFloat2(this.scatterPipeline.uniform("lumen_inputSize"), width, height);
            int groupsX = (width + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE;
            int groupsY = (height + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE;
            pass.dispatch(groupsX, groupsY, 1);
            pass.barrier(ChaosGpuBarrier.TEXTURE_FETCH);
        } finally {
            pass.close();
        }
    }

    private void accumulate(ChaosGpuTexture color, int previous, int outputWidth, int outputHeight) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("lumen fsr2 accumulate");
        try {
            ChaosGpuPipeline pipeline = this.pipeline;
            ChaosGpuTexture previousDepth = this.scatterPipeline != null ? this.scatteredDepth : this.motion[previous];
            pass.setPipeline(pipeline);
            pass.setRenderTarget(this.historyTargets[this.current]);
            pass.setDrawBuffers(LumenAttachments.sequential(ACCUMULATE_OUTPUTS));
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color)
                    .texture2D(MOTION_UNIT, this.motion[this.current])
                    .texture2D(REACTIVE_UNIT, this.reactive)
                    .texture2D(HISTORY_UNIT, this.history[previous])
                    .texture2D(PREVIOUS_DEPTH_UNIT, previousDepth));
            pass.uniformInt(pipeline.uniform("lumen_color"), COLOR_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_motion"), MOTION_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_reactive"), REACTIVE_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_history"), HISTORY_UNIT);
            pass.uniformInt(pipeline.uniform("lumen_previousDepth"), PREVIOUS_DEPTH_UNIT);
            pass.uniformFloat2(pipeline.uniform("lumen_jitter"), this.jitterX, this.jitterY);
            pass.uniformFloat2(pipeline.uniform("lumen_inputSize"), color.width(), color.height());
            pass.uniformFloat2(pipeline.uniform("lumen_outputSize"), outputWidth, outputHeight);
            pass.uniformFloat(pipeline.uniform("lumen_hasHistory"), this.hasHistory ? 1.0F : 0.0F);
            pass.uniformFloat(pipeline.uniform("lumen_maxAccumulation"), this.maxAccumulation);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    void close() {
        closeHistory();
        closeInputTextures();
        for (ChaosGpuPipeline created : new ChaosGpuPipeline[] {this.pipeline, this.reconstructPipeline,
                this.scatterPipeline}) {
            if (created != null) {
                created.close();
            }
        }
        this.pipeline = null;
        this.reconstructPipeline = null;
        this.scatterPipeline = null;
    }

    private void ensureHistory(int width, int height) {
        if (this.history[0] != null && this.history[0].width() == width && this.history[0].height() == height) {
            return;
        }
        closeHistory();
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.history[index] = this.executor.createTexture2D("lumen temporal history", ChaosGpuTextureFormat.RGBA16F,
                    width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.history[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.historyTargets[index] = this.executor.createRenderTarget("lumen temporal history",
                    new ChaosGpuTexture[] {this.history[index]}, null);
        }
        this.hasHistory = false;
    }

    private void ensureInputTextures(int width, int height) {
        if (this.motion[0] != null && this.motion[0].width() == width && this.motion[0].height() == height) {
            return;
        }
        closeInputTextures();
        this.reactive = inputTexture("lumen fsr2 reactive", ChaosGpuTextureFormat.R8, width, height);
        if (this.scatterPipeline != null) {
            this.scatteredDepth = inputTexture("lumen fsr2 previous depth", ChaosGpuTextureFormat.R32UI, width,
                    height);
        }
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.motion[index] = inputTexture("lumen fsr2 motion", ChaosGpuTextureFormat.RGBA16F, width, height);
            this.reconstructTargets[index] = this.executor.createRenderTarget("lumen fsr2 reconstruct",
                    this.scatteredDepth != null
                            ? new ChaosGpuTexture[] {this.motion[index], this.reactive, this.scatteredDepth}
                            : new ChaosGpuTexture[] {this.motion[index], this.reactive}, null);
        }
        this.hasHistory = false;
    }

    private ChaosGpuTexture inputTexture(String label, ChaosGpuTextureFormat format, int width, int height) {
        ChaosGpuTexture texture = this.executor.createTexture2D(label, format, width, height, SINGLE_LEVEL);
        this.executor.setSampler(texture, ChaosGpuSampler.NEAREST_CLAMP);
        return texture;
    }

    private void closeInputTextures() {
        for (int index = 0; index < HISTORY_COUNT; index++) {
            if (this.reconstructTargets[index] != null) {
                this.reconstructTargets[index].close();
                this.motion[index].close();
                this.reconstructTargets[index] = null;
                this.motion[index] = null;
            }
        }
        for (ChaosGpuTexture texture : new ChaosGpuTexture[] {this.reactive, this.scatteredDepth}) {
            if (texture != null) {
                texture.close();
            }
        }
        this.reactive = null;
        this.scatteredDepth = null;
    }

    private void closeHistory() {
        for (int index = 0; index < HISTORY_COUNT; index++) {
            if (this.historyTargets[index] != null) {
                this.historyTargets[index].close();
                this.history[index].close();
                this.historyTargets[index] = null;
                this.history[index] = null;
            }
        }
        this.hasHistory = false;
    }

    private void createPipeline() {
        try {
            boolean canScatter = this.executor.supports(ChaosGpuFeature.COMPUTE)
                    && this.executor.supports(ChaosGpuFeature.SHADER_IMAGE);
            String vertex = LumenShaderResources.load(VERTEX_SHADER);
            String accumulate = LumenShaderResources.load(ACCUMULATE_SHADER);
            String reconstruct = LumenShaderResources.load(RECONSTRUCT_SHADER);
            if (canScatter) {
                this.scatterPipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.compute(
                        "lumen fsr2 previous depth", ChaosGpuShaderSource.raw("lumen fsr2 previous depth",
                                LumenShaderResources.load(SCATTER_SHADER))));
                accumulate = accumulate.replaceFirst("#version 150", SCATTERED_DEPTH_DEFINE);
                reconstruct = reconstruct.replaceFirst("#version 150", SCATTERED_DEPTH_DEFINE);
            }
            ChaosGpuPipelineDescriptor reconstructDescriptor = ChaosGpuPipelineDescriptor.draw(
                    "lumen fsr2 reconstruct", ChaosGpuShaderSource.raw("lumen fsr2 vertex", vertex),
                    ChaosGpuShaderSource.raw("lumen fsr2 reconstruct", reconstruct))
                    .fragmentOutput("lumen_motion", 0).fragmentOutput("lumen_reactive", 1);
            if (canScatter) {
                reconstructDescriptor.fragmentOutput("lumen_previousDepthClear", 2);
            }
            this.reconstructPipeline = this.executor.createPipeline(reconstructDescriptor);
            this.pipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw("lumen fsr2 accumulate",
                    ChaosGpuShaderSource.raw("lumen fsr2 vertex", vertex),
                    ChaosGpuShaderSource.raw("lumen fsr2 accumulate", accumulate))
                    .fragmentOutput("lumen_fragColor", 0));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot build the FSR 2 upscaler", exception);
            this.problemReporter.accept("FSR 2 is unavailable, using FSR 1: " + exception.getMessage());
            this.hasFailed = true;
            for (ChaosGpuPipeline created : new ChaosGpuPipeline[] {this.pipeline, this.reconstructPipeline,
                    this.scatterPipeline}) {
                if (created != null) {
                    created.close();
                }
            }
            this.pipeline = null;
            this.reconstructPipeline = null;
            this.scatterPipeline = null;
            LumenRuntimeManager.get().disableTemporalUpscale();
        }
    }

    private static float halton(int index, int base) {
        float result = 0.0F;
        float fraction = 1.0F;
        for (int value = index; value > 0; value /= base) {
            fraction /= base;
            result += fraction * (value % base);
        }
        return result;
    }
}
