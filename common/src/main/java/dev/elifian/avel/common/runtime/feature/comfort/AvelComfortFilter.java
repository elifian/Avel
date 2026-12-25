package dev.elifian.avel.common.runtime.feature.comfort;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.feature.AvelFeaturePipelines;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

public final class AvelComfortFilter {
    private static final String COUNT_SHADER = "runtime/color/flash_count.fsh";
    private static final String STRENGTH_SHADER = "runtime/color/flash_strength.fsh";
    private static final String APPLY_SHADER = "runtime/color/comfort.fsh";
    private static final String COUNT_LABEL = "avel flash count";
    private static final String STRENGTH_LABEL = "avel flash strength";
    private static final String APPLY_LABEL = "avel comfort filter";
    private static final int SINGLE_TEXEL = 1;
    private static final float FULL_TURN_DEGREES = 360.0f;
    private static final float SETTLED_DEGREES_PER_SECOND = 60.0f;
    private static final float SETTLE_SECONDS = 0.15f;
    private static final float MAX_FRAME_SECONDS = 0.1f;
    private static final float NANOS_PER_SECOND = 1.0e9f;
    private static final float PERCENT = 100.0f;
    private static final int FRAME_UNIT = 0;
    private static final int STATE_UNIT = 1;
    private static final int HISTORY_UNIT = 2;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final AvelComfortFilter INSTANCE = new AvelComfortFilter();

    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
            .colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS)
            .cullMode(ChaosGpuRenderState.CullMode.NONE)
            .noScissor()
            .blend(ChaosGpuBlend.OFF);
    private final StateTexture[] counts = new StateTexture[2];
    private final StateTexture[] strength = new StateTexture[2];
    private ChaosGpuExecutor executor;
    private @Nullable AvelPipelineBuild build;
    private ChaosGpuPipeline countPipeline;
    private ChaosGpuPipeline strengthPipeline;
    private ChaosGpuPipeline applyPipeline;
    private boolean hasFailed;
    private ChaosGpuTexture copy;
    private ChaosGpuRenderTarget copyTarget;
    private int current;
    private boolean hasHistory;
    private long lastFrameNanos;
    private float lastYaw;
    private float lastPitch;
    private float settledSeconds;

    private AvelComfortFilter() {
    }

    public static AvelComfortFilter get() {
        return INSTANCE;
    }

    public static float brightnessLimit() {
        return AvelRuntimeManager.get().setting(AvelConfig.BRIGHTNESS_LIMIT) / PERCENT;
    }

    public void applyToWorld() {
        boolean limitsFlashes = AvelRuntimeManager.get().setting(AvelConfig.FLASH_PROTECTION);
        float brightnessLimit = brightnessLimit();
        if (!limitsFlashes) this.hasHistory = false;
        if (!limitsFlashes && brightnessLimit >= 1.0f || !this.prepare()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        this.ensureTargets(main.width, main.height);
        float frameSeconds = this.frameSeconds();
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        try {
            this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.copyTarget, COLOR_ATTACHMENT, false);
            if (limitsFlashes) this.measure(frameSeconds);
            try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(APPLY_LABEL)) {
                //#if MC < 26.3
                pass.retainRenderTarget();
                //#endif
                pass.setPipeline(this.applyPipeline);
                pass.setRenderTarget(this.executor.mainRenderTarget());
                pass.setRenderState(this.state.viewport(0, 0, main.width, main.height));
                pass.bind(this.bindings.clear().texture2D(FRAME_UNIT, this.copy).texture2D(STATE_UNIT, this.strength[this.current].texture));
                pass.uniformInt(this.applyPipeline.uniform("frameSource"), FRAME_UNIT);
                pass.uniformInt(this.applyPipeline.uniform("mitigation"), STATE_UNIT);
                pass.uniformInt(this.applyPipeline.uniform("limitsFlashes"), limitsFlashes ? 1 : 0);
                pass.uniformFloat(this.applyPipeline.uniform("brightnessLimit"), brightnessLimit);
                pass.drawFullscreen();
            }
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

    private void measure(float frameSeconds) {
        int next = 1 - this.current;
        try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(COUNT_LABEL)) {
            //#if MC < 26.3
            pass.retainRenderTarget();
            //#endif
            pass.setPipeline(this.countPipeline);
            pass.setRenderTarget(this.counts[next].target);
            pass.setRenderState(this.state.viewport(0, 0, SINGLE_TEXEL, SINGLE_TEXEL));
            pass.bind(this.bindings.clear().texture2D(FRAME_UNIT, this.copy).texture2D(HISTORY_UNIT, this.counts[this.current].texture));
            pass.uniformInt(this.countPipeline.uniform("frameSource"), FRAME_UNIT);
            pass.uniformInt(this.countPipeline.uniform("previousCount"), HISTORY_UNIT);
            pass.uniformFloat(this.countPipeline.uniform("frameSeconds"), frameSeconds);
            pass.uniformInt(this.countPipeline.uniform("hasHistory"), this.hasHistory ? 1 : 0);
            pass.uniformInt(this.countPipeline.uniform("isCameraSettled"), this.isCameraSettled(frameSeconds) ? 1 : 0);
            pass.drawFullscreen();
        }
        try (ChaosGpuRenderPass pass = this.executor.beginRenderPass(STRENGTH_LABEL)) {
            //#if MC < 26.3
            pass.retainRenderTarget();
            //#endif
            pass.setPipeline(this.strengthPipeline);
            pass.setRenderTarget(this.strength[next].target);
            pass.setRenderState(this.state.viewport(0, 0, SINGLE_TEXEL, SINGLE_TEXEL));
            pass.bind(this.bindings.clear()
                    .texture2D(FRAME_UNIT, this.copy)
                    .texture2D(STATE_UNIT, this.counts[next].texture)
                    .texture2D(HISTORY_UNIT, this.strength[this.current].texture));
            pass.uniformInt(this.strengthPipeline.uniform("frameSource"), FRAME_UNIT);
            pass.uniformInt(this.strengthPipeline.uniform("countState"), STATE_UNIT);
            pass.uniformInt(this.strengthPipeline.uniform("previousMitigation"), HISTORY_UNIT);
            pass.uniformFloat(this.strengthPipeline.uniform("frameSeconds"), frameSeconds);
            pass.uniformInt(this.strengthPipeline.uniform("hasHistory"), this.hasHistory ? 1 : 0);
            pass.drawFullscreen();
        }
        this.current = next;
        this.hasHistory = true;
    }

    private boolean isCameraSettled(float frameSeconds) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        float yawDelta = Math.abs(camera.getYRot() - this.lastYaw) % FULL_TURN_DEGREES;
        float turned = Math.max(Math.min(yawDelta, FULL_TURN_DEGREES - yawDelta), Math.abs(camera.getXRot() - this.lastPitch));
        this.lastYaw = camera.getYRot();
        this.lastPitch = camera.getXRot();
        boolean isTurning = frameSeconds > 0.0f && turned / frameSeconds > SETTLED_DEGREES_PER_SECOND;
        this.settledSeconds = isTurning ? 0.0f : this.settledSeconds + frameSeconds;
        return this.settledSeconds >= SETTLE_SECONDS;
    }

    private float frameSeconds() {
        long now = ChaosClock.nanos();
        float seconds = this.lastFrameNanos == 0L ? 0.0f : (now - this.lastFrameNanos) / NANOS_PER_SECOND;
        this.lastFrameNanos = now;
        return Math.min(seconds, MAX_FRAME_SECONDS);
    }

    private boolean prepare() {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.build = null;
            this.countPipeline = null;
            this.strengthPipeline = null;
            this.applyPipeline = null;
            this.copy = null;
            this.copyTarget = null;
            this.counts[0] = null;
            this.hasHistory = false;
            this.hasFailed = false;
        }
        if (this.applyPipeline != null || this.hasFailed) return this.applyPipeline != null;
        if (this.build == null) this.build = new AvelPipelineBuild(this.executor, AvelFeaturePipelines.pipeline(COUNT_LABEL, COUNT_SHADER), AvelFeaturePipelines.pipeline(STRENGTH_LABEL, STRENGTH_SHADER), AvelFeaturePipelines.pipeline(APPLY_LABEL, APPLY_SHADER));
        if (!this.build.isReady()) return false;
        ChaosGpuPipeline[] built = AvelFeaturePipelines.finish(this.build, APPLY_LABEL);
        this.build = null;
        this.hasFailed = built == null;
        if (built == null) return false;
        this.countPipeline = built[0];
        this.strengthPipeline = built[1];
        this.applyPipeline = built[2];
        return true;
    }

    private void ensureTargets(int width, int height) {
        if (this.counts[0] == null) {
            for (int index = 0; index < 2; index++) {
                this.counts[index] = new StateTexture(this.executor, COUNT_LABEL);
                this.strength[index] = new StateTexture(this.executor, STRENGTH_LABEL);
            }
        }
        if (this.copy != null && this.copy.width() == width && this.copy.height() == height) return;
        if (this.copy != null) {
            this.copyTarget.close();
            this.copy.close();
        }
        this.copy = this.executor.createTexture2D(APPLY_LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.executor.setSampler(this.copy, ChaosGpuSampler.NEAREST_CLAMP);
        this.copyTarget = this.executor.createRenderTarget(APPLY_LABEL, new ChaosGpuTexture[] {this.copy}, null);
        this.hasHistory = false;
    }

    private static final class StateTexture {
        final ChaosGpuTexture texture;
        final ChaosGpuRenderTarget target;

        StateTexture(ChaosGpuExecutor executor, String label) {
            this.texture = executor.createTexture2D(label, ChaosGpuTextureFormat.RGBA32F, SINGLE_TEXEL, SINGLE_TEXEL, SINGLE_LEVEL);
            executor.setSampler(this.texture, ChaosGpuSampler.NEAREST_CLAMP);
            this.target = executor.createRenderTarget(label, new ChaosGpuTexture[] {this.texture}, null);
        }
    }
}
