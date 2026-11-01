package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.avsl.compile.AvslSourceLines;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelTransformContext;
import dev.elifian.avel.common.glsl.transform.AvelTransformedProgram;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.avel.common.runtime.uniform.AvelCustomUniforms;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.Util;

public final class AvelProgramCompiler {
    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("#version\\s+(\\d+)");
    private static final int MINIMUM_COMPUTE_GLSL_VERSION = 430;
    private static final String COMPUTE_LAYOUT_LABEL = "avel:compute";
    private static final String WITHOUT_ALPHA_TEST_LABEL_SUFFIX = " without alpha test";
    private static final String TRUNCATION_MARK = " …";
    private static final boolean COMPUTE_IS_ALPHA_TESTED = false;

    private static final String SWAY_MOTION_OUTPUT = "avel_swayMotion";
    private final ChaosGpuExecutor executor;
    private final AvelCustomUniforms customUniforms;
    private final Map<String, String> constantOverrides;
    private final AvelGbufferLayout gbuffer;
    private final Consumer<String> problemReporter;
    private final IntConsumer depthSampled;
    private final Runnable allGeometryShadowDepthSampled;
    private final int maxGlslVersion;
    private final int minimumGlslVersion;
    private final boolean hasComputeShaders;
    private final boolean writesSwayMotion;
    private final AvelShaderDump dump;
    private final Set<String> reportedUnknownUniforms = new HashSet<>();
    private boolean isComputeSkipReported;

    public AvelProgramCompiler(ChaosGpuExecutor executor, AvelCustomUniforms customUniforms, Map<String, String> constantOverrides, AvelGbufferLayout gbuffer, Consumer<String> problemReporter, IntConsumer depthSampled, Runnable allGeometryShadowDepthSampled, boolean writesSwayMotion, AvelShaderDump dump) {
        this.writesSwayMotion = writesSwayMotion;
        this.dump = dump;
        this.executor = executor;
        this.customUniforms = customUniforms;
        this.constantOverrides = Map.copyOf(constantOverrides);
        this.gbuffer = gbuffer;
        this.problemReporter = problemReporter;
        this.depthSampled = depthSampled;
        this.allGeometryShadowDepthSampled = allGeometryShadowDepthSampled;
        this.maxGlslVersion = AvelGpuCapabilities.maxGlslVersion(executor);
        this.minimumGlslVersion = AvelGpuCapabilities.minimumGlslVersion(executor);
        this.hasComputeShaders = AvelGpuCapabilities.hasComputeShaders(executor);
    }

    AvelProgram.Variant compileDraw(AvelProgram program, AvelProgramSource source, AvelVertexLayout layout, boolean isAlphaTested) {
        return beginDraw(program, source, layout, isAlphaTested).finish();
    }

    AvelProgram.Variant compileCompute(AvelProgram program, AvelProgramSource source) {
        return beginCompute(program, source).finish();
    }

    Pending beginDraw(AvelProgram program, AvelProgramSource source, AvelVertexLayout layout, boolean isAlphaTested) {
        String layoutLabel = isAlphaTested ? layout.name() : layout.name() + WITHOUT_ALPHA_TEST_LABEL_SUFFIX;
        String label = program.compileLabel(source, layoutLabel);
        int minimumVersion = Math.max(AvelGlslTransformer.graphicsGlslVersion(this.maxGlslVersion), this.minimumGlslVersion);
        return new Pending(label, transform(program, source, layout, isAlphaTested, minimumVersion, label), transformed -> beginDrawLink(program, source, layout, transformed, label));
    }

    Pending beginCompute(AvelProgram program, AvelProgramSource source) {
        String label = program.compileLabel(source, COMPUTE_LAYOUT_LABEL);
        if (!this.hasComputeShaders) {
            reportComputeSkippedOnce(program);
            return new Pending(label, AvelProgram.Variant.failed());
        }
        int computeGlslVersion = Math.max(MINIMUM_COMPUTE_GLSL_VERSION, this.minimumGlslVersion);
        return new Pending(label, transform(program, source, null, COMPUTE_IS_ALPHA_TESTED, computeGlslVersion, label), transformed -> beginComputeLink(program, transformed, label));
    }

    private void reportComputeSkippedOnce(AvelProgram program) {
        if (this.isComputeSkipReported) return;
        this.isComputeSkipReported = true;
        this.problemReporter.accept("Compute programs are skipped (first: " + program.stem() + "): this GPU has no compute shaders");
    }

    private CompletableFuture<AvelTransformedProgram> transform(AvelProgram program, AvelProgramSource source, AvelVertexLayout layout, boolean isAlphaTested, int minimumVersion, String label) {
        AvelTransformContext context = new AvelTransformContext(program.kind(), layout, source.directives().drawBuffers(), this.customUniforms.declarations(), program.injections(), coreGlslVersion(source, minimumVersion), this.maxGlslVersion, this.constantOverrides, this.gbuffer, isAlphaTested, writesSwayMotion(program.kind(), layout), AvelGpuCapabilities.reducesTrigonometry(this.executor));
        return CompletableFuture.supplyAsync(() -> transform(source, context, label), Util.backgroundExecutor());
    }

    private AvelTransformedProgram transform(AvelProgramSource source, AvelTransformContext context, String label) {
        AvelTransformedProgram transformed = AvelGlslTransformer.transform(source, context);
        for (String warning : transformed.warnings()) Avel.LOGGER.debug("{}: {}", label, warning);
        if (!transformed.errors().isEmpty()) throw new IllegalStateException(String.join("; ", transformed.errors()));
        if (this.dump != null) this.dump.write(label, transformed.stages());
        return transformed;
    }

    private Link beginDrawLink(AvelProgram program, AvelProgramSource source, AvelVertexLayout layout, AvelTransformedProgram transformed, String label) {
        String vertexSource = transformed.stages().get(AvelShaderStage.VERTEX);
        String fragmentSource = transformed.stages().get(AvelShaderStage.FRAGMENT);
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vsh", vertexSource), ChaosGpuShaderSource.raw(label + " fsh", fragmentSource));
        addIntermediateStages(descriptor, transformed, label);
        bindVertexAttributes(descriptor, layout);
        int highestOutputLocation = bindFragmentOutputs(descriptor, transformed);
        int[] drawBuffers = drawBuffers(source.directives().drawBuffers(), highestOutputLocation);
        if (transformed.writesSwayMotion()) descriptor.fragmentOutput(SWAY_MOTION_OUTPUT, drawBuffers.length);
        return new Link(this.executor.beginPipeline(descriptor), pipeline -> new AvelProgram.Variant(pipeline, vertexSource, fragmentSource, drawBuffers, samplerUniforms(program, pipeline, transformed), transformed.usesCustomBlock(), transformed.writesSwayMotion(), layout.callerTextureUnits()));
    }

    private Link beginComputeLink(AvelProgram program, AvelTransformedProgram transformed, String label) {
        String computeSource = transformed.stages().get(AvelShaderStage.COMPUTE);
        ChaosGpuShaderSource shaderSource = ChaosGpuShaderSource.raw(label + " csh", computeSource);
        ChaosGpuPendingPipeline pipeline = this.executor.beginPipeline(ChaosGpuPipelineDescriptor.compute(label, shaderSource));
        return new Link(pipeline, linked -> AvelProgram.Variant.compute(linked, samplerUniforms(program, linked, transformed), transformed.usesCustomBlock()));
    }

    private void addIntermediateStages(ChaosGpuPipelineDescriptor descriptor, AvelTransformedProgram transformed, String label) {
        String controlSource = transformed.stages().get(AvelShaderStage.TESS_CONTROL);
        String evaluationSource = transformed.stages().get(AvelShaderStage.TESS_EVALUATION);
        if (evaluationSource != null) {
            if (!this.executor.supports(ChaosGpuFeature.TESSELLATION)) {
                throw new IllegalStateException("this GPU backend does not support tessellation stages");
            }
            descriptor.tessellation(controlSource == null ? null : ChaosGpuShaderSource.raw(label + " tcs", controlSource), ChaosGpuShaderSource.raw(label + " tes", evaluationSource));
        }
        String geometrySource = transformed.stages().get(AvelShaderStage.GEOMETRY);
        if (geometrySource != null) descriptor.geometry(ChaosGpuShaderSource.raw(label + " gsh", geometrySource));
    }

    private static void bindVertexAttributes(ChaosGpuPipelineDescriptor descriptor, AvelVertexLayout layout) {
        List<String> attributes = layout.attributes();
        for (int location = 0; location < attributes.size(); location++) {
            descriptor.attribute(attributes.get(location), location);
        }
    }

    private boolean writesSwayMotion(AvelProgramKind kind, AvelVertexLayout layout) {
        if (!this.writesSwayMotion || layout == null || AvelVertexLayouts.isAddon(layout)) return false;
        return isTerrain(kind) || layout == AvelVertexLayouts.chaosEngine() || layout == AvelVertexLayouts.vanillaEntity();
    }

    private static boolean isTerrain(AvelProgramKind kind) {
        for (AvelProgramKind current = kind; current != null; current = current.fallback()) {
            if (current == AvelProgramKind.GBUFFERS_TERRAIN) return true;
        }
        return false;
    }

    private static int bindFragmentOutputs(ChaosGpuPipelineDescriptor descriptor, AvelTransformedProgram transformed) {
        int highestLocation = -1;
        for (Map.Entry<String, Integer> output : transformed.outputs().entrySet()) {
            descriptor.fragmentOutput(output.getKey(), output.getValue());
            highestLocation = Math.max(highestLocation, output.getValue());
        }
        return highestLocation;
    }

    private static int[] drawBuffers(int[] declaredDrawBuffers, int highestOutputLocation) {
        if (declaredDrawBuffers != null && declaredDrawBuffers.length > 0) return declaredDrawBuffers;
        int[] outputLocationBuffers = new int[Math.max(1, highestOutputLocation + 1)];
        for (int location = 0; location < outputLocationBuffers.length; location++) {
            outputLocationBuffers[location] = location;
        }
        return outputLocationBuffers;
    }

    private List<AvelProgram.SamplerUniform> samplerUniforms(AvelProgram program, ChaosGpuPipeline pipeline, AvelTransformedProgram transformed) {
        List<AvelProgram.SamplerUniform> samplers = new ArrayList<>(transformed.samplerTypes().size());
        for (Map.Entry<String, String> declared : transformed.samplerTypes().entrySet()) {
            String sampler = declared.getKey();
            int location = pipeline.uniform(sampler);
            int binding = transformed.bindings().getOrDefault(sampler, AvelProgram.SamplerUniform.NO_BINDING);
            samplers.add(new AvelProgram.SamplerUniform(sampler, declared.getValue(), location, binding));
            if (location >= 0 && sampler.equals("depthtex1")) {
                this.depthSampled.accept(1);
            } else if (location >= 0 && sampler.equals("depthtex2")) {
                this.depthSampled.accept(2);
            } else if (location >= 0 && AvelSamplerResolver.samplesAllGeometryShadowDepth(sampler, transformed.samplerTypes().containsKey("watershadow"))) {
                this.allGeometryShadowDepthSampled.run();
            }
        }
        reportUnknownUniforms(program, pipeline, transformed);
        return List.copyOf(samplers);
    }

    private void reportUnknownUniforms(AvelProgram program, ChaosGpuPipeline pipeline, AvelTransformedProgram transformed) {
        for (String uniform : transformed.unknownUniforms()) {
            boolean isReadByProgram = pipeline.uniform(uniform) >= 0;
            if (isReadByProgram && this.reportedUnknownUniforms.add(uniform)) {
                Avel.LOGGER.info("Uniform {} (first read by {}) is not provided; it reads as 0", uniform, program.stem());
            }
        }
    }

    private record Link(ChaosGpuPendingPipeline pipeline, Function<ChaosGpuPipeline, AvelProgram.Variant> variant) {
    }

    final class Pending {
        private final String label;
        private final CompletableFuture<AvelTransformedProgram> transform;
        private final Function<AvelTransformedProgram, Link> linker;
        private Link link;
        private AvelProgram.Variant failed;

        private Pending(String label, CompletableFuture<AvelTransformedProgram> transform, Function<AvelTransformedProgram, Link> linker) {
            this.label = label;
            this.transform = transform;
            this.linker = linker;
        }

        private Pending(String label, AvelProgram.Variant failed) {
            this.label = label;
            this.transform = null;
            this.linker = null;
            this.failed = failed;
        }

        boolean isReady() {
            if (this.failed == null && this.link == null) {
                if (!this.transform.isDone()) return false;
                startLink();
            }
            return this.failed != null || this.link.pipeline().isReady();
        }

        AvelProgram.Variant finish() {
            if (this.failed == null && this.link == null) startLink();
            if (this.failed != null) return this.failed;
            ChaosGpuPipeline linked;
            try {
                linked = this.link.pipeline().finish();
            } catch (RuntimeException exception) {
                return reportFailure(this.label, exception, compiledStages());
            }
            try {
                return this.link.variant().apply(linked);
            } catch (RuntimeException exception) {
                linked.close();
                return reportFailure(this.label, exception, compiledStages());
            }
        }

        void cancel() {
            if (this.link != null) this.link.pipeline().cancel();
            else if (this.transform != null) this.transform.cancel(false);
        }

        private void startLink() {
            try {
                this.link = this.linker.apply(this.transform.join());
            } catch (CompletionException exception) {
                this.failed = reportFailure(this.label, exception.getCause() instanceof RuntimeException cause ? cause : exception, Map.of());
            } catch (RuntimeException exception) {
                this.failed = reportFailure(this.label, exception, compiledStages());
            }
        }

        private Map<AvelShaderStage, String> compiledStages() {
            boolean isTransformed = this.transform.isDone() && !this.transform.isCompletedExceptionally();
            return isTransformed ? this.transform.join().stages() : Map.of();
        }
    }

    private AvelProgram.Variant reportFailure(String label, RuntimeException exception, Map<AvelShaderStage, String> stages) {
        Avel.LOGGER.error("Cannot build {}", label, exception);
        String message = firstLine(exception);
        String location = null;
        for (Map.Entry<AvelShaderStage, String> stage : stages.entrySet()) {
            if (location == null && message.contains(label + " " + stage.getKey().extension())) {
                location = AvslSourceLines.locate(message, stage.getValue());
            }
        }
        this.problemReporter.accept(label + ": " + (location == null ? "" : location + ": ") + message);
        return AvelProgram.Variant.failed();
    }

    private static String coreGlslVersion(AvelProgramSource source, int minimumVersion) {
        int version = minimumVersion;
        for (String stageSource : source.stages().values()) {
            Matcher matcher = VERSION_DIRECTIVE.matcher(stageSource);
            if (matcher.find()) version = Math.max(version, Integer.parseInt(matcher.group(1)));
        }
        return version + " core";
    }

    private static String firstLine(Throwable throwable) {
        String message = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline) + TRUNCATION_MARK;
    }
}
