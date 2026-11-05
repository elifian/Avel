package dev.elifian.avel.common.features.colorblindness;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.features.AvelFeaturePipelines;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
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
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class AvelColorCorrection {
    private static final String ANALYSE_SHADER = "runtime/color/correct_analyse.fsh";
    private static final String BLUR_SHADER = "runtime/color/correct_blur.fsh";
    private static final String CORRECTION_SHADER = "runtime/color/correct.fsh";
    private static final String LABEL = "avel color correction";
    private static final String ANALYSE_LABEL = "avel color correction analyse";
    private static final String BLUR_LABEL = "avel color correction blur";
    private static final int SOURCE_UNIT = 0;
    private static final int LOST_UNIT = 1;
    private static final int SEEN_UNIT = 2;
    private static final int PRODUCTS_UNIT = 3;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final int ANALYSIS_OUTPUTS = 3;
    private static final int FRAME_OUTPUTS = 1;
    private static final int ANALYSIS_SCALE = 2;
    private static final float BLUR_SIGMA_PER_HEIGHT = 0.015f;
    private static final String[] RED_GREEN_ROWS = {"colorRedGreenRow0", "colorRedGreenRow1", "colorRedGreenRow2"};
    private static final String[] BLUE_SIDE_ROWS = {"colorBlueSideRow0", "colorBlueSideRow1", "colorBlueSideRow2"};
    private static final String[] RED_SIDE_ROWS = {"colorRedSideRow0", "colorRedSideRow1", "colorRedSideRow2"};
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
    private ChaosGpuPipeline analysePipeline;
    private ChaosGpuPipeline blurPipeline;
    private ChaosGpuPipeline pipeline;
    private boolean hasFailed;
    private ChaosGpuTexture copy;
    private ChaosGpuRenderTarget copyTarget;
    private final ChaosGpuTexture[] lost = new ChaosGpuTexture[2];
    private final ChaosGpuTexture[] seen = new ChaosGpuTexture[2];
    private final ChaosGpuTexture[] products = new ChaosGpuTexture[2];
    private final ChaosGpuRenderTarget[] analysisTargets = new ChaosGpuRenderTarget[2];

    private AvelColorCorrection() {
    }

    public static AvelColorCorrection get() {
        return INSTANCE;
    }

    public AvelColorProfile savedProfile() {
        if (this.saved == null) {
            AvelRuntimeManager manager = AvelRuntimeManager.get();
            this.saved = AvelColorProfile.fromConfig(manager.setting(AvelConfig.COLOR_BLINDNESS), manager.setting(AvelConfig.COLOR_BLINDNESS_SEVERITY), manager.setting(AvelConfig.COLOR_BLINDNESS_BLUE_YELLOW), AvelColorProfile.Method.ofConfigName(manager.setting(AvelConfig.COLOR_CORRECTION)), manager.setting(AvelConfig.COLOR_CORRECTION_STRENGTH), manager.setting(AvelConfig.COLOR_CORRECTION_ENABLED));
        }
        return this.saved;
    }

    public void save(AvelColorProfile profile) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(AvelConfig.COLOR_BLINDNESS, profile.redGreen() > 0.0f ? profile.redGreenType().configName() : null);
        manager.setSetting(AvelConfig.COLOR_BLINDNESS_SEVERITY, profile.redGreen());
        manager.setSetting(AvelConfig.COLOR_BLINDNESS_BLUE_YELLOW, profile.blueYellow());
        manager.setSetting(AvelConfig.COLOR_CORRECTION, profile.method().configName());
        manager.setSetting(AvelConfig.COLOR_CORRECTION_STRENGTH, profile.strength());
        manager.setSetting(AvelConfig.COLOR_CORRECTION_ENABLED, profile.isEnabled());
        this.saved = profile;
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
        int analysisWidth = this.lost[0].width();
        int analysisHeight = this.lost[0].height();
        float sigma = Math.max(1.0f, analysisHeight * BLUR_SIGMA_PER_HEIGHT);
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        try {
            this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.copyTarget, COLOR_ATTACHMENT, false);
            this.draw(ANALYSE_LABEL, this.analysisTargets[0], ANALYSIS_OUTPUTS, analysisWidth, analysisHeight, pass -> this.analyse(pass, profile));
            this.draw(BLUR_LABEL, this.analysisTargets[1], ANALYSIS_OUTPUTS, analysisWidth, analysisHeight, pass -> this.blur(pass, 0, 1, 0, sigma));
            this.draw(BLUR_LABEL, this.analysisTargets[0], ANALYSIS_OUTPUTS, analysisWidth, analysisHeight, pass -> this.blur(pass, 1, 0, 1, sigma));
            this.draw(LABEL, this.executor.mainRenderTarget(), FRAME_OUTPUTS, main.width, main.height, pass -> this.correct(pass, profile));
        } finally {
            this.executor.restoreHostState(this.hostState);
        }
    }

    private void draw(String label, ChaosGpuRenderTarget target, int outputs, int width, int height, Consumer<ChaosGpuPass> setup) {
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

    private void analyse(ChaosGpuPass pass, AvelColorProfile profile) {
        pass.setPipeline(this.analysePipeline);
        pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.copy));
        pass.uniformInt(this.analysePipeline.uniform("colorSource"), SOURCE_UNIT);
        this.bindProfile(pass, this.analysePipeline, profile);
    }

    private void blur(ChaosGpuPass pass, int source, int directionX, int directionY, float sigma) {
        pass.setPipeline(this.blurPipeline);
        pass.bind(this.bindings.clear().texture2D(LOST_UNIT, this.lost[source]).texture2D(SEEN_UNIT, this.seen[source]).texture2D(PRODUCTS_UNIT, this.products[source]));
        pass.uniformInt(this.blurPipeline.uniform("colorBlurLost"), LOST_UNIT);
        pass.uniformInt(this.blurPipeline.uniform("colorBlurSeen"), SEEN_UNIT);
        pass.uniformInt(this.blurPipeline.uniform("colorBlurProducts"), PRODUCTS_UNIT);
        pass.uniformInt2(this.blurPipeline.uniform("colorBlurDirection"), directionX, directionY);
        pass.uniformFloat(this.blurPipeline.uniform("colorBlurSigma"), sigma);
    }

    private void correct(ChaosGpuPass pass, AvelColorProfile profile) {
        pass.setPipeline(this.pipeline);
        pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.copy).texture2D(LOST_UNIT, this.lost[0]).texture2D(SEEN_UNIT, this.seen[0]).texture2D(PRODUCTS_UNIT, this.products[0]));
        pass.uniformInt(this.pipeline.uniform("colorSource"), SOURCE_UNIT);
        pass.uniformInt(this.pipeline.uniform("colorMeanLost"), LOST_UNIT);
        pass.uniformInt(this.pipeline.uniform("colorMeanSeen"), SEEN_UNIT);
        pass.uniformInt(this.pipeline.uniform("colorMeanProducts"), PRODUCTS_UNIT);
        this.bindProfile(pass, this.pipeline, profile);
    }

    private void bindProfile(ChaosGpuPass pass, ChaosGpuPipeline target, AvelColorProfile profile) {
        if (!profile.equals(this.uploadedProfile)) {
            this.uploadedProfile = profile;
            this.correction = AvelColorModel.correction(profile);
        }
        AvelColorModel.Observer observer = this.correction.observer();
        uniformMatrix(pass, target, RED_GREEN_ROWS, observer.redGreen());
        uniformMatrix(pass, target, BLUE_SIDE_ROWS, observer.blueSide());
        uniformMatrix(pass, target, RED_SIDE_ROWS, observer.redSide());
        uniformVector(pass, target, "colorTritanSplit", observer.tritanSplit());
        pass.uniformFloat(target.uniform("colorCombinedLoss"), observer.combinedLoss());
        uniformVector(pass, target, "colorRedGreenLost", this.correction.redGreen().lost());
        uniformVector(pass, target, "colorRedGreenCarrier", this.correction.redGreen().carrier());
        uniformVector(pass, target, "colorBlueYellowLost", this.correction.blueYellow().lost());
        uniformVector(pass, target, "colorBlueYellowCarrier", this.correction.blueYellow().carrier());
        float[] carrierGains = this.correction.carrierGains();
        float[] lightnessGains = this.correction.lightnessGains();
        pass.uniformFloat2(target.uniform("colorCarrierGains"), carrierGains[0], carrierGains[1]);
        pass.uniformFloat2(target.uniform("colorLightnessGains"), lightnessGains[0], lightnessGains[1]);
    }

    private static void uniformMatrix(ChaosGpuPass pass, ChaosGpuPipeline target, String[] rows, float[] matrix) {
        for (int row = 0; row < 3; row++) pass.uniformFloat3(target.uniform(rows[row]), matrix[row * 3], matrix[row * 3 + 1], matrix[row * 3 + 2]);
    }

    private static void uniformVector(ChaosGpuPass pass, ChaosGpuPipeline target, String name, float[] vector) {
        pass.uniformFloat3(target.uniform(name), vector[0], vector[1], vector[2]);
    }

    private boolean prepare() {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.analysePipeline = null;
            this.blurPipeline = null;
            this.pipeline = null;
            this.copy = null;
            this.copyTarget = null;
            this.hasFailed = false;
        }
        if (this.pipeline == null && !this.hasFailed) {
            this.analysePipeline = AvelFeaturePipelines.compile(this.executor, ANALYSE_LABEL, ANALYSE_SHADER);
            this.blurPipeline = AvelFeaturePipelines.compile(this.executor, BLUR_LABEL, BLUR_SHADER);
            this.pipeline = AvelFeaturePipelines.compile(this.executor, LABEL, CORRECTION_SHADER);
            this.hasFailed = this.analysePipeline == null || this.blurPipeline == null || this.pipeline == null;
            if (this.hasFailed) this.pipeline = null;
        }
        return this.pipeline != null;
    }

    private void ensureTargets(int width, int height) {
        if (this.copy != null && this.copy.width() == width && this.copy.height() == height) return;
        if (this.copy != null) {
            this.copyTarget.close();
            this.copy.close();
            for (int index = 0; index < 2; index++) {
                this.analysisTargets[index].close();
                this.lost[index].close();
                this.seen[index].close();
                this.products[index].close();
            }
        }
        this.copy = this.executor.createTexture2D(LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.executor.setSampler(this.copy, ChaosGpuSampler.NEAREST_CLAMP);
        this.copyTarget = this.executor.createRenderTarget(LABEL, new ChaosGpuTexture[] {this.copy}, null);
        int analysisWidth = Math.max(1, width / ANALYSIS_SCALE);
        int analysisHeight = Math.max(1, height / ANALYSIS_SCALE);
        for (int index = 0; index < 2; index++) {
            this.lost[index] = this.executor.createTexture2D(ANALYSE_LABEL, ChaosGpuTextureFormat.RGBA16F, analysisWidth, analysisHeight, SINGLE_LEVEL);
            this.seen[index] = this.executor.createTexture2D(ANALYSE_LABEL, ChaosGpuTextureFormat.RGBA16F, analysisWidth, analysisHeight, SINGLE_LEVEL);
            this.products[index] = this.executor.createTexture2D(ANALYSE_LABEL, ChaosGpuTextureFormat.RGBA32F, analysisWidth, analysisHeight, SINGLE_LEVEL);
            this.executor.setSampler(this.lost[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.executor.setSampler(this.seen[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.executor.setSampler(this.products[index], ChaosGpuSampler.LINEAR_CLAMP);
            this.analysisTargets[index] = this.executor.createRenderTarget(ANALYSE_LABEL, new ChaosGpuTexture[] {this.lost[index], this.seen[index], this.products[index]}, null);
        }
    }
}
