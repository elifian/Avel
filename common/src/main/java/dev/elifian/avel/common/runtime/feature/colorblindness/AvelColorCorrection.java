package dev.elifian.avel.common.runtime.feature.colorblindness;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.config.AvelColorProfile;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.feature.AvelFeaturePipelines;
import dev.elifian.avel.common.runtime.graph.AvelPassRecorder;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSampler;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

public final class AvelColorCorrection {
    private static final String CORRECTION_SHADER = "runtime/color/correct.fsh";
    private static final String LABEL = "avel color correction";
    private static final int SOURCE_UNIT = 0;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final int FRAME_OUTPUTS = 1;
    private static final String[] RED_GREEN_ROWS = {"colorRedGreenRow0", "colorRedGreenRow1", "colorRedGreenRow2"};
    private static final String[] BLUE_SIDE_ROWS = {"colorBlueSideRow0", "colorBlueSideRow1", "colorBlueSideRow2"};
    private static final String[] RED_SIDE_ROWS = {"colorRedSideRow0", "colorRedSideRow1", "colorRedSideRow2"};
    private static final String[] RED_GREEN_AXIS = {"colorRedGreenLost", "colorRedGreenCarrier", "colorRedGreenLightness", "colorRedGreenShift"};
    private static final String[] BLUE_YELLOW_AXIS = {"colorBlueYellowLost", "colorBlueYellowCarrier", "colorBlueYellowLightness", "colorBlueYellowShift"};
    private static final AvelColorCorrection INSTANCE = new AvelColorCorrection();

    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create()
            .colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS)
            .cullMode(ChaosGpuRenderState.CullMode.NONE)
            .noScissor()
            .blend(ChaosGpuBlend.OFF);
    private AvelColorProfile saved;
    private AvelColorProfile preview;
    private AvelColorProfile uploadedProfile;
    private AvelColorModel.Correction correction;
    private ChaosGpuExecutor executor;
    private @Nullable AvelPipelineBuild build;
    private ChaosGpuPipeline pipeline;
    private boolean hasFailed;
    private ChaosGpuTexture copy;
    private ChaosGpuRenderTarget copyTarget;

    private AvelColorCorrection() {
    }

    public static AvelColorCorrection get() {
        return INSTANCE;
    }

    public AvelColorProfile savedProfile() {
        if (this.saved == null) {
            AvelRuntimeManager manager = AvelRuntimeManager.get();
            this.saved = AvelColorProfile.fromConfig(manager.setting(AvelConfig.COLOR_BLINDNESS), manager.setting(AvelConfig.COLOR_BLINDNESS_SEVERITY), manager.setting(AvelConfig.COLOR_BLINDNESS_BLUE_YELLOW), manager.setting(AvelConfig.COLOR_CORRECTION_STRENGTH), manager.setting(AvelConfig.COLOR_CORRECTION_ENABLED));
        }
        return this.saved;
    }

    /** Drops the cached profile so a change from any source (a screen, the config file) reaches the next frame. */
    public void settingsChanged() {
        this.saved = null;
    }

    public void save(AvelColorProfile profile) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(AvelConfig.COLOR_BLINDNESS, profile.redGreen() > 0.0f ? profile.redGreenType().configName() : null);
        manager.setSetting(AvelConfig.COLOR_BLINDNESS_SEVERITY, hundredths(profile.redGreen()));
        manager.setSetting(AvelConfig.COLOR_BLINDNESS_BLUE_YELLOW, hundredths(profile.blueYellow()));
        manager.setSetting(AvelConfig.COLOR_CORRECTION_STRENGTH, hundredths(profile.strength()));
        manager.setSetting(AvelConfig.COLOR_CORRECTION_ENABLED, profile.isEnabled());
    }

    // Float steps leave values like 0.79999995 in the file the player reads; finer than a percent is noise.
    private static float hundredths(float value) {
        return Math.round(value * 100.0f) / 100.0f;
    }

    public void preview(AvelColorProfile profile) {
        this.preview = profile;
    }

    public void endPreview() {
        this.preview = null;
    }

    public void applyToFrame() {
        AvelColorProfile profile = this.preview != null ? this.preview : this.savedProfile();
        if (!profile.corrects() || !this.prepare()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        this.ensureTargets(main.width, main.height);
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        try {
            this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.copyTarget, COLOR_ATTACHMENT, false);
            ChaosGpuRenderPass pass = this.executor.beginRenderPass(LABEL);
            //#if MC < 26.3
            pass.retainRenderTarget();
            //#endif
            try {
                this.correct(pass, profile);
                pass.setRenderTarget(this.executor.mainRenderTarget());
                pass.setDrawBuffers(AvelPassRecorder.sequentialDrawBuffers(FRAME_OUTPUTS));
                pass.setRenderState(this.state.viewport(0, 0, main.width, main.height));
                pass.drawFullscreen();
            } finally {
                pass.close();
            }
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

    private void correct(ChaosGpuPass pass, AvelColorProfile profile) {
        if (!profile.equals(this.uploadedProfile)) {
            this.uploadedProfile = profile;
            this.correction = AvelColorModel.correction(profile);
        }
        pass.setPipeline(this.pipeline);
        pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.copy));
        pass.uniformInt(this.pipeline.uniform("colorSource"), SOURCE_UNIT);
        AvelColorModel.Observer observer = this.correction.observer();
        this.uniformMatrix(pass, RED_GREEN_ROWS, observer.redGreen());
        this.uniformMatrix(pass, BLUE_SIDE_ROWS, observer.blueSide());
        this.uniformMatrix(pass, RED_SIDE_ROWS, observer.redSide());
        this.uniformVector(pass, "colorTritanSplit", observer.tritanSplit());
        pass.uniformFloat(this.pipeline.uniform("colorCombinedLoss"), observer.combinedLoss());
        this.uniformAxis(pass, RED_GREEN_AXIS, this.correction.redGreen());
        this.uniformAxis(pass, BLUE_YELLOW_AXIS, this.correction.blueYellow());
    }

    private void uniformAxis(ChaosGpuPass pass, String[] names, AvelColorModel.Correction.Axis axis) {
        this.uniformVector(pass, names[0], axis.lost());
        this.uniformVector(pass, names[1], axis.carrier());
        this.uniformVector(pass, names[2], axis.lightness());
        this.uniformVector(pass, names[3], axis.shift());
    }

    private void uniformMatrix(ChaosGpuPass pass, String[] rows, float[] matrix) {
        for (int row = 0; row < 3; row++) {
            pass.uniformFloat3(this.pipeline.uniform(rows[row]), matrix[row * 3], matrix[row * 3 + 1], matrix[row * 3 + 2]);
        }
    }

    private void uniformVector(ChaosGpuPass pass, String name, float[] vector) {
        pass.uniformFloat3(this.pipeline.uniform(name), vector[0], vector[1], vector[2]);
    }

    private boolean prepare() {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.build = null;
            this.pipeline = null;
            this.copy = null;
            this.copyTarget = null;
            this.hasFailed = false;
        }
        if (this.pipeline != null || this.hasFailed) return this.pipeline != null;
        if (this.build == null) this.build = new AvelPipelineBuild(this.executor, AvelFeaturePipelines.pipeline(LABEL, CORRECTION_SHADER));
        if (!this.build.isReady()) return false;
        ChaosGpuPipeline[] built = AvelFeaturePipelines.finish(this.build, LABEL);
        this.build = null;
        this.hasFailed = built == null;
        if (built != null) this.pipeline = built[0];
        return built != null;
    }

    private void ensureTargets(int width, int height) {
        if (this.copy != null && this.copy.width() == width && this.copy.height() == height) return;
        if (this.copy != null) {
            this.copyTarget.close();
            this.copy.close();
        }
        this.copy = this.executor.createTexture2D(LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.executor.setSampler(this.copy, ChaosGpuSampler.NEAREST_CLAMP);
        this.copyTarget = this.executor.createRenderTarget(LABEL, new ChaosGpuTexture[] {this.copy}, null);
    }
}
