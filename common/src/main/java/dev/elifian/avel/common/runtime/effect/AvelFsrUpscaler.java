package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.pass.AvelAttachments;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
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
import java.util.function.Consumer;

public final class AvelFsrUpscaler {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String EASU_SHADER = "runtime/fsr/easu.fsh";
    private static final String RCAS_SHADER = "runtime/fsr/rcas.fsh";
    private static final String OUTPUT_NAME = "avel_fragColor";
    private static final int OUTPUT_LOCATION = 0;
    private static final int SOURCE_UNIT = 0;
    private static final int SINGLE_LEVEL = 1;
    private static final float PERCENT = 100.0F;
    private static final float NATIVE_SHARPNESS = 0.3F;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState state = AvelPassStates.overlayState(ChaosGpuBlend.OFF);
    private final AvelTemporalUpscaler temporal;
    private ChaosGpuPipeline easu;
    private ChaosGpuPipeline rcas;
    private int easuSource;
    private int easuSourceSize;
    private int easuOutputSize;
    private int rcasSource;
    private int rcasSharpness;
    private boolean hasFailed;
    private ChaosGpuTexture input;
    private ChaosGpuRenderTarget inputTarget;
    private ChaosGpuTexture upscaled;
    private ChaosGpuRenderTarget upscaledTarget;

    public AvelFsrUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter, boolean isTemporal) {
        this.executor = executor;
        this.problemReporter = problemReporter;
        this.temporal = isTemporal ? new AvelTemporalUpscaler(executor, problemReporter) : null;
    }

    public AvelTemporalUpscaler activeTemporal() {
        return this.temporal != null && isAvailable() && this.temporal.isAvailable() ? this.temporal : null;
    }

    public boolean isAvailable() {
        if (this.easu == null && !this.hasFailed) createPipelines();
        return !this.hasFailed;
    }

    public ChaosGpuRenderTarget input(int width, int height) {
        if (this.input == null || this.input.width() != width || this.input.height() != height) {
            closeTarget(this.inputTarget, this.input);
            this.input = this.executor.createTexture2D("avel fsr input", ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
            this.inputTarget = this.executor.createRenderTarget("avel fsr input", new ChaosGpuTexture[] {this.input}, null);
        }
        return this.inputTarget;
    }

    public void upscaleToMainTarget(AvelTargets targets, int outputWidth, int outputHeight) {
        AvelTemporalUpscaler active = activeTemporal();
        if (active != null) {
            float sharpness = this.input.width() < outputWidth ? sharpness() : sharpness() * NATIVE_SHARPNESS;
            sharpenToMainTarget(active.resolve(this.input, targets, outputWidth, outputHeight), outputWidth, outputHeight, sharpness);
            return;
        }
        upscaleToMainTarget(this.input, this.input.width(), this.input.height(), outputWidth, outputHeight);
    }

    public void upscaleToMainTarget(ChaosGpuTexture source, int sourceWidth, int sourceHeight, int outputWidth, int outputHeight) {
        if (this.upscaled == null || this.upscaled.width() != outputWidth || this.upscaled.height() != outputHeight) {
            closeTarget(this.upscaledTarget, this.upscaled);
            this.upscaled = this.executor.createTexture2D("avel fsr upscaled", ChaosGpuTextureFormat.RGBA8, outputWidth, outputHeight, SINGLE_LEVEL);
            this.upscaledTarget = this.executor.createRenderTarget("avel fsr upscaled", new ChaosGpuTexture[] {this.upscaled}, null);
        }
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel fsr");
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            pass.setPipeline(this.easu);
            pass.setRenderTarget(this.upscaledTarget);
            pass.setDrawBuffers(AvelAttachments.sequential(1));
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
            pass.uniformInt(this.easuSource, SOURCE_UNIT);
            pass.uniformFloat2(this.easuSourceSize, sourceWidth, sourceHeight);
            pass.uniformFloat2(this.easuOutputSize, outputWidth, outputHeight);
            pass.drawFullscreen();

            pass.setPipeline(this.rcas);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, this.upscaled));
            pass.uniformInt(this.rcasSource, SOURCE_UNIT);
            pass.uniformFloat(this.rcasSharpness, sharpness());
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private void sharpenToMainTarget(ChaosGpuTexture source, int outputWidth, int outputHeight, float sharpness) {
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel fsr sharpen");
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            pass.setPipeline(this.rcas);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            pass.setDrawBuffers(AvelAttachments.sequential(1));
            pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
            pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
            pass.uniformInt(this.rcasSource, SOURCE_UNIT);
            pass.uniformFloat(this.rcasSharpness, sharpness);
            pass.drawFullscreen();
        } finally {
            pass.close();
        }
    }

    private static float sharpness() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        return manager.settingsPreview().upscalerSharpness(manager.setting(AvelConfig.UPSCALER_SHARPNESS)) / PERCENT;
    }

    public void close() {
        if (this.temporal != null) this.temporal.close();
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
        String vertex = AvelShaderResources.load(VERTEX_SHADER);
        try {
            this.easu = createPipeline("avel fsr easu", vertex, AvelShaderResources.load(EASU_SHADER));
            this.rcas = createPipeline("avel fsr rcas", vertex, AvelShaderResources.load(RCAS_SHADER));
            this.easuSource = this.easu.uniform("avel_source");
            this.easuSourceSize = this.easu.uniform("avel_sourceSize");
            this.easuOutputSize = this.easu.uniform("avel_outputSize");
            this.rcasSource = this.rcas.uniform("avel_source");
            this.rcasSharpness = this.rcas.uniform("avel_sharpness");
        } catch (RuntimeException exception) {
            Avel.LOGGER.error("Cannot build the FSR upscaler", exception);
            this.problemReporter.accept("FSR upscaler is unavailable, using bilinear scaling: " + exception.getMessage());
            this.hasFailed = true;
            if (this.easu != null) {
                this.easu.close();
                this.easu = null;
            }
        }
    }

    private ChaosGpuPipeline createPipeline(String label, String vertex, String fragment) {
        return this.executor.createPipeline(ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", vertex), ChaosGpuShaderSource.raw(label + " fragment", fragment)).fragmentOutput(OUTPUT_NAME, OUTPUT_LOCATION));
    }

    private static void closeTarget(ChaosGpuRenderTarget target, ChaosGpuTexture texture) {
        if (target != null) target.close();
        if (texture != null) texture.close();
    }
}
