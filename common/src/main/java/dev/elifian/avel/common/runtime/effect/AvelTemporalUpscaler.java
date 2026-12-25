package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.frame.AvelLightChanges;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.graph.AvelPassRecorder;
import dev.elifian.avel.common.runtime.host.AvelFrameInput;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuColorAttachment;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPassDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.nio.FloatBuffer;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;

/**
 * Temporal upscaler and anti-aliasing, the effect of {@link AvelBuiltinGraph#TEMPORAL}: resolves the upscaler input
 * against its own history at the output size and writes the sharpened resolve into the output in the same pass. The
 * history lives here, not in the graph. {@link #beginFrame} runs before the frame's geometry, which draws with its jitter.
 */
public final class AvelTemporalUpscaler implements AvelGraphEffect {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String RECONSTRUCT_SHADER = "runtime/fsr/reconstruct.glsl";
    private static final String ACCUMULATE_SHADER = "runtime/fsr/accumulate.glsl";
    private static final String TAA_SHADER = "runtime/fsr/taa.glsl";
    private static final int COLOR_UNIT = 0;
    private static final int DEPTH_UNIT = 1;
    private static final int SOLID_DEPTH_UNIT = 2;
    private static final int TERRAIN_DEPTH_UNIT = 3;
    private static final int SWAY_UNIT = 4;
    private static final int DISTANT_DEPTH_UNIT = 5;
    private static final int TAA_HISTORY_UNIT = 6;
    private static final int TAA_CYCLE_UNIT = 7;
    private static final int PREVIOUS_MOTION_UNIT = 6;
    private static final int LUMA_HISTORY_UNIT = 7;
    private static final int MOTION_UNIT = 1;
    private static final int REACTIVE_UNIT = 2;
    private static final int HISTORY_UNIT = 3;
    private static final int PREVIOUS_REACTIVE_UNIT = 4;
    private static final int PREVIOUS_STATE_UNIT = 5;
    private static final int PREVIOUS_CYCLE_UNIT = 6;
    private static final int SINGLE_LEVEL = 1;
    private static final int HISTORY_COUNT = 2;
    private static final float LOCK_LIFETIME = 0.1F;
    private static final float BASE_ACCUMULATION = 16.0F;
    private static final float MIN_ACCUMULATION = 4.0F;
    private static final double REFERENCE_FRAME_SECONDS = 1.0 / 120.0;
    private static final float MIN_FRAME_SCALE = 0.25F;
    private static final float MAX_FRAME_SCALE = 4.0F;
    private static final double TELEPORT_DISTANCE_SQUARED = 16.0 * 16.0;
    private static final int BASE_PHASE_COUNT = 8;
    /** Longest jitter cycle: still pixels lock once per cycle, so it stays under a second at 30 FPS. */
    private static final int MAX_PHASE_COUNT = 24;
    /** Frames of the dither sequence accumulate.glsl repeats. */
    private static final int DITHER_FRAMES = 64;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final @Nullable Inputs inputs;
    private final ChaosGpuRenderState state = AvelEffectTarget.overlayState(ChaosGpuBlend.OFF);
    private final ChaosGpuTexture[] history = new ChaosGpuTexture[HISTORY_COUNT];
    /** Accumulated sample count, lock and still cycle progress of an upscale; null for anti-aliasing. */
    private final ChaosGpuTexture[] states = new ChaosGpuTexture[HISTORY_COUNT];
    /** Sum of a still pixel's samples over the running jitter cycle. */
    private final ChaosGpuTexture[] cycles = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderPassDescriptor[] resolvePasses = new ChaosGpuRenderPassDescriptor[HISTORY_COUNT];
    private final ChaosGpuTexture[] motion = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuTexture[] reactive = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuTexture[] lumaHistory = new ChaosGpuTexture[HISTORY_COUNT];
    private final ChaosGpuRenderPassDescriptor[] reconstructPasses = new ChaosGpuRenderPassDescriptor[HISTORY_COUNT];
    private final Matrix4f inverseProjection = new Matrix4f();
    private final Matrix4f distantInverseProjection = new Matrix4f();
    private final Depths depths = new Depths();
    private final FloatBuffer rejectZones = BufferUtils.createFloatBuffer(AvelTemporalImpl.MAX_ZONES * 4);
    private ChaosGpuPipeline reconstructPipeline;
    private final Matrix4f previousViewProjection = new Matrix4f();
    private final Matrix4f currentViewProjection = new Matrix4f();
    private final Matrix4f viewReprojection = new Matrix4f();
    private float projectionScale;
    private ChaosGpuPipeline pipeline;
    private ChaosGpuPipeline taaPipeline;
    private TemporalUniforms reconstructUniforms;
    private TemporalUniforms accumulateUniforms;
    private TemporalUniforms taaUniforms;
    private @Nullable ChaosGpuTexture resolvePassOutput;
    private @Nullable AvelPipelineBuild build;
    private boolean hasFailed;
    private boolean hasHistory;
    private boolean hasPreviousFrame;
    private int current;
    private int phase;
    private int ditherFrame;
    private float lockDecay;
    private float jitterX;
    private float jitterY;
    private float maxAccumulation = BASE_ACCUMULATION;
    /** Frames of a full jitter cycle, which still pixels accumulate at any frame rate. */
    private int phaseCount = BASE_PHASE_COUNT;
    private float frameScale = 1.0F;
    private int rejectZoneCount;
    private long lastFrameNanos;
    private double cameraX;
    private double cameraY;
    private double cameraZ;

    AvelTemporalUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter) {
        this(executor, problemReporter, null);
    }

    public AvelTemporalUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter, @Nullable Inputs inputs) {
        this.executor = executor;
        this.problemReporter = problemReporter;
        this.inputs = inputs;
    }

    /** Scene input of the resolve that lives outside the graph. */
    public interface Inputs {
        /**
         * Returns the depth geometry sources drew this frame and writes its inverse projection, or null when none drew;
         * taking it consumes it for the frame.
         */
        @Nullable ChaosGpuTexture takeGeometryDepth(Matrix4f inverseProjection);
    }

    /** Starts building the pipelines on first ask; false once a build failed. */
    public boolean isAvailable() {
        if (this.pipeline == null && this.build == null && !this.hasFailed) startPipelines();
        return !this.hasFailed;
    }

    @Override
    public boolean isReady() {
        if (this.build != null && this.build.isReady()) takePipelines();
        return this.pipeline != null;
    }

    public void beginFrame(AvelFrameInput input, int inputWidth, int outputWidth) {
        float ratio = (float) outputWidth / Math.max(1, inputWidth);
        this.phaseCount = Mth.clamp((int) Math.ceil(BASE_PHASE_COUNT * ratio * ratio), BASE_PHASE_COUNT, MAX_PHASE_COUNT);
        this.phase = (this.phase + 1) % this.phaseCount;
        this.lockDecay = LOCK_LIFETIME / this.phaseCount;
        updateFrameTiming();
        this.maxAccumulation = Mth.clamp(BASE_ACCUMULATION * ratio * ratio / this.frameScale, MIN_ACCUMULATION, this.phaseCount);
        this.jitterX = halton(this.phase + 1, 2) - 0.5F;
        this.jitterY = halton(this.phase + 1, 3) - 0.5F;

        Vec3 position = input.camera.getPosition();
        this.currentViewProjection.set(input.projection).mul(input.modelView);
        this.inverseProjection.set(input.projection).invert();
        this.projectionScale = input.projection.m11();
        double dx = position.x - this.cameraX;
        double dy = position.y - this.cameraY;
        double dz = position.z - this.cameraZ;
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
        this.cameraX = position.x;
        this.cameraY = position.y;
        this.cameraZ = position.z;
        this.hasPreviousFrame = true;
    }

    private void updateFrameTiming() {
        long now = ChaosClock.nanos();
        long previous = this.lastFrameNanos;
        this.lastFrameNanos = now;
        if (previous == 0L) return;
        this.frameScale = Mth.clamp((float) ((now - previous) / 1.0E9 / REFERENCE_FRAME_SECONDS), MIN_FRAME_SCALE, MAX_FRAME_SCALE);
    }

    public float jitterX() {
        return this.jitterX;
    }

    public float jitterY() {
        return this.jitterY;
    }

    /**
     * Reads the built-in node's accesses: the upscaler input, the main depth, the depth without translucents, the opaque
     * terrain depth, which a graph without it replaces with the depth without translucents, the sway motion, then the
     * output.
     */
    @Override
    public void run(AvelEffectContext context) {
        ChaosGpuTexture color = context.texture(AvelBuiltinGraph.access(context, AvelBuiltinGraph.UPSCALE_INPUT));
        ChaosGpuTexture solidDepth = context.texture(AvelBuiltinGraph.access(context, AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS));
        int terrainAccess = AvelBuiltinGraph.access(context, AvelHostGraphIds.OPAQUE_TERRAIN_DEPTH);
        ChaosGpuTexture terrainDepth = terrainAccess >= 0 ? context.texture(terrainAccess) : solidDepth;
        ChaosGpuTexture output = context.texture(AvelBuiltinGraph.access(context, AvelHostGraphIds.OUTPUT));
        ChaosGpuTexture depth = context.texture(AvelBuiltinGraph.access(context, AvelHostGraphIds.MAIN_DEPTH));
        ChaosGpuTexture distantDepth = this.inputs.takeGeometryDepth(this.distantInverseProjection);
        ChaosGpuTexture swayMotion = context.texture(AvelBuiltinGraph.access(context, AvelBuiltinGraph.SWAY_MOTION));
        resolve(color, this.depths.set(depth, solidDepth, terrainDepth, swayMotion, distantDepth), output, AvelFsrUpscaler.temporalSharpness(color, output.width()));
    }

    private void resolve(ChaosGpuTexture color, Depths depths, ChaosGpuTexture output, float sharpness) {
        int outputWidth = output.width();
        int outputHeight = output.height();
        boolean isScaled = color.width() != outputWidth || color.height() != outputHeight;
        ensureHistory(outputWidth, outputHeight, isScaled);
        ensureResolvePasses(isScaled, output);
        AvelTemporalImpl control = AvelRuntimeManager.get().temporal();
        if (control.takeResetRequest()) this.hasHistory = false;
        this.rejectZoneCount = control.writeZones(this.rejectZones, this.currentViewProjection, this.cameraX, this.cameraY, this.cameraZ, outputWidth, outputHeight);
        int previous = this.current;
        this.current = 1 - this.current;
        this.ditherFrame = (this.ditherFrame + 1) % DITHER_FRAMES;
        if (!isScaled) {
            drawFullscreen(this.resolvePasses[this.current], color.width(), color.height(), pass -> antiAlias(pass, color, depths, previous, sharpness));
            this.hasHistory = true;
            return;
        }
        ensureInputTextures(color.width(), color.height());
        drawFullscreen(this.reconstructPasses[this.current], color.width(), color.height(), pass -> reconstruct(pass, color, depths, previous));
        drawFullscreen(this.resolvePasses[this.current], outputWidth, outputHeight, pass -> accumulate(pass, color, previous, sharpness, outputWidth, outputHeight));
        this.hasHistory = true;
    }

    private void drawFullscreen(ChaosGpuRenderPassDescriptor descriptor, int width, int height, Consumer<ChaosGpuPass> setup) {
        try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(descriptor)) {
            setup.accept(pass);
            pass.setDrawBuffers(AvelPassRecorder.sequentialDrawBuffers(descriptor.colors().size()));
            pass.setRenderState(this.state.viewport(0, 0, width, height));
            pass.drawFullscreen();
        }
    }

    private void reconstruct(ChaosGpuPass pass, ChaosGpuTexture color, Depths depths, int previous) {
        TemporalUniforms uniforms = this.reconstructUniforms;
        pass.setPipeline(this.reconstructPipeline);
        ChaosGpuTexture distantDepth = depths.distantDepth;
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(DEPTH_UNIT, depths.depth).texture2D(SOLID_DEPTH_UNIT, depths.solidDepth).texture2D(TERRAIN_DEPTH_UNIT, depths.terrainDepth).texture2D(SWAY_UNIT, depths.sway).texture2D(DISTANT_DEPTH_UNIT, distantDepth != null ? distantDepth : depths.depth).texture2D(PREVIOUS_MOTION_UNIT, this.motion[previous]).texture2D(LUMA_HISTORY_UNIT, this.lumaHistory[previous]));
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

    private void antiAlias(ChaosGpuPass pass, ChaosGpuTexture color, Depths depths, int previous, float sharpness) {
        TemporalUniforms uniforms = this.taaUniforms;
        pass.setPipeline(this.taaPipeline);
        ChaosGpuTexture distantDepth = depths.distantDepth;
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(DEPTH_UNIT, depths.depth).texture2D(TERRAIN_DEPTH_UNIT, depths.terrainDepth).texture2D(SWAY_UNIT, depths.sway).texture2D(DISTANT_DEPTH_UNIT, distantDepth != null ? distantDepth : depths.depth).texture2D(TAA_HISTORY_UNIT, this.history[previous]).texture2D(TAA_CYCLE_UNIT, this.cycles[previous]));
        pass.uniformInt(uniforms.color, COLOR_UNIT);
        pass.uniformInt(uniforms.depth, DEPTH_UNIT);
        pass.uniformInt(uniforms.depthTerrain, TERRAIN_DEPTH_UNIT);
        pass.uniformInt(uniforms.sway, SWAY_UNIT);
        pass.uniformInt(uniforms.distantDepth, DISTANT_DEPTH_UNIT);
        pass.uniformInt(uniforms.history, TAA_HISTORY_UNIT);
        pass.uniformInt(uniforms.previousCycle, TAA_CYCLE_UNIT);
        pass.uniformFloat(uniforms.stillAccumulation, this.phaseCount);
        pass.uniformInt(uniforms.hasDistantDepth, distantDepth != null ? 1 : 0);
        pass.uniformFloat(uniforms.hasHistory, this.hasHistory ? 1.0F : 0.0F);
        uploadRejectZones(pass, uniforms);
        pass.uniformMatrix4(uniforms.distantInverseProjection, this.distantInverseProjection);
        pass.uniformMatrix4(uniforms.viewReprojection, this.viewReprojection);
        pass.uniformMatrix4(uniforms.inverseProjection, this.inverseProjection);
        pass.uniformFloat2(uniforms.inputSize, color.width(), color.height());
        pass.uniformFloat2(uniforms.jitter, this.jitterX, this.jitterY);
        pass.uniformFloat(uniforms.sharpness, sharpness);
    }

    private void accumulate(ChaosGpuPass pass, ChaosGpuTexture color, int previous, float sharpness, int outputWidth, int outputHeight) {
        TemporalUniforms uniforms = this.accumulateUniforms;
        pass.setPipeline(this.pipeline);
        pass.bind(this.bindings.clear().texture2D(COLOR_UNIT, color).texture2D(MOTION_UNIT, this.motion[this.current]).texture2D(REACTIVE_UNIT, this.reactive[this.current]).texture2D(HISTORY_UNIT, this.history[previous]).texture2D(PREVIOUS_REACTIVE_UNIT, this.reactive[previous]).texture2D(PREVIOUS_STATE_UNIT, this.states[previous]).texture2D(PREVIOUS_CYCLE_UNIT, this.cycles[previous]));
        pass.uniformInt(uniforms.previousState, PREVIOUS_STATE_UNIT);
        pass.uniformInt(uniforms.previousCycle, PREVIOUS_CYCLE_UNIT);
        pass.uniformFloat(uniforms.lockDecay, this.lockDecay);
        pass.uniformInt(uniforms.color, COLOR_UNIT);
        pass.uniformInt(uniforms.motion, MOTION_UNIT);
        pass.uniformInt(uniforms.reactive, REACTIVE_UNIT);
        pass.uniformInt(uniforms.history, HISTORY_UNIT);
        pass.uniformInt(uniforms.previousReactive, PREVIOUS_REACTIVE_UNIT);
        pass.uniformInt(uniforms.frameIndex, this.ditherFrame);
        pass.uniformFloat(uniforms.sharpness, sharpness);
        pass.uniformFloat2(uniforms.jitter, this.jitterX, this.jitterY);
        pass.uniformFloat2(uniforms.inputSize, color.width(), color.height());
        pass.uniformFloat2(uniforms.outputSize, outputWidth, outputHeight);
        pass.uniformFloat(uniforms.hasHistory, this.hasHistory ? 1.0F : 0.0F);
        pass.uniformFloat(uniforms.maxAccumulation, this.maxAccumulation);
        pass.uniformFloat(uniforms.stillAccumulation, this.phaseCount);
        pass.uniformFloat(uniforms.frameScale, this.frameScale);
        uploadRejectZones(pass, uniforms);
        pass.uniformFloat(uniforms.projectionScale, this.projectionScale);
        pass.uniformFloat(uniforms.relight, AvelLightChanges.relight());
    }

    private void uploadRejectZones(ChaosGpuPass pass, TemporalUniforms uniforms) {
        pass.uniformInt(uniforms.rejectZoneCount, this.rejectZoneCount);
        if (this.rejectZoneCount > 0) pass.uniformFloat4Array(uniforms.rejectZones, this.rejectZones);
    }

    @Override
    public void close() {
        closeHistory();
        closeInputTextures();
        closePipelines();
        if (this.build != null) this.build.cancel();
        this.build = null;
    }

    /**
     * An upscale keeps a 10-bit history dithered by accumulate.glsl and a 16-bit float state; anti-aliasing keeps a
     * 16-bit float history, since its fixed blend amplifies the rounding of a 10-bit one. Both keep the cycle sums in
     * 16-bit floats.
     */
    private void ensureHistory(int width, int height, boolean isScaled) {
        ChaosGpuTextureFormat format = isScaled ? ChaosGpuTextureFormat.RGB10_A2 : ChaosGpuTextureFormat.RGBA16F;
        ChaosGpuTexture existing = this.history[0];
        if (existing != null && existing.width() == width && existing.height() == height && (this.states[0] != null) == isScaled) return;
        closeHistory();
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.history[index] = this.executor.createTexture2D("avel temporal history", format, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.history[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.cycles[index] = this.executor.createTexture2D("avel temporal cycle", ChaosGpuTextureFormat.RGBA16F, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.cycles[index], ChaosGpuSampler.NEAREST_CLAMP);
            if (!isScaled) continue;
            this.states[index] = this.executor.createTexture2D("avel temporal state", ChaosGpuTextureFormat.RGBA16F, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.states[index], ChaosGpuSampler.LINEAR_CLAMP);
        }
    }

    /** Render passes of the resolve into each history and the output; {@link #ensureHistory} runs first. */
    private void ensureResolvePasses(boolean isScaled, ChaosGpuTexture output) {
        if (this.resolvePasses[0] != null && output == this.resolvePassOutput) return;
        this.resolvePassOutput = output;
        for (int index = 0; index < HISTORY_COUNT; index++) {
            ChaosGpuColorAttachment history = ChaosGpuColorAttachment.overwrite(this.history[index]);
            ChaosGpuColorAttachment cycle = ChaosGpuColorAttachment.overwrite(this.cycles[index]);
            ChaosGpuColorAttachment target = ChaosGpuColorAttachment.overwrite(output);
            if (isScaled) {
                this.resolvePasses[index] = ChaosGpuRenderPassDescriptor.of("avel temporal upscale accumulate", null, history, ChaosGpuColorAttachment.overwrite(this.states[index]), cycle, target);
            } else {
                this.resolvePasses[index] = ChaosGpuRenderPassDescriptor.of("avel taa", null, history, cycle, target);
            }
        }
    }

    private void ensureInputTextures(int width, int height) {
        if (this.motion[0] != null && this.motion[0].width() == width && this.motion[0].height() == height) return;
        closeInputTextures();
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.motion[index] = inputTexture("avel temporal upscale motion", ChaosGpuTextureFormat.RGBA16F, width, height);
            this.reactive[index] = inputTexture("avel temporal upscale reactive", ChaosGpuTextureFormat.RGBA8, width, height);
            this.lumaHistory[index] = this.executor.createTexture2D("avel temporal upscale luma history", ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
            this.executor.setSampler(this.lumaHistory[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.reconstructPasses[index] = ChaosGpuRenderPassDescriptor.of("avel temporal upscale reconstruct", null, ChaosGpuColorAttachment.overwrite(this.motion[index]), ChaosGpuColorAttachment.overwrite(this.reactive[index]), ChaosGpuColorAttachment.overwrite(this.lumaHistory[index]));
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
            this.reconstructPasses[index] = null;
            this.motion[index] = closeIfOpen(this.motion[index]);
            this.reactive[index] = closeIfOpen(this.reactive[index]);
            this.lumaHistory[index] = closeIfOpen(this.lumaHistory[index]);
        }
    }

    private void closeHistory() {
        for (int index = 0; index < HISTORY_COUNT; index++) {
            this.resolvePasses[index] = null;
            this.history[index] = closeIfOpen(this.history[index]);
            this.states[index] = closeIfOpen(this.states[index]);
            this.cycles[index] = closeIfOpen(this.cycles[index]);
        }
        this.hasHistory = false;
    }

    private static <T extends ChaosGpuResource> T closeIfOpen(T resource) {
        if (resource != null) resource.close();
        return null;
    }

    private void startPipelines() {
        try {
            String vertex = AvelShaderResources.load(VERTEX_SHADER);
            ChaosGpuPipelineDescriptor reconstruct = drawPipeline("avel temporal upscale reconstruct", vertex, AvelShaderResources.load(RECONSTRUCT_SHADER), "avel_motion", "avel_reactive", "avel_lumaHistory");
            ChaosGpuPipelineDescriptor accumulate = drawPipeline("avel temporal upscale accumulate", vertex, AvelShaderResources.load(ACCUMULATE_SHADER), "avel_history", "avel_state", "avel_cycle", "avel_fragColor");
            ChaosGpuPipelineDescriptor taa = drawPipeline("avel taa", vertex, AvelShaderResources.load(TAA_SHADER), "avel_history", "avel_cycle", "avel_fragColor");
            this.build = new AvelPipelineBuild(this.executor, reconstruct, accumulate, taa);
        } catch (RuntimeException exception) {
            fail(exception);
        }
    }

    private void takePipelines() {
        AvelPipelineBuild build = this.build;
        this.build = null;
        try {
            ChaosGpuPipeline[] pipelines = build.finish();
            this.reconstructPipeline = pipelines[0];
            this.pipeline = pipelines[1];
            this.taaPipeline = pipelines[2];
            this.reconstructUniforms = new TemporalUniforms(this.reconstructPipeline);
            this.accumulateUniforms = new TemporalUniforms(this.pipeline);
            this.taaUniforms = new TemporalUniforms(this.taaPipeline);
        } catch (RuntimeException exception) {
            fail(exception);
        }
    }

    /** The plan that runs the upscaler never swaps in; the reload without temporal upscaling replaces it. */
    private void fail(RuntimeException exception) {
        Avel.LOGGER.error("Cannot build the temporal upscaler", exception);
        this.problemReporter.accept("Temporal upscaling is unavailable, using FSR 1: " + exception.getMessage());
        this.hasFailed = true;
        closePipelines();
        AvelRuntimeManager.get().disableTemporalUpscale();
    }

    /** @param outputs fragment outputs in attachment order */
    private static ChaosGpuPipelineDescriptor drawPipeline(String label, String vertex, String fragment, String... outputs) {
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw("avel temporal upscale vertex", vertex), ChaosGpuShaderSource.raw(label, fragment));
        for (int location = 0; location < outputs.length; location++) descriptor.fragmentOutput(outputs[location], location);
        return descriptor;
    }

    private void closePipelines() {
        this.pipeline = closeIfOpen(this.pipeline);
        this.reconstructPipeline = closeIfOpen(this.reconstructPipeline);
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
        private final int previousState;
        private final int previousCycle;
        private final int lockDecay;
        private final int viewReprojection;
        private final int inverseProjection;
        private final int motion;
        private final int reactive;
        private final int history;
        private final int previousReactive;
        private final int inputSize;
        private final int outputSize;
        private final int jitter;
        private final int hasHistory;
        private final int maxAccumulation;
        private final int stillAccumulation;
        private final int frameScale;
        private final int rejectZones;
        private final int rejectZoneCount;
        private final int projectionScale;
        private final int relight;
        private final int sharpness;
        private final int frameIndex;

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
            this.previousState = pipeline.uniform("avel_previousState");
            this.previousCycle = pipeline.uniform("avel_previousCycle");
            this.lockDecay = pipeline.uniform("avel_lockDecay");
            this.viewReprojection = pipeline.uniform("avel_viewReprojection");
            this.inverseProjection = pipeline.uniform("avel_inverseProjection");
            this.motion = pipeline.uniform("avel_motion");
            this.reactive = pipeline.uniform("avel_reactive");
            this.history = pipeline.uniform("avel_previousHistory");
            this.previousReactive = pipeline.uniform("avel_previousReactive");
            this.inputSize = pipeline.uniform("avel_inputSize");
            this.outputSize = pipeline.uniform("avel_outputSize");
            this.jitter = pipeline.uniform("avel_jitter");
            this.hasHistory = pipeline.uniform("avel_hasHistory");
            this.maxAccumulation = pipeline.uniform("avel_maxAccumulation");
            this.stillAccumulation = pipeline.uniform("avel_stillAccumulation");
            this.frameScale = pipeline.uniform("avel_frameScale");
            this.rejectZones = pipeline.uniform("avel_rejectZones");
            this.rejectZoneCount = pipeline.uniform("avel_rejectZoneCount");
            this.projectionScale = pipeline.uniform("avel_projectionScale");
            this.relight = pipeline.uniform("avel_relight");
            this.sharpness = pipeline.uniform("avel_sharpness");
            this.frameIndex = pipeline.uniform("avel_frameIndex");
        }
    }

    /** Scene textures of one resolve; one reused instance, filled at its start. */
    private static final class Depths {
        private ChaosGpuTexture depth;
        private ChaosGpuTexture solidDepth;
        private ChaosGpuTexture terrainDepth;
        private ChaosGpuTexture sway;
        private @Nullable ChaosGpuTexture distantDepth;

        Depths set(ChaosGpuTexture depth, ChaosGpuTexture solidDepth, ChaosGpuTexture terrainDepth, ChaosGpuTexture sway, @Nullable ChaosGpuTexture distantDepth) {
            this.depth = depth;
            this.solidDepth = solidDepth;
            this.terrainDepth = terrainDepth;
            this.sway = sway;
            this.distantDepth = distantDepth;
            return this;
        }
    }
}
