package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.frame.AvelLightChanges;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.avel.common.world.AvelFrameInput;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBarrier;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuComputePass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class AvelTemporalUpscaler {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String RECONSTRUCT_SHADER = "runtime/fsr/reconstruct.glsl";
    private static final String ACCUMULATE_SHADER = "runtime/fsr/accumulate.glsl";
    private static final String SCATTER_SHADER = "runtime/fsr/scatter.csh";
    private static final String TAA_SHADER = "runtime/fsr/taa.glsl";
    private static final String FRAGMENT_VERSION = "#version 150";
    private static final String COMPUTE_HEADER = "#version 430\n#define AVEL_COMPUTE\n#define AVEL_SCATTERED_DEPTH";
    private static final int COLOR_UNIT = 0;
    private static final int DEPTH_UNIT = 1;
    private static final int SOLID_DEPTH_UNIT = 2;
    private static final int TERRAIN_DEPTH_UNIT = 3;
    private static final int SWAY_UNIT = 4;
    private static final int DISTANT_DEPTH_UNIT = 5;
    private static final int TAA_HISTORY_UNIT = 6;
    private static final int PREVIOUS_MOTION_UNIT = 6;
    private static final int LUMA_HISTORY_UNIT = 7;
    private static final int MOTION_UNIT = 1;
    private static final int REACTIVE_UNIT = 2;
    private static final int HISTORY_UNIT = 3;
    private static final int PREVIOUS_DEPTH_UNIT = 4;
    private static final int PREVIOUS_REACTIVE_UNIT = 5;
    private static final int PREVIOUS_LOCK_UNIT = 6;
    private static final int SCATTER_IMAGE = 0;
    private static final int MOTION_IMAGE = 0;
    private static final int REACTIVE_IMAGE = 1;
    private static final int PREVIOUS_DEPTH_IMAGE = 2;
    private static final int LUMA_HISTORY_IMAGE = 3;
    private static final int OUTPUT_IMAGE = 0;
    private static final int LOCK_IMAGE = 1;
    private static final int WORK_GROUP_SIZE = 8;
    private static final int RECONSTRUCT_OUTPUTS = 3;
    private static final int ACCUMULATE_OUTPUTS = 2;
    private static final int TAA_OUTPUTS = 1;
    private static final int SINGLE_LEVEL = 1;
    private static final int HISTORY_COUNT = 2;
    private static final float LOCK_LIFETIME = 0.1F;
    private static final float BASE_ACCUMULATION = 16.0F;
    private static final float MIN_ACCUMULATION = 4.0F;
    private static final float MAX_ACCUMULATION = 64.0F;
    private static final double REFERENCE_FRAME_SECONDS = 1.0 / 120.0;
    private static final float MIN_FRAME_SCALE = 0.25F;
    private static final float MAX_FRAME_SCALE = 4.0F;
    private static final double FRAME_SMOOTHING_FALLING = 0.15;
    private static final double FRAME_SMOOTHING_RISING = 0.5;
    private static final float MAX_CLIP_GAMMA = 8.0F;
    private static final float CLIP_GAMMA_REFERENCE_SCALE = 0.7F;
    private static final float MIN_CLAMP_FLOOR = 0.25F;
    private static final double TELEPORT_DISTANCE_SQUARED = 16.0 * 16.0;
    private static final int BASE_PHASE_COUNT = 8;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState state = AvelPassStates.overlayState(ChaosGpuBlend.OFF);
    private final ChaosGpuTexture[] history = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuTexture[] locks = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderTarget[] historyTargets = new ChaosGpuRenderTarget[HISTORY_COUNT];
    private final ChaosGpuTexture[] motion = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuTexture[] reactive = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuTexture[] lumaHistory = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderTarget[] reconstructTargets = new ChaosGpuRenderTarget[HISTORY_COUNT];
    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f distantInverseProjection = new Matrix4f();
    private ChaosGpuTexture scatteredDepth;
    private ChaosGpuPipeline reconstructPipeline;
    private ChaosGpuPipeline scatterPipeline;
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f currentViewProjection = new Matrix4f();
    private final Matrix4f viewReprojection = new Matrix4f();
    private float projectionScale;
    private ChaosGpuPipeline pipeline;
    private ChaosGpuPipeline taaPipeline;
    private TemporalUniforms reconstructUniforms;
    private TemporalUniforms accumulateUniforms;
    private TemporalUniforms taaUniforms;
    private TemporalUniforms scatterUniforms;
    private boolean hasFailed;
    private boolean isCompute;
    private boolean hasHistory;
    private boolean hasPreviousFrame;
    private int current;
    private int phase;
    private float lockDecay;
    private float jitterX;
    private float jitterY;
    private float maxAccumulation = BASE_ACCUMULATION;
    private float frameScale = 1.0F;
    private float clipGamma = 1.0F;
    private float clampFloor = 1.0F;
    private long lastFrameNanos;
    private double smoothedFrameSeconds = REFERENCE_FRAME_SECONDS;
    private double previousX;
    private double previousY;
    private double previousZ;

    AvelTemporalUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter) {
        this.executor = executor;
        this.problemReporter = problemReporter;
    }

    boolean isAvailable() {
        if (this.pipeline == null && !this.hasFailed) createPipeline();
        return !this.hasFailed;
    }

    public void beginFrame(AvelFrameInput input, int inputWidth, int outputWidth) {
        float ratio = (float) outputWidth / Math.max(1, inputWidth);
        int phaseCount = Math.max(BASE_PHASE_COUNT, (int) Math.ceil(BASE_PHASE_COUNT * ratio * ratio));
        this.phase = (this.phase + 1) % phaseCount;
        this.lockDecay = LOCK_LIFETIME / phaseCount;
        updateFrameTiming();
        this.maxAccumulation = Mth.clamp(BASE_ACCUMULATION * ratio * ratio / this.frameScale, MIN_ACCUMULATION, MAX_ACCUMULATION);
        this.clipGamma = Math.min(staticClipGamma() * Math.max(1.0F, CLIP_GAMMA_REFERENCE_SCALE * ratio), MAX_CLIP_GAMMA);
        this.clampFloor = Mth.clamp((this.clipGamma - 1.5F) / 2.0F, MIN_CLAMP_FLOOR, 1.0F);
        this.jitterX = halton(this.phase + 1, 2) - 0.5F;
        this.jitterY = halton(this.phase + 1, 3) - 0.5F;

        Vec3 position = input.camera.getPosition();
        this.currentViewProjection.set(input.projection).mul(input.modelView);
        this.inverseProjection.set(input.projection).invert();
        this.projectionScale = input.projection.m11();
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
        this.viewReprojection.set(input.modelView)
                .invert()
                .translateLocal((float) dx, (float) dy, (float) dz)
                .mulLocal(this.previousViewProjection);
        this.previousViewProjection.set(this.currentViewProjection);
        this.previousX = position.x;
        this.previousY = position.y;
        this.previousZ = position.z;
        this.hasPreviousFrame = true;
    }

    private void updateFrameTiming() {
        long now = System.nanoTime();
        long previous = this.lastFrameNanos;
        this.lastFrameNanos = now;
        if (previous == 0L) return;
        double seconds = (now - previous) / 1.0E9;
        double constant = seconds < this.smoothedFrameSeconds ? FRAME_SMOOTHING_FALLING : FRAME_SMOOTHING_RISING;
        this.smoothedFrameSeconds += (seconds - this.smoothedFrameSeconds) * Math.min(1.0, seconds / constant);
        this.frameScale = Mth.clamp((float) (seconds / REFERENCE_FRAME_SECONDS), MIN_FRAME_SCALE, MAX_FRAME_SCALE);
    }

    private float staticClipGamma() {
        double fps = 1.0 / Math.max(this.smoothedFrameSeconds, 1.0E-4);
        float gamma = 1.7F;
        gamma = mix(gamma, 2.5F, smoothstep(92.0, 108.0, fps));
        gamma = mix(gamma, 3.5F, smoothstep(142.0, 158.0, fps));
        return mix(gamma, 6.0F, smoothstep(192.0, 208.0, fps));
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float smoothstep(double from, double to, double value) {
        double t = Mth.clamp((value - from) / (to - from), 0.0, 1.0);
        return (float) (t * t * (3.0 - 2.0 * t));
    }

    public float jitterX() {
        return this.jitterX;
    }

    public float jitterY() {
        return this.jitterY;
    }

    ChaosGpuTexture resolve(ChaosGpuTexture color, AvelTargets targets, int outputWidth, int outputHeight) {
        ensureHistory(outputWidth, outputHeight);
        int previous = this.current;
        this.current = 1 - this.current;
        boolean isScaled = color.width() != outputWidth || color.height() != outputHeight;
        if (isScaled) ensureInputTextures(color.width(), color.height());
        if (this.isCompute) {
            resolveInCompute(color, targets, previous, isScaled, outputWidth, outputHeight);
        } else if (isScaled) {
            drawFullscreen("avel temporal upscale reconstruct", this.reconstructTargets[this.current], RECONSTRUCT_OUTPUTS, color.width(), color.height(), pass -> reconstruct(pass, color, targets, previous));
            drawFullscreen("avel temporal upscale accumulate", this.historyTargets[this.current], ACCUMULATE_OUTPUTS, outputWidth, outputHeight, pass -> accumulate(pass, color, previous, outputWidth, outputHeight));
        } else {
            drawFullscreen("avel taa", this.historyTargets[this.current], TAA_OUTPUTS, color.width(), color.height(), pass -> antiAlias(pass, color, targets, previous));
        }
        this.hasHistory = true;
        return this.history[this.current];
    }

    private void resolveInCompute(ChaosGpuTexture color, AvelTargets targets, int previous, boolean isScaled, int outputWidth, int outputHeight) {
        ChaosGpuComputePass pass = this.executor.beginComputePass(isScaled ? "avel temporal upscale" : "avel taa");
        try {
            if (isScaled) {
                reconstruct(pass, color, targets, previous);
                pass.bind(this.bindings.clear().image(MOTION_IMAGE, this.motion[this.current], 0, true, ChaosGpuTextureFormat.RGBA16F).image(REACTIVE_IMAGE, this.reactive[this.current], 0, true, ChaosGpuTextureFormat.RGBA8).image(PREVIOUS_DEPTH_IMAGE, this.scatteredDepth, 0, true, ChaosGpuTextureFormat.R32UI).image(LUMA_HISTORY_IMAGE, this.lumaHistory[this.current], 0, true, ChaosGpuTextureFormat.RGBA8));
                dispatch(pass, color.width(), color.height());
                pass.barrier(ChaosGpuBarrier.SHADER_IMAGE_ACCESS | ChaosGpuBarrier.TEXTURE_FETCH);
                scatterPreviousDepth(pass, color.width(), color.height());
                pass.barrier(ChaosGpuBarrier.SHADER_IMAGE_ACCESS | ChaosGpuBarrier.TEXTURE_FETCH);
                accumulate(pass, color, previous, outputWidth, outputHeight);
                pass.bind(this.bindings.clear().image(OUTPUT_IMAGE, this.history[this.current], 0, true, ChaosGpuTextureFormat.RGBA16F).image(LOCK_IMAGE, this.locks[this.current], 0, true, ChaosGpuTextureFormat.R16F));
                dispatch(pass, outputWidth, outputHeight);
            } else {
                antiAlias(pass, color, targets, previous);
                bindOutput(pass);
                dispatch(pass, color.width(), color.height());
            }
            pass.barrier(ChaosGpuBarrier.TEXTURE_FETCH);
        } finally {
            pass.close();
        }
    }

    private void bindOutput(ChaosGpuComputePass pass) {
        pass.bind(this.bindings.clear().image(OUTPUT_IMAGE, this.history[this.current], 0, true, ChaosGpuTextureFormat.RGBA16F));
    }

    private static void dispatch(ChaosGpuComputePass pass, int width, int height) {
        pass.dispatch((width + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE, (height + WORK_GROUP_SIZE - 1) / WORK_GROUP_SIZE, 1);
    }

    private void drawFullscreen(String label, ChaosGpuRenderTarget target, int outputs, int width, int height, Consumer<ChaosGpuPass> setup) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass(label);
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            setup.accept(pass);
            pass.setRenderTarget(target);
            pass.setDrawBuffers(AvelAttachments.sequential(outputs));
            pass.setRenderState(this.state.viewport(0, 0, width, height));
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void reconstruct(ChaosGpuPass pass, ChaosGpuTexture color, AvelTargets targets, int previous) {
        TemporalUniforms uniforms = this.reconstructUniforms;
        pass.setPipeline(this.reconstructPipeline);
        ChaosGpuTexture depth = targets.depthTexture(AvelTargets.MAIN_DEPTH);
        ChaosGpuTexture distantDepth = targets.takeCurrentGeometryDepth(this.distantInverseProjection);
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(DEPTH_UNIT, depth).texture2D(SOLID_DEPTH_UNIT, targets.depthTexture(AvelTargets.DEPTH_WITHOUT_TRANSLUCENTS)).texture2D(TERRAIN_DEPTH_UNIT, targets.depthTexture(AvelTargets.DEPTH_OPAQUE_TERRAIN)).texture2D(SWAY_UNIT, targets.swayMotionTexture()).texture2D(DISTANT_DEPTH_UNIT, distantDepth != null ? distantDepth : depth).texture2D(PREVIOUS_MOTION_UNIT, this.motion[previous]).texture2D(LUMA_HISTORY_UNIT, this.lumaHistory[previous]));
        pass.uniformInt(uniforms.previousMotion, PREVIOUS_MOTION_UNIT);
        pass.uniformInt(uniforms.previousLumas, LUMA_HISTORY_UNIT);
        pass.uniformFloat(uniforms.hasHistory, this.hasHistory ? 1.0F : 0.0F);
        pass.uniformInt(uniforms.distantDepth, DISTANT_DEPTH_UNIT);
        pass.uniformInt(uniforms.hasDistantDepth, distantDepth != null ? 1 : 0);
        pass.uniformMatrix4(uniforms.distantInverseProjection, this.distantInverseProjection);
        pass.uniformInt(uniforms.sway, SWAY_UNIT);
        pass.uniformInt(uniforms.color, COLOR_UNIT);
        pass.uniformInt(uniforms.depth, DEPTH_UNIT);
        pass.uniformInt(uniforms.depthSolid, SOLID_DEPTH_UNIT);
        pass.uniformInt(uniforms.depthTerrain, TERRAIN_DEPTH_UNIT);
        pass.uniformMatrix4(uniforms.viewReprojection, this.viewReprojection);
        pass.uniformMatrix4(uniforms.inverseProjection, this.inverseProjection);
        pass.uniformFloat2(uniforms.inputSize, color.width(), color.height());
        pass.uniformFloat2(uniforms.jitter, this.jitterX, this.jitterY);
    }

    private void antiAlias(ChaosGpuPass pass, ChaosGpuTexture color, AvelTargets targets, int previous) {
        TemporalUniforms uniforms = this.taaUniforms;
        pass.setPipeline(this.taaPipeline);
        ChaosGpuTexture depth = targets.depthTexture(AvelTargets.MAIN_DEPTH);
        ChaosGpuTexture distantDepth = targets.takeCurrentGeometryDepth(this.distantInverseProjection);
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(DEPTH_UNIT, depth).texture2D(TERRAIN_DEPTH_UNIT, targets.depthTexture(AvelTargets.DEPTH_OPAQUE_TERRAIN)).texture2D(SWAY_UNIT, targets.swayMotionTexture()).texture2D(DISTANT_DEPTH_UNIT, distantDepth != null ? distantDepth : depth).texture2D(TAA_HISTORY_UNIT, this.history[previous]));
        pass.uniformInt(uniforms.color, COLOR_UNIT);
        pass.uniformInt(uniforms.depth, DEPTH_UNIT);
        pass.uniformInt(uniforms.depthTerrain, TERRAIN_DEPTH_UNIT);
        pass.uniformInt(uniforms.sway, SWAY_UNIT);
        pass.uniformInt(uniforms.distantDepth, DISTANT_DEPTH_UNIT);
        pass.uniformInt(uniforms.history, TAA_HISTORY_UNIT);
        pass.uniformInt(uniforms.hasDistantDepth, distantDepth != null ? 1 : 0);
        pass.uniformFloat(uniforms.hasHistory, this.hasHistory ? 1.0F : 0.0F);
        pass.uniformMatrix4(uniforms.distantInverseProjection, this.distantInverseProjection);
        pass.uniformMatrix4(uniforms.viewReprojection, this.viewReprojection);
        pass.uniformMatrix4(uniforms.inverseProjection, this.inverseProjection);
        pass.uniformFloat2(uniforms.inputSize, color.width(), color.height());
        pass.uniformFloat2(uniforms.jitter, this.jitterX, this.jitterY);
    }

    private void scatterPreviousDepth(ChaosGpuComputePass pass, int width, int height) {
        pass.setPipeline(this.scatterPipeline);
        pass.bind(this.bindings.clear().texture2D(MOTION_UNIT, this.motion[this.current]).image(SCATTER_IMAGE, this.scatteredDepth, 0, true, ChaosGpuTextureFormat.R32UI));
        pass.uniformInt(this.scatterUniforms.motion, MOTION_UNIT);
        pass.uniformFloat2(this.scatterUniforms.inputSize, width, height);
        dispatch(pass, width, height);
    }

    private void accumulate(ChaosGpuPass pass, ChaosGpuTexture color, int previous, int outputWidth, int outputHeight) {
        TemporalUniforms uniforms = this.accumulateUniforms;
        ChaosGpuTexture previousDepth = this.isCompute ? this.scatteredDepth : this.motion[previous];
        pass.setPipeline(this.pipeline);
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(MOTION_UNIT, this.motion[this.current]).texture2D(REACTIVE_UNIT, this.reactive[this.current]).texture2D(HISTORY_UNIT, this.history[previous]).texture2D(PREVIOUS_DEPTH_UNIT, previousDepth).texture2D(PREVIOUS_REACTIVE_UNIT, this.reactive[previous]).texture2D(PREVIOUS_LOCK_UNIT, this.locks[previous]));
        pass.uniformInt(uniforms.previousLock, PREVIOUS_LOCK_UNIT);
        pass.uniformFloat(uniforms.lockDecay, this.lockDecay);
        pass.uniformInt(uniforms.color, COLOR_UNIT);
        pass.uniformInt(uniforms.motion, MOTION_UNIT);
        pass.uniformInt(uniforms.reactive, REACTIVE_UNIT);
        pass.uniformInt(uniforms.history, HISTORY_UNIT);
        pass.uniformInt(uniforms.previousDepth, PREVIOUS_DEPTH_UNIT);
        pass.uniformInt(uniforms.previousReactive, PREVIOUS_REACTIVE_UNIT);
        pass.uniformFloat2(uniforms.jitter, this.jitterX, this.jitterY);
        pass.uniformFloat2(uniforms.inputSize, color.width(), color.height());
        pass.uniformFloat2(uniforms.outputSize, outputWidth, outputHeight);
        pass.uniformFloat(uniforms.hasHistory, this.hasHistory ? 1.0F : 0.0F);
        pass.uniformFloat(uniforms.maxAccumulation, this.maxAccumulation);
        pass.uniformFloat(uniforms.frameScale, this.frameScale);
        pass.uniformFloat(uniforms.clipGamma, this.clipGamma);
        pass.uniformFloat(uniforms.clampFloor, this.clampFloor);
        pass.uniformFloat(uniforms.projectionScale, this.projectionScale);
        pass.uniformFloat(uniforms.relight, AvelLightChanges.relight());
    }

    void close() {
        closeHistory();
        closeInputTextures();
        closePipelines();
    }

    private void ensureHistory(int width, int height) {
        if (this.history[0] != null && this.history[0].width() == width && this.history[0].height() == height) return;
        closeHistory();
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.history[index] = this.executor.createTexture2D("avel temporal history", ChaosGpuTextureFormat.RGBA16F, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.history[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.locks[index] = this.executor.createTexture2D("avel temporal locks", ChaosGpuTextureFormat.R16F, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.locks[index], ChaosGpuSampler.LINEAR_CLAMP);
            if (!this.isCompute) {
                this.historyTargets[index] = this.executor.createRenderTarget("avel temporal history", new ChaosGpuTexture[] {this.history[index], this.locks[index]}, null);
            }
        }
        this.hasHistory = false;
    }

    private void ensureInputTextures(int width, int height) {
        if (this.motion[0] != null && this.motion[0].width() == width && this.motion[0].height() == height) return;
        closeInputTextures();
        if (this.isCompute) {
            this.scatteredDepth = inputTexture("avel temporal upscale previous depth", ChaosGpuTextureFormat.R32UI, width, height);
        }
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.motion[index] = inputTexture("avel temporal upscale motion", ChaosGpuTextureFormat.RGBA16F, width, height);
            this.reactive[index] = inputTexture("avel temporal upscale reactive", ChaosGpuTextureFormat.RGBA8, width, height);
            this.lumaHistory[index] = this.executor.createTexture2D("avel temporal upscale luma history", ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.lumaHistory[index], ChaosGpuSampler.LINEAR_CLAMP);
            if (!this.isCompute) {
                this.reconstructTargets[index] = this.executor.createRenderTarget("avel temporal upscale reconstruct", new ChaosGpuTexture[] {this.motion[index], this.reactive[index], this.lumaHistory[index]}, null);
            }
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
            this.reconstructTargets[index] = closeIfOpen(this.reconstructTargets[index]);
            this.motion[index] = closeIfOpen(this.motion[index]);
            this.reactive[index] = closeIfOpen(this.reactive[index]);
            this.lumaHistory[index] = closeIfOpen(this.lumaHistory[index]);
        }
        this.scatteredDepth = closeIfOpen(this.scatteredDepth);
    }

    private void closeHistory() {
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.historyTargets[index] = closeIfOpen(this.historyTargets[index]);
            this.history[index] = closeIfOpen(this.history[index]);
            this.locks[index] = closeIfOpen(this.locks[index]);
        }
        this.hasHistory = false;
    }

    private static <T extends ChaosGpuResource> T closeIfOpen(T resource) {
        if (resource != null) resource.close();
        return null;
    }

    private void createPipeline() {
        try {
            this.isCompute = this.executor.supports(ChaosGpuFeature.COMPUTE) && this.executor.supports(ChaosGpuFeature.SHADER_IMAGE);
            String accumulate = AvelShaderResources.load(ACCUMULATE_SHADER);
            String reconstruct = AvelShaderResources.load(RECONSTRUCT_SHADER);
            String taa = AvelShaderResources.load(TAA_SHADER);
            if (this.isCompute) {
                this.scatterPipeline = computePipeline("avel temporal upscale previous depth", AvelShaderResources.load(SCATTER_SHADER));
                this.reconstructPipeline = computePipeline("avel temporal upscale reconstruct", asCompute(reconstruct));
                this.pipeline = computePipeline("avel temporal upscale accumulate", asCompute(accumulate));
                this.taaPipeline = computePipeline("avel taa", asCompute(taa));
                this.scatterUniforms = new TemporalUniforms(this.scatterPipeline);
            } else {
                String vertex = AvelShaderResources.load(VERTEX_SHADER);
                this.reconstructPipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw("avel temporal upscale reconstruct", ChaosGpuShaderSource.raw("avel temporal upscale vertex", vertex), ChaosGpuShaderSource.raw("avel temporal upscale reconstruct", reconstruct)).fragmentOutput("avel_motion", 0).fragmentOutput("avel_reactive", 1).fragmentOutput("avel_lumaHistory", 2));
                this.pipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw("avel temporal upscale accumulate", ChaosGpuShaderSource.raw("avel temporal upscale vertex", vertex), ChaosGpuShaderSource.raw("avel temporal upscale accumulate", accumulate)).fragmentOutput("avel_fragColor", 0).fragmentOutput("avel_lock", 1));
                this.taaPipeline = this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw("avel taa", ChaosGpuShaderSource.raw("avel temporal upscale vertex", vertex), ChaosGpuShaderSource.raw("avel taa", taa)).fragmentOutput("avel_fragColor", 0));
            }
            this.reconstructUniforms = new TemporalUniforms(this.reconstructPipeline);
            this.accumulateUniforms = new TemporalUniforms(this.pipeline);
            this.taaUniforms = new TemporalUniforms(this.taaPipeline);
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot build the temporal upscaler", exception);
            this.problemReporter.accept("Temporal upscaling is unavailable, using FSR 1: " + exception.getMessage());
            this.hasFailed = true;
            closePipelines();
            AvelRuntimeManager.get().disableTemporalUpscale();
        }
    }

    private ChaosGpuPipeline computePipeline(String label, String source) {
        return this.executor.createPipeline(ChaosGpuPipelineDescriptor.compute(label, ChaosGpuShaderSource.raw(label, source)));
    }

    private static String asCompute(String source) {
        return source.replaceFirst(FRAGMENT_VERSION, COMPUTE_HEADER);
    }

    private void closePipelines() {
        this.pipeline = closeIfOpen(this.pipeline);
        this.reconstructPipeline = closeIfOpen(this.reconstructPipeline);
        this.scatterPipeline = closeIfOpen(this.scatterPipeline);
        this.taaPipeline = closeIfOpen(this.taaPipeline);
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

    private static final class TemporalUniforms {
        private final int color;
        private final int depth;
        private final int depthSolid;
        private final int depthTerrain;
        private final int sway;
        private final int distantDepth;
        private final int hasDistantDepth;
        private final int distantInverseProjection;
        private final int previousMotion;
        private final int previousLumas;
        private final int previousLock;
        private final int lockDecay;
        private final int viewReprojection;
        private final int inverseProjection;
        private final int motion;
        private final int reactive;
        private final int history;
        private final int previousDepth;
        private final int previousReactive;
        private final int inputSize;
        private final int outputSize;
        private final int jitter;
        private final int hasHistory;
        private final int maxAccumulation;
        private final int frameScale;
        private final int clipGamma;
        private final int clampFloor;
        private final int projectionScale;
        private final int relight;

        private TemporalUniforms(ChaosGpuPipeline pipeline) {
            this.color = pipeline.uniform("avel_color");
            this.depth = pipeline.uniform("avel_depth");
            this.depthSolid = pipeline.uniform("avel_depthSolid");
            this.depthTerrain = pipeline.uniform("avel_depthTerrain");
            this.sway = pipeline.uniform("avel_sway");
            this.distantDepth = pipeline.uniform("avel_distantDepth");
            this.hasDistantDepth = pipeline.uniform("avel_hasDistantDepth");
            this.distantInverseProjection = pipeline.uniform("avel_distantInverseProjection");
            this.previousMotion = pipeline.uniform("avel_previousMotion");
            this.previousLumas = pipeline.uniform("avel_previousLumas");
            this.previousLock = pipeline.uniform("avel_previousLock");
            this.lockDecay = pipeline.uniform("avel_lockDecay");
            this.viewReprojection = pipeline.uniform("avel_viewReprojection");
            this.inverseProjection = pipeline.uniform("avel_inverseProjection");
            this.motion = pipeline.uniform("avel_motion");
            this.reactive = pipeline.uniform("avel_reactive");
            this.history = pipeline.uniform("avel_history");
            this.previousDepth = pipeline.uniform("avel_previousDepth");
            this.previousReactive = pipeline.uniform("avel_previousReactive");
            this.inputSize = pipeline.uniform("avel_inputSize");
            this.outputSize = pipeline.uniform("avel_outputSize");
            this.jitter = pipeline.uniform("avel_jitter");
            this.hasHistory = pipeline.uniform("avel_hasHistory");
            this.maxAccumulation = pipeline.uniform("avel_maxAccumulation");
            this.frameScale = pipeline.uniform("avel_frameScale");
            this.clipGamma = pipeline.uniform("avel_clipGamma");
            this.clampFloor = pipeline.uniform("avel_clampFloor");
            this.projectionScale = pipeline.uniform("avel_projectionScale");
            this.relight = pipeline.uniform("avel_relight");
        }
    }
}
