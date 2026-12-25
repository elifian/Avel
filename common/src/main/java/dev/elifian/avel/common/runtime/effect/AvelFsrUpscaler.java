package dev.elifian.avel.common.runtime.effect;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelShaderResources;
import dev.elifian.avel.common.config.AvelConfig;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.graph.AvelEffectContext;
import dev.elifian.avel.common.runtime.graph.AvelGraphEffect;
import dev.elifian.avel.common.runtime.graph.AvelPassRecorder;
import dev.elifian.avel.common.runtime.program.AvelPipelineBuild;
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
import org.jetbrains.annotations.Nullable;

/**
 * FSR 1 spatial upscaler, the effect of {@link AvelBuiltinGraph#FSR}: EASU from the render-sized upscaler input to the
 * screen size, then RCAS into the output; at sharpness 0 EASU writes the output itself. Its RCAS also sharpens the
 * temporal upscaler's resolve.
 */
public final class AvelFsrUpscaler implements AvelGraphEffect {
    private static final String VERTEX_SHADER = "runtime/fsr/fullscreen.vsh";
    private static final String EASU_SHADER = "runtime/fsr/easu.fsh";
    private static final String RCAS_SHADER = "runtime/fsr/rcas.fsh";
    private static final String OUTPUT_NAME = "avel_fragColor";
    private static final int OUTPUT_LOCATION = 0;
    private static final int SOURCE_UNIT = 0;
    /** Access positions of the built-in FSR node: the upscaler input, then the output. */
    private static final int SOURCE_ACCESS = 0;
    private static final int OUTPUT_ACCESS = 1;
    private static final int SINGLE_LEVEL = 1;
    private static final float PERCENT = 100.0F;
    private static final float NATIVE_SHARPNESS = 0.3F;
    /** Set once a build failed: the driver can't build these shaders, so later upscalers don't try and scale bilinearly. */
    private static boolean isUnsupported;

    private final ChaosGpuExecutor executor;
    private final Consumer<String> problemReporter;
    private final ChaosGpuBindings bindings = new ChaosGpuBindings();
    private final ChaosGpuRenderState state = AvelEffectTarget.overlayState(ChaosGpuBlend.OFF);
    private final AvelEffectTarget upscaledPass = new AvelEffectTarget("avel fsr easu", true);
    private final AvelEffectTarget outputPass = new AvelEffectTarget("avel fsr rcas", true);
    private ChaosGpuPipeline easu;
    private ChaosGpuPipeline rcas;
    private int easuSource;
    private int easuSourceSize;
    private int easuOutputSize;
    private int rcasSource;
    private int rcasSharpness;
    private @Nullable AvelPipelineBuild build;
    private ChaosGpuTexture upscaled;
    private ChaosGpuRenderTarget upscaledTarget;

    public AvelFsrUpscaler(ChaosGpuExecutor executor, Consumer<String> problemReporter) {
        this.executor = executor;
        this.problemReporter = problemReporter;
    }

    /** Starts building the pipelines on first ask; false once a build failed. */
    public boolean isAvailable() {
        if (!isUnsupported && this.easu == null && this.build == null) startPipelines();
        return !isUnsupported;
    }

    @Override
    public boolean isReady() {
        if (this.build != null && this.build.isReady()) takePipelines();
        return this.easu != null;
    }

    public void upscaleToMainTarget(ChaosGpuTexture source, int sourceWidth, int sourceHeight, int outputWidth, int outputHeight) {
        float sharpness = sharpness();
        if (sharpness > 0.0F) ensureUpscaled(outputWidth, outputHeight);
        ChaosGpuRenderPass pass = this.executor.beginRenderPass("avel fsr");
        //#if MC < 26.3
        pass.retainRenderTarget();
        //#endif
        try {
            if (sharpness <= 0.0F) {
                pass.setRenderTarget(this.executor.mainRenderTarget());
                drawEasu(pass, source, sourceWidth, sourceHeight, outputWidth, outputHeight);
                return;
            }
            pass.setRenderTarget(this.upscaledTarget);
            pass.setDrawBuffers(AvelPassRecorder.sequentialDrawBuffers(1));
            drawEasu(pass, source, sourceWidth, sourceHeight, outputWidth, outputHeight);
            pass.setRenderTarget(this.executor.mainRenderTarget());
            drawRcas(pass, this.upscaled, sharpness, outputWidth, outputHeight);
        } finally {
            pass.close();
        }
    }

    @Override
    public void run(AvelEffectContext context) {
        ChaosGpuTexture output = context.texture(OUTPUT_ACCESS);
        ChaosGpuTexture source = context.texture(SOURCE_ACCESS);
        float sharpness = sharpness();
        if (sharpness <= 0.0F) {
            upscale(source, output);
            return;
        }
        ensureUpscaled(output.width(), output.height());
        upscale(source, this.upscaled);
        sharpen(this.upscaled, output, sharpness);
    }

    private void upscale(ChaosGpuTexture source, ChaosGpuTexture target) {
        try (ChaosGpuRenderPass pass = this.upscaledPass.begin(this.executor, target)) {
            drawEasu(pass, source, source.width(), source.height(), target.width(), target.height());
        }
    }

    /** RCAS from source into output at the output size. */
    private void sharpen(ChaosGpuTexture source, ChaosGpuTexture output, float sharpness) {
        try (ChaosGpuRenderPass pass = this.outputPass.begin(this.executor, output)) {
            drawRcas(pass, source, sharpness, output.width(), output.height());
        }
    }

    /** Sharpness of a temporal resolve: a native-size resolve has no upscaling blur and takes a fraction. */
    static float temporalSharpness(ChaosGpuTexture input, int outputWidth) {
        return input.width() < outputWidth ? sharpness() : sharpness() * NATIVE_SHARPNESS;
    }

    private void ensureUpscaled(int width, int height) {
        if (this.upscaled != null && this.upscaled.width() == width && this.upscaled.height() == height) return;
        closeTarget(this.upscaledTarget, this.upscaled);
        this.upscaled = this.executor.createTexture2D("avel fsr upscaled", ChaosGpuTextureFormat.RGBA8, width, height, SINGLE_LEVEL);
        this.upscaledTarget = this.executor.createRenderTarget("avel fsr upscaled", new ChaosGpuTexture[] {this.upscaled}, null);
    }

    private void drawEasu(ChaosGpuRenderPass pass, ChaosGpuTexture source, int sourceWidth, int sourceHeight, int outputWidth, int outputHeight) {
        pass.setPipeline(this.easu);
        pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
        pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
        pass.uniformInt(this.easuSource, SOURCE_UNIT);
        pass.uniformFloat2(this.easuSourceSize, sourceWidth, sourceHeight);
        pass.uniformFloat2(this.easuOutputSize, outputWidth, outputHeight);
        pass.drawFullscreen();
    }

    private void drawRcas(ChaosGpuRenderPass pass, ChaosGpuTexture source, float sharpness, int outputWidth, int outputHeight) {
        pass.setPipeline(this.rcas);
        pass.setRenderState(this.state.viewport(0, 0, outputWidth, outputHeight));
        pass.bind(this.bindings.clear().texture2D(SOURCE_UNIT, source));
        pass.uniformInt(this.rcasSource, SOURCE_UNIT);
        pass.uniformFloat(this.rcasSharpness, sharpness);
        pass.drawFullscreen();
    }

    private static float sharpness() {
        AvelRuntimeManager manager = AvelRuntimeManager.get();
        return manager.settingsPreview().upscalerSharpness(manager.setting(AvelConfig.UPSCALER_SHARPNESS)) / PERCENT;
    }

    @Override
    public void close() {
        closeTarget(this.upscaledTarget, this.upscaled);
        this.upscaled = null;
        this.upscaledTarget = null;
        if (this.easu != null) {
            this.easu.close();
            this.rcas.close();
            this.easu = null;
            this.rcas = null;
        }
        if (this.build != null) this.build.cancel();
        this.build = null;
    }

    private void startPipelines() {
        try {
            String vertex = AvelShaderResources.load(VERTEX_SHADER);
            this.build = new AvelPipelineBuild(this.executor, pipeline("avel fsr easu", vertex, AvelShaderResources.load(EASU_SHADER)), pipeline("avel fsr rcas", vertex, AvelShaderResources.load(RCAS_SHADER)));
        } catch (RuntimeException exception) {
            fail(exception);
        }
    }

    private void takePipelines() {
        AvelPipelineBuild build = this.build;
        this.build = null;
        try {
            ChaosGpuPipeline[] pipelines = build.finish();
            this.easu = pipelines[0];
            this.rcas = pipelines[1];
            this.easuSource = this.easu.uniform("avel_source");
            this.easuSourceSize = this.easu.uniform("avel_sourceSize");
            this.easuOutputSize = this.easu.uniform("avel_outputSize");
            this.rcasSource = this.rcas.uniform("avel_source");
            this.rcasSharpness = this.rcas.uniform("avel_sharpness");
        } catch (RuntimeException exception) {
            fail(exception);
        }
    }

    /** The plan that runs FSR never swaps in; the reload builds one that scales bilinearly instead. */
    private void fail(RuntimeException exception) {
        Avel.LOGGER.error("Cannot build the FSR upscaler", exception);
        this.problemReporter.accept("FSR upscaler is unavailable, using bilinear scaling: " + exception.getMessage());
        isUnsupported = true;
        AvelRuntimeManager.get().reload();
    }

    private static ChaosGpuPipelineDescriptor pipeline(String label, String vertex, String fragment) {
        return ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vertex", vertex), ChaosGpuShaderSource.raw(label + " fragment", fragment)).fragmentOutput(OUTPUT_NAME, OUTPUT_LOCATION);
    }

    private static void closeTarget(ChaosGpuRenderTarget target, ChaosGpuTexture texture) {
        if (target != null) target.close();
        if (texture != null) texture.close();
    }
}
