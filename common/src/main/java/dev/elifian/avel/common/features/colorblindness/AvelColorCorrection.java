package dev.elifian.avel.common.features.colorblindness;

import com.mojang.blaze3d.pipeline.RenderTarget;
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
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.features.AvelFeaturePipelines;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import net.minecraft.client.Minecraft;

public final class AvelColorCorrection {
    private static final String CORRECTION_SHADER = "runtime/color/correct.fsh";
    private static final String LABEL = "avel color correction";
    private static final int SOURCE_UNIT = 0;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final AvelColorCorrection INSTANCE = new AvelColorCorrection();

    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create().colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS).cullMode(ChaosGpuRenderState.CullMode.NONE).noScissor()
            .blend(ChaosGpuBlend.OFF);
    private AvelColorProfile saved;
    private AvelColorProfile preview;
    private AvelColorProfile uploadedProfile;
    private float[] simulation;
    private AvelColorModel.Axes axes;
    private ChaosGpuExecutor executor;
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
            this.saved = new AvelColorProfile(
                    AvelColorProfile.Deficiency.ofConfigName(manager.setting(AvelConfig.COLOR_BLINDNESS)),
                    manager.setting(AvelConfig.COLOR_BLINDNESS_SEVERITY),
                    AvelColorProfile.Method.ofConfigName(manager.setting(AvelConfig.COLOR_CORRECTION)),
                    manager.setting(AvelConfig.COLOR_CORRECTION_STRENGTH),
                    manager.setting(AvelConfig.COLOR_CORRECTION_ENABLED));
        }
        return this.saved;
    }

    public void save(AvelColorProfile profile) {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        manager.setSetting(AvelConfig.COLOR_BLINDNESS, profile.deficiency().configName());
        manager.setSetting(AvelConfig.COLOR_BLINDNESS_SEVERITY, profile.severity());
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
        if (!profile.corrects() || !this.prepare()) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        this.ensureCopy(main.width, main.height);
        this.executor.captureHostState(this.hostState, ChaosGpuHostState.ALL);
        ChaosGpuRenderPass pass = null;
        try {
            this.executor.blitColor(this.executor.mainRenderTarget(), COLOR_ATTACHMENT, this.copyTarget,
                    COLOR_ATTACHMENT, false);
            pass = this.executor.beginRenderPass(LABEL);
            pass.setPipeline(this.pipeline);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setRenderState(this.state.viewport(0, 0, main.width, main.height));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.copy));
            pass.uniformInt(this.pipeline.uniform("colorSource"), SOURCE_UNIT);
            this.bindProfile(pass, this.pipeline, profile);
            pass.drawFullscreen();
        } finally {
            if (pass != null) {
                pass.close();
            }
            this.executor.restoreHostState(this.hostState);
        }
    }

    void bindProfile(ChaosGpuPass pass, ChaosGpuPipeline target, AvelColorProfile profile) {
        if (!profile.equals(this.uploadedProfile)) {
            this.uploadedProfile = profile;
            this.simulation = AvelColorModel.simulation(profile.deficiency(), profile.severity());
            this.axes = AvelColorModel.correctionAxes(this.simulation);
        }
        float[] matrix = this.simulation;
        pass.uniformFloat3(target.uniform("colorSimulationRow0"), matrix[0], matrix[1], matrix[2]);
        pass.uniformFloat3(target.uniform("colorSimulationRow1"), matrix[3], matrix[4], matrix[5]);
        pass.uniformFloat3(target.uniform("colorSimulationRow2"), matrix[6], matrix[7], matrix[8]);
        float[] lost = this.axes.lost();
        float[] carrier = this.axes.carrier();
        pass.uniformFloat3(target.uniform("colorLostAxis"), lost[0], lost[1], lost[2]);
        pass.uniformFloat3(target.uniform("colorCarrierAxis"), carrier[0], carrier[1], carrier[2]);
        pass.uniformFloat(target.uniform("colorStrength"), profile.strength());
        pass.uniformInt(target.uniform("colorMethod"), profile.method().shaderBits());
    }

    private boolean prepare() {
        ChaosGpuExecutor current = ChaosGpu.executor();
        if (current != this.executor) {
            this.executor = current;
            this.pipeline = null;
            this.copy = null;
            this.copyTarget = null;
            this.hasFailed = false;
        }
        if (this.pipeline == null && !this.hasFailed) {
            this.pipeline = AvelFeaturePipelines.compile(this.executor, LABEL, CORRECTION_SHADER);
            this.hasFailed = this.pipeline == null;
        }
        return this.pipeline != null;
    }

    private void ensureCopy(int width, int height) {
        if (this.copy != null && this.copy.width() == width && this.copy.height() == height) {
            return;
        }
        if (this.copy != null) {
            this.copyTarget.close();
            this.copy.close();
        }
        this.copy = this.executor.createTexture2D(LABEL, ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.executor.setSampler(this.copy, ChaosGpuSampler.NEAREST_CLAMP);
        this.copyTarget = this.executor.createRenderTarget(LABEL, new ChaosGpuTexture[] {this.copy}, null);
    }
}
