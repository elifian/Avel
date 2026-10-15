package dev.elifian.chaoslumen.common.runtime.effect;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.config.LumenConfig;
import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.pass.LumenAttachments;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassStates;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import java.util.function.Consumer;

public final class LumenFsrUpscaler {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String EASU_SHADER = "runtime/fsr/easu.fsh";
    private static final String RCAS_SHADER = "runtime/fsr/rcas.fsh";
    private static final String OUTPUT_NAME = "lumen_fragColor";
    private static final int OUTPUT_LOCATION = 0;
    private static final int SOURCE_UNIT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final float PERCENT = 100.0F;
    private static final float NATIVE_SHARPNESS = 0.3F;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState state = LumenPassStates.overlayState(ChaosGpuBlend.OFF);
    private final LumenTemporalUpscaler temporal;
    private ChaosGpuPipeline easu;
    private ChaosGpuPipeline rcas;
    private boolean hasFailed;
    private ChaosGpuTexture input;
    private ChaosGpuRenderTarget inputTarget;
    private ChaosGpuTexture upscaled;
    private ChaosGpuRenderTarget upscaledTarget;

    public LumenFsrUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter, boolean isTemporal) {
        this.executor = executor;
        this.problemReporter = problemReporter;
        this.temporal = isTemporal ? new LumenTemporalUpscaler(executor, problemReporter) : null;
    }

    public LumenTemporalUpscaler activeTemporal() {
        return this.temporal != null && isAvailable() && this.temporal.isAvailable() ? this.temporal : null;
    }

    public boolean isAvailable() {
        if (this.easu == null && !this.hasFailed) {
            createPipelines();
        }
        return !this.hasFailed;
    }

    public ChaosGpuRenderTarget input(int width, int height) {
        if (this.input == null || this.input.width() != width || this.input.height() != height) {
            closeTarget(this.inputTarget, this.input);
            this.input = this.executor.createTexture2D("lumen fsr input", ChaosGpuTextureFormat.RGBA8, width, height,
                    SINGLE_LEVEL);
            this.inputTarget = this.executor.createRenderTarget("lumen fsr input",
                    new ChaosGpuTexture[] {this.input}, null);
        }
        return this.inputTarget;
    }

    public void upscaleToMainTarget(LumenTargets targets, int outputWidth, int outputHeight) {
        LumenTemporalUpscaler active = activeTemporal();
        if (active != null) {
            float sharpness = this.input.width() < outputWidth ? sharpness() : sharpness() * NATIVE_SHARPNESS;
            sharpenToMainTarget(active.resolve(this.input, targets, outputWidth, outputHeight), outputWidth,
                    outputHeight, sharpness);
            return;
        }
        if (this.upscaled == null || this.upscaled.width() != outputWidth || this.upscaled.height() != outputHeight) {
            closeTarget(this.upscaledTarget, this.upscaled);
            this.upscaled = this.executor.createTexture2D("lumen fsr upscaled", ChaosGpuTextureFormat.RGBA8,
                    outputWidth, outputHeight, SINGLE_LEVEL);
            this.upscaledTarget = this.executor.createRenderTarget("lumen fsr upscaled",
                    new ChaosGpuTexture[] {this.upscaled}, null);
        }
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("lumen fsr");
        try {
            pass.setPipeline(this.easu);
            pass.setRenderTarget(this.upscaledTarget);
            pass.setDrawBuffers(LumenAttachments.sequential(1));
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.input));
            pass.uniformInt(this.easu.uniform("lumen_source"), SOURCE_UNIT);
            pass.uniformFloat2(this.easu.uniform("lumen_sourceSize"), this.input.width(), this.input.height());
            pass.uniformFloat2(this.easu.uniform("lumen_outputSize"), outputWidth, outputHeight);
            pass.drawFullscreen();

            pass.setPipeline(this.rcas);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.upscaled));
            pass.uniformInt(this.rcas.uniform("lumen_source"), SOURCE_UNIT);
            pass.uniformFloat(this.rcas.uniform("lumen_sharpness"), sharpness());
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void sharpenToMainTarget(ChaosGpuTexture source, int outputWidth, int outputHeight, float sharpness) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("lumen fsr sharpen");
        try {
            pass.setPipeline(this.rcas);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setDrawBuffers(LumenAttachments.sequential(1));
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
            pass.uniformInt(this.rcas.uniform("lumen_source"), SOURCE_UNIT);
            pass.uniformFloat(this.rcas.uniform("lumen_sharpness"), sharpness);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private static float sharpness() {
        LumenRuntimeManager manager = LumenRuntimeManager.get();
        return manager.settingsPreview().upscalerSharpness(manager.setting(LumenConfig.UPSCALER_SHARPNESS)) / PERCENT;
    }

    public void close() {
        if (this.temporal != null) {
            this.temporal.close();
        }
        closeTarget(this.inputTarget, this.input);
        closeTarget(this.upscaledTarget, this.upscaled);
        this.input = null;
        this.inputTarget = null;
        this.upscaled = null;
        this.upscaledTarget = null;
        if (this.easu != null) {
            this.easu.close();
            this.rcas.close();
            this.easu = null;
            this.rcas = null;
        }
    }

    private void createPipelines() {
        String vertex = LumenShaderResources.load(VERTEX_SHADER);
        try {
            this.easu = createPipeline("lumen fsr easu", vertex, LumenShaderResources.load(EASU_SHADER));
            this.rcas = createPipeline("lumen fsr rcas", vertex, LumenShaderResources.load(RCAS_SHADER));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.error("Cannot build the FSR upscaler", exception);
            this.problemReporter.accept("FSR upscaler is unavailable, using bilinear scaling: "
                    + exception.getMessage());
            this.hasFailed = true;
            if (this.easu != null) {
                this.easu.close();
                this.easu = null;
            }
        }
    }

    private ChaosGpuPipeline createPipeline(String label, String vertex, String fragment) {
        return this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label,
                ChaosGpuShaderSource.raw(label + " vertex", vertex),
                ChaosGpuShaderSource.raw(label + " fragment", fragment)).fragmentOutput(OUTPUT_NAME, OUTPUT_LOCATION));
    }

    private static void closeTarget(ChaosGpuRenderTarget target, ChaosGpuTexture texture) {
        if (target != null) {
            target.close();
        }
        if (texture != null) {
            texture.close();
        }
    }
}
