package dev.elifian.chaoslumen.common.vision;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPass;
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
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import net.minecraft.client.Minecraft;

public final class LumenColorCorrection {
    static final String VERTEX_SHADER = "runtime/menu/layer.vsh";
    private static final String CORRECTION_SHADER = "runtime/color/correct.fsh";
    private static final String CORRECTION_LIBRARY = "runtime/color/correction.glsl";
    private static final String CORRECTION_INCLUDE = "#include \"correction.glsl\"";
    private static final String LABEL = "lumen color correction";
    private static final int SOURCE_UNIT = 0;
    private static final int COLOR_ATTACHMENT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final LumenColorCorrection INSTANCE = new LumenColorCorrection();

    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuHostState hostState = new ChaosGpuHostState();
    private final ChaosGpuRenderState state = ChaosGpuRenderState.create().colorWrite(true)
            .depthTest(ChaosGpuCompare.ALWAYS).cullMode(ChaosGpuRenderState.CullMode.NONE).noScissor()
            .blend(ChaosGpuBlend.OFF);
    private LumenColorProfile saved;
    private LumenColorProfile preview;
    private LumenColorProfile uploadedProfile;
    private float[] simulation;
    private LumenColorModel.Axes axes;
    private ChaosGpuExecutor executor;
    private ChaosGpuPipeline pipeline;
    private boolean hasFailed;
    private ChaosGpuTexture copy;
    private ChaosGpuRenderTarget copyTarget;

    private LumenColorCorrection() {
    }

    public static LumenColorCorrection get() {
        return INSTANCE;
    }

    public LumenColorProfile savedProfile() {
        if (this.saved == null) {
            LumenRuntimeManager manager = LumenRuntimeManager.get();
            this.saved = new LumenColorProfile(
                    LumenColorProfile.Deficiency.ofConfigName(manager.setting(LumenConfig.COLOR_VISION)),
                    manager.setting(LumenConfig.COLOR_VISION_SEVERITY),
                    LumenColorProfile.Method.ofConfigName(manager.setting(LumenConfig.COLOR_CORRECTION)),
                    manager.setting(LumenConfig.COLOR_CORRECTION_STRENGTH),
                    manager.setting(LumenConfig.COLOR_CORRECTION_ENABLED));
        }
        return this.saved;
    }

    public void save(LumenColorProfile profile) {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        manager.setSetting(LumenConfig.COLOR_VISION, profile.deficiency().configName());
        manager.setSetting(LumenConfig.COLOR_VISION_SEVERITY, profile.severity());
        manager.setSetting(LumenConfig.COLOR_CORRECTION, profile.method().configName());
        manager.setSetting(LumenConfig.COLOR_CORRECTION_STRENGTH, profile.strength());
        manager.setSetting(LumenConfig.COLOR_CORRECTION_ENABLED, profile.isEnabled());
        this.saved = profile;
    }

    public void preview(LumenColorProfile profile) {
        this.preview = profile;
    }

    public void endPreview() {
        this.preview = null;
    }

    public void applyToFrame() {
        LumenColorProfile profile = this.preview != null ? this.preview : this.savedProfile();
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

    void bindProfile(ChaosGpuPass pass, ChaosGpuPipeline target, LumenColorProfile profile) {
        if (!profile.equals(this.uploadedProfile)) {
            this.uploadedProfile = profile;
            this.simulation = LumenColorModel.simulation(profile.deficiency(), profile.severity());
            this.axes = LumenColorModel.correctionAxes(this.simulation);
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

    static String withCorrectionLibrary(String source) {
        return source.replace(CORRECTION_INCLUDE, LumenShaderResources.load(CORRECTION_LIBRARY));
    }

    static ChaosGpuPipeline compile(ChaosGpuExecutor executor, String label, String fragmentShader) {
        try {
            return executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label,
                    ChaosGpuShaderSource.raw(label + " vertex", LumenShaderResources.load(VERTEX_SHADER)),
                    ChaosGpuShaderSource.raw(label, withCorrectionLibrary(LumenShaderResources.load(fragmentShader)))));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot compile {}", label, exception);
            return null;
        }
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
            this.pipeline = compile(this.executor, LABEL, CORRECTION_SHADER);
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
