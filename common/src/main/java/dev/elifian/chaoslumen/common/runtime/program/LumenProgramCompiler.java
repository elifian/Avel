package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPendingPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.glsl.transform.LumenGlslTransformer;
import dev.elifian.chaoslumen.common.glsl.transform.LumenTransformContext;
import dev.elifian.chaoslumen.common.glsl.transform.LumenTransformedProgram;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.runtime.LumenGpuCapabilities;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderDump;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenCustomUniforms;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LumenProgramCompiler {
    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("#version\\s+(\\d+)");
    private static final int MINIMUM_COMPUTE_GLSL_VERSION = 430;
    private static final String COMPUTE_LAYOUT_LABEL = "lumen:compute";
    private static final String WITHOUT_ALPHA_TEST_LABEL_SUFFIX = " without alpha test";
    private static final String TRUNCATION_MARK = " …";
    private static final boolean COMPUTE_IS_ALPHA_TESTED = false;

    private static final String SWAY_MOTION_OUTPUT = "lumen_swayMotion";
    private final ChaosGpuExecutor executor;
    private final LumenCustomUniforms customUniforms;
    private final Map<String, String> constantOverrides;
    private final LumenGbufferLayout gbuffer;
    private final Consumer<String> problemReporter;
    private final IntConsumer depthSampled;
    private final int maxGlslVersion;
    private final boolean hasComputeShaders;
    private final boolean writesSwayMotion;
    private final LumenShaderDump dump;
    private final Set<String> reportedUnknownUniforms = new HashSet<>();
    private boolean isComputeSkipReported;

    public LumenProgramCompiler(ChaosGpuExecutor executor, LumenCustomUniforms customUniforms,
            Map<String, String> constantOverrides, LumenGbufferLayout gbuffer, Consumer<String> problemReporter,
            IntConsumer depthSampled, boolean writesSwayMotion, LumenShaderDump dump) {
        this.writesSwayMotion = writesSwayMotion;
        this.dump = dump;
        this.executor = executor;
        this.customUniforms = customUniforms;
        this.constantOverrides = Map.copyOf(constantOverrides);
        this.gbuffer = gbuffer;
        this.problemReporter = problemReporter;
        this.depthSampled = depthSampled;
        this.maxGlslVersion = LumenGpuCapabilities.maxGlslVersion(executor);
        this.hasComputeShaders = LumenGpuCapabilities.hasComputeShaders(executor);
    }

    LumenProgram.Variant compileDraw(LumenProgram program, LumenProgramSource source, LumenVertexLayout layout,
            boolean isAlphaTested) {
        return beginDraw(program, source, layout, isAlphaTested).finish();
    }

    LumenProgram.Variant compileCompute(LumenProgram program, LumenProgramSource source) {
        return beginCompute(program, source).finish();
    }

    Pending beginDraw(LumenProgram program, LumenProgramSource source, LumenVertexLayout layout,
            boolean isAlphaTested) {
        String layoutLabel = isAlphaTested ? layout.name() : layout.name() + WITHOUT_ALPHA_TEST_LABEL_SUFFIX;
        String label = program.compileLabel(source, layoutLabel);
        try {
            int minimumVersion = LumenGlslTransformer.graphicsGlslVersion(this.maxGlslVersion);
            LumenTransformedProgram transformed = transform(program, source, layout, isAlphaTested, minimumVersion,
                    label);
            return beginDrawLink(program, source, layout, transformed, label);
        } catch (RuntimeException exception) {
            return new Pending(label, reportFailure(label, exception));
        }
    }

    Pending beginCompute(LumenProgram program, LumenProgramSource source) {
        String label = program.compileLabel(source, COMPUTE_LAYOUT_LABEL);
        if (!this.hasComputeShaders) {
            reportComputeSkippedOnce(program);
            return new Pending(label, LumenProgram.Variant.failed());
        }
        try {
            LumenTransformedProgram transformed = transform(program, source, null, COMPUTE_IS_ALPHA_TESTED,
                    MINIMUM_COMPUTE_GLSL_VERSION, label);
            return beginComputeLink(program, transformed, label);
        } catch (RuntimeException exception) {
            return new Pending(label, reportFailure(label, exception));
        }
    }

    private void reportComputeSkippedOnce(LumenProgram program) {
        if (this.isComputeSkipReported) {
            return;
        }
        this.isComputeSkipReported = true;
        this.problemReporter.accept("Compute programs are skipped (first: " + program.stem()
                + "): this GPU has no compute shaders");
    }

    private LumenTransformedProgram transform(LumenProgram program, LumenProgramSource source,
            LumenVertexLayout layout, boolean isAlphaTested, int minimumVersion, String label) {
        LumenTransformContext context = new LumenTransformContext(program.kind(), layout,
                source.directives().drawBuffers(), this.customUniforms.declarations(),
                program.injections(), coreGlslVersion(source, minimumVersion), this.maxGlslVersion,
                this.constantOverrides, this.gbuffer, isAlphaTested,
                this.writesSwayMotion && layout != null
                        && (isTerrain(program.kind()) || layout == LumenVertexLayouts.chaosEngine()
                                || layout == LumenVertexLayouts.vanillaEntity()));
        LumenTransformedProgram transformed = LumenGlslTransformer.transform(source, context);
        for (String warning : transformed.warnings()) {
            ChaosLumen.LOGGER.debug("{}: {}", label, warning);
        }
        if (!transformed.errors().isEmpty()) {
            throw new IllegalStateException(String.join("; ", transformed.errors()));
        }
        if (this.dump != null) {
            this.dump.write(label, transformed.stages());
        }
        return transformed;
    }

    private Pending beginDrawLink(LumenProgram program, LumenProgramSource source, LumenVertexLayout layout,
            LumenTransformedProgram transformed, String label) {
        String vertexSource = transformed.stages().get(LumenShaderStage.VERTEX);
        String fragmentSource = transformed.stages().get(LumenShaderStage.FRAGMENT);
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label,
                ChaosGpuShaderSource.raw(label + " vsh", vertexSource),
                ChaosGpuShaderSource.raw(label + " fsh", fragmentSource));
        addIntermediateStages(descriptor, transformed, label);
        bindVertexAttributes(descriptor, layout);
        int highestOutputLocation = bindFragmentOutputs(descriptor, transformed);
        int[] drawBuffers = drawBuffers(source.directives().drawBuffers(), highestOutputLocation);
        if (transformed.writesSwayMotion()) {
            descriptor.fragmentOutput(SWAY_MOTION_OUTPUT, drawBuffers.length);
        }
        return new Pending(label, this.executor.beginPipeline(descriptor),
                pipeline -> new LumenProgram.Variant(pipeline, vertexSource, fragmentSource, drawBuffers,
                        samplerUniforms(program, pipeline, transformed), transformed.usesCustomBlock(),
                        transformed.writesSwayMotion()));
    }

    private Pending beginComputeLink(LumenProgram program, LumenTransformedProgram transformed, String label) {
        String computeSource = transformed.stages().get(LumenShaderStage.COMPUTE);
        ChaosGpuPendingPipeline pipeline = this.executor.beginPipeline(ChaosGpuPipelineDescriptor.compute(label,
                ChaosGpuShaderSource.raw(label + " csh", computeSource)));
        return new Pending(label, pipeline, linked -> LumenProgram.Variant.compute(linked,
                samplerUniforms(program, linked, transformed), transformed.usesCustomBlock()));
    }

    private void addIntermediateStages(ChaosGpuPipelineDescriptor descriptor, LumenTransformedProgram transformed,
            String label) {
        String controlSource = transformed.stages().get(LumenShaderStage.TESS_CONTROL);
        String evaluationSource = transformed.stages().get(LumenShaderStage.TESS_EVALUATION);
        if (evaluationSource != null) {
            if (!this.executor.supports(ChaosGpuFeature.TESSELLATION)) {
                throw new IllegalStateException("tessellation stages need OpenGL 4.0");
            }
            descriptor.tessellation(controlSource == null ? null
                    : ChaosGpuShaderSource.raw(label + " tcs", controlSource),
                    ChaosGpuShaderSource.raw(label + " tes", evaluationSource));
        }
        String geometrySource = transformed.stages().get(LumenShaderStage.GEOMETRY);
        if (geometrySource != null) {
            descriptor.geometry(ChaosGpuShaderSource.raw(label + " gsh", geometrySource));
        }
    }

    private static void bindVertexAttributes(ChaosGpuPipelineDescriptor descriptor, LumenVertexLayout layout) {
        List<String> attributes = layout.attributes();
        for (int location = 0; location < attributes.size(); location++) {
            descriptor.attribute(attributes.get(location), location);
        }
    }

    private static boolean isTerrain(LumenProgramKind kind) {
        for (LumenProgramKind current = kind; current != null; current = current.fallback()) {
            if (current == LumenProgramKind.GBUFFERS_TERRAIN) {
                return true;
            }
        }
        return false;
    }

    private static int bindFragmentOutputs(ChaosGpuPipelineDescriptor descriptor,
            LumenTransformedProgram transformed) {
        int highestLocation = -1;
        for (Map.Entry<String, Integer> output : transformed.outputs().entrySet()) {
            descriptor.fragmentOutput(output.getKey(), output.getValue());
            highestLocation = Math.max(highestLocation, output.getValue());
        }
        return highestLocation;
    }

    private static int[] drawBuffers(int[] declaredDrawBuffers, int highestOutputLocation) {
        if (declaredDrawBuffers != null && declaredDrawBuffers.length > 0) {
            return declaredDrawBuffers;
        }
        int[] outputLocationBuffers = new int[Math.max(1, highestOutputLocation + 1)];
        for (int location = 0; location < outputLocationBuffers.length; location++) {
            outputLocationBuffers[location] = location;
        }
        return outputLocationBuffers;
    }

    private List<LumenProgram.SamplerUniform> samplerUniforms(LumenProgram program, ChaosGpuPipeline pipeline,
            LumenTransformedProgram transformed) {
        List<LumenProgram.SamplerUniform> samplers = new ArrayList<>(transformed.samplerTypes().size());
        for (Map.Entry<String, String> declared : transformed.samplerTypes().entrySet()) {
            String sampler = declared.getKey();
            int location = pipeline.uniform(sampler);
            samplers.add(new LumenProgram.SamplerUniform(sampler, declared.getValue(), location,
                    transformed.bindings().getOrDefault(sampler, LumenProgram.SamplerUniform.NO_BINDING)));
            if (location >= 0 && sampler.equals("depthtex1")) {
                this.depthSampled.accept(1);
            } else if (location >= 0 && sampler.equals("depthtex2")) {
                this.depthSampled.accept(2);
            }
        }
        reportUnknownUniforms(program, pipeline, transformed);
        return List.copyOf(samplers);
    }

    private void reportUnknownUniforms(LumenProgram program, ChaosGpuPipeline pipeline,
            LumenTransformedProgram transformed) {
        for (String uniform : transformed.unknownUniforms()) {
            boolean isReadByProgram = pipeline.uniform(uniform) >= 0;
            if (isReadByProgram && this.reportedUnknownUniforms.add(uniform)) {
                ChaosLumen.LOGGER.info("Uniform {} (first read by {}) is not provided; it reads as 0",
                        uniform, program.stem());
            }
        }
    }

    final class Pending {
        private final String label;
        private final ChaosGpuPendingPipeline pipeline;
        private final Function<ChaosGpuPipeline, LumenProgram.Variant> variant;
        private final LumenProgram.Variant failed;

        private Pending(String label, ChaosGpuPendingPipeline pipeline,
                Function<ChaosGpuPipeline, LumenProgram.Variant> variant) {
            this.label = label;
            this.pipeline = pipeline;
            this.variant = variant;
            this.failed = null;
        }

        private Pending(String label, LumenProgram.Variant failed) {
            this.label = label;
            this.pipeline = null;
            this.variant = null;
            this.failed = failed;
        }

        boolean isReady() {
            return this.pipeline == null || this.pipeline.isReady();
        }

        LumenProgram.Variant finish() {
            if (this.pipeline == null) {
                return this.failed;
            }
            ChaosGpuPipeline linked;
            try {
                linked = this.pipeline.finish();
            } catch (RuntimeException exception) {
                return reportFailure(this.label, exception);
            }
            try {
                return this.variant.apply(linked);
            } catch (RuntimeException exception) {
                linked.close();
                return reportFailure(this.label, exception);
            }
        }
    }

    private LumenProgram.Variant reportFailure(String label, RuntimeException exception) {
        ChaosLumen.LOGGER.error("Cannot build {}", label, exception);
        this.problemReporter.accept(label + ": " + firstLine(exception));
        return LumenProgram.Variant.failed();
    }

    private static String coreGlslVersion(LumenProgramSource source, int minimumVersion) {
        int version = minimumVersion;
        for (String stageSource : source.stages().values()) {
            Matcher matcher = VERSION_DIRECTIVE.matcher(stageSource);
            if (matcher.find()) {
                version = Math.max(version, Integer.parseInt(matcher.group(1)));
            }
        }
        return version + " core";
    }

    private static String firstLine(Throwable throwable) {
        String message = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline) + TRUNCATION_MARK;
    }
}
