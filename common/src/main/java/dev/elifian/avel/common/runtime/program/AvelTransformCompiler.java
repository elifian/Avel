package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.glsl.transform.AvelTransformContext;
import dev.elifian.avel.common.glsl.transform.AvelTransformedProgram;
import dev.elifian.avel.common.graph.AvelGraphValidator;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.pack.AvelShaderDump;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipelineDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuResourceBinding;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuShaderSource;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

/**
 * Builds pipelines of classic GLSL programs: the transformer runs on the background executor, the driver links through
 * {@code beginPipeline}. The text handed to the driver is the transformer's output byte for byte.
 */
public final class AvelTransformCompiler {
    public static final String COMPUTE_LAYOUT_LABEL = "avel:compute";
    public static final String SWAY_MOTION_OUTPUT = "avel_swayMotion";
    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("#version\\s+(\\d+)");
    private static final int MINIMUM_COMPUTE_GLSL_VERSION = 430;
    private static final String WITHOUT_ALPHA_TEST_LABEL_SUFFIX = " without alpha test";
    private static final boolean COMPUTE_IS_ALPHA_TESTED = false;
    private static final int[] NO_DRAW_BUFFERS = {};

    private final ChaosGpuExecutor executor;
    private final Executor background;
    private final Map<String, String> customUniforms;
    private final Map<String, String> constantOverrides;
    private final AvelGbufferLayout gbuffer;
    private final int maxGlslVersion;
    private final int minimumGlslVersion;
    private final boolean hasComputeShaders;
    private final boolean writesSwayMotion;
    private final @Nullable AvelShaderDump dump;
    private final Set<String> reportedUnknownUniforms = new HashSet<>();

    /**
     * @param background runs the transformer; {@code Util.backgroundExecutor()} in the game
     * @param customUniforms declarations of the pack's custom uniforms, {@code AvelCustomUniforms.declarations()}
     */
    public AvelTransformCompiler(ChaosGpuExecutor executor, Executor background, Map<String, String> customUniforms, Map<String, String> constantOverrides, AvelGbufferLayout gbuffer, boolean writesSwayMotion, @Nullable AvelShaderDump dump) {
        this.executor = executor;
        this.background = background;
        this.customUniforms = customUniforms;
        this.constantOverrides = Map.copyOf(constantOverrides);
        this.gbuffer = gbuffer;
        this.writesSwayMotion = writesSwayMotion;
        this.dump = dump;
        this.maxGlslVersion = AvelGpuCapabilities.maxGlslVersion(executor);
        this.minimumGlslVersion = AvelGpuCapabilities.minimumGlslVersion(executor);
        this.hasComputeShaders = AvelGpuCapabilities.hasComputeShaders(executor);
    }

    @Nullable AvelShaderDump dump() {
        return this.dump;
    }

    public boolean hasComputeShaders() {
        return this.hasComputeShaders;
    }

    /**
     * Label the driver log and problem list name the program by.
     *
     * @param sourcesBySet sources of the program by element-variant set; {@code compiled} is one of them
     */
    public static String label(AvelProgramSource base, AvelProgramSource[] sourcesBySet, AvelProgramSource compiled, String layoutLabel) {
        String label = "avel " + base.dimension().path(base.name()) + " [" + layoutLabel + "]";
        if (compiled == base) return label;
        return label + " [element variant " + Arrays.asList(sourcesBySet).indexOf(compiled) + "]";
    }

    public static String layoutLabel(AvelVertexLayout layout, boolean isAlphaTested) {
        return isAlphaTested ? layout.name() : layout.name() + WITHOUT_ALPHA_TEST_LABEL_SUFFIX;
    }

    /**
     * @param base the program's own source, whose kind and name the transformer sees
     * @param compiled the source of the element-variant set being built, {@code base} without sets
     */
    public <T> AvelPipelineCompile<AvelTransformedProgram, T> beginDraw(AvelProgramSource base, AvelProgramSource compiled, String label, AvelVertexLayout layout, List<AvelShaderInjection> injections, boolean isAlphaTested, Function<Output, T> variant) {
        AvelTransformContext context = this.context(base.id().kind(), compiled, layout, injections, isAlphaTested, this.graphicsGlslVersion());
        CompletableFuture<AvelTransformedProgram> text = CompletableFuture.supplyAsync(() -> this.transform(compiled, context, label), this.background);
        return new AvelPipelineCompile<>(label, text, new Linker<>(transformed -> this.beginDrawLink(base.name(), compiled, layout, transformed, label, variant)));
    }

    public <T> AvelPipelineCompile<AvelTransformedProgram, T> beginCompute(AvelProgramSource base, AvelProgramSource compiled, String label, List<AvelShaderInjection> injections, Function<Output, T> variant) {
        if (!this.hasComputeShaders) return AvelPipelineCompile.failed(label, "this GPU has no compute shaders");
        AvelTransformContext context = this.context(base.id().kind(), compiled, null, injections, COMPUTE_IS_ALPHA_TESTED, this.computeGlslVersion());
        CompletableFuture<AvelTransformedProgram> text = CompletableFuture.supplyAsync(() -> this.transform(compiled, context, label), this.background);
        return new AvelPipelineCompile<>(label, text, new Linker<>(transformed -> this.beginComputeLink(base.name(), transformed, label, variant)));
    }

    /**
     * Transforms on the background executor with the context {@link #beginDraw} or {@link #beginCompute} gives the
     * program, alpha tested and without injections; the future fails with {@link IllegalStateException} when the
     * transformer reports errors.
     *
     * @param layout vertex layout of a draw; null for compute
     */
    CompletableFuture<AvelTransformedProgram> transformLater(AvelProgramSource source, @Nullable AvelVertexLayout layout) {
        boolean isCompute = layout == null;
        int minimumVersion = isCompute ? this.computeGlslVersion() : this.graphicsGlslVersion();
        AvelTransformContext context = this.context(source.id().kind(), source, layout, List.of(), !isCompute, minimumVersion);
        return CompletableFuture.supplyAsync(() -> this.transform(source, context, source.name()), this.background);
    }

    /**
     * Color buffer of each fragment output location: the declared draw buffers, else one per location up to the
     * highest the transformer assigned, at least one.
     */
    static int[] drawBuffers(int[] declaredDrawBuffers, int highestOutputLocation) {
        if (declaredDrawBuffers != null && declaredDrawBuffers.length > 0) return declaredDrawBuffers;
        int[] outputLocationBuffers = new int[Math.max(1, highestOutputLocation + 1)];
        for (int location = 0; location < outputLocationBuffers.length; location++) outputLocationBuffers[location] = location;
        return outputLocationBuffers;
    }

    private int graphicsGlslVersion() {
        return Math.max(AvelGlslTransformer.graphicsGlslVersion(this.maxGlslVersion), this.minimumGlslVersion);
    }

    private int computeGlslVersion() {
        return Math.max(MINIMUM_COMPUTE_GLSL_VERSION, this.minimumGlslVersion);
    }

    private AvelTransformContext context(AvelProgramKind kind, AvelProgramSource source, @Nullable AvelVertexLayout layout, List<AvelShaderInjection> injections, boolean isAlphaTested, int minimumVersion) {
        return new AvelTransformContext(kind, layout, source.directives().drawBuffers(), this.customUniforms, injections, coreGlslVersion(source, minimumVersion), this.maxGlslVersion, this.constantOverrides, this.gbuffer, isAlphaTested, this.writesSwayMotion(kind, layout, source.directives().drawBuffers()), AvelGpuCapabilities.reducesTrigonometry(this.executor));
    }

    private AvelTransformedProgram transform(AvelProgramSource source, AvelTransformContext context, String label) {
        AvelTransformedProgram transformed = AvelGlslTransformer.transform(source, context);
        for (String warning : transformed.warnings()) Avel.LOGGER.debug("{}: {}", label, warning);
        if (!transformed.errors().isEmpty()) throw new IllegalStateException(String.join("; ", transformed.errors()));
        if (this.dump != null) transformed.stages().forEach((stage, text) -> this.dump.write(label, stage.extension(), text));
        return transformed;
    }

    private <T> AvelPipelineCompile.Link<T> beginDrawLink(String stem, AvelProgramSource source, AvelVertexLayout layout, AvelTransformedProgram transformed, String label, Function<Output, T> variant) {
        String vertexSource = transformed.stages().get(AvelShaderStage.VERTEX);
        String fragmentSource = transformed.stages().get(AvelShaderStage.FRAGMENT);
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.draw(label, ChaosGpuShaderSource.raw(label + " vsh", vertexSource), ChaosGpuShaderSource.raw(label + " fsh", fragmentSource));
        this.addIntermediateStages(descriptor, transformed, label);
        bindUniformBlocks(descriptor, transformed);
        bindVertexAttributes(descriptor, layout);
        int highestOutputLocation = bindFragmentOutputs(descriptor, transformed);
        int[] drawBuffers = drawBuffers(source.directives().drawBuffers(), highestOutputLocation);
        if (transformed.writesSwayMotion()) descriptor.fragmentOutput(SWAY_MOTION_OUTPUT, drawBuffers.length);
        return new AvelPipelineCompile.Link<>(this.executor.beginPipeline(descriptor), pipeline -> this.output(stem, pipeline, transformed, drawBuffers, variant));
    }

    private <T> AvelPipelineCompile.Link<T> beginComputeLink(String stem, AvelTransformedProgram transformed, String label, Function<Output, T> variant) {
        ChaosGpuShaderSource shaderSource = ChaosGpuShaderSource.raw(label + " csh", transformed.stages().get(AvelShaderStage.COMPUTE));
        ChaosGpuPipelineDescriptor descriptor = ChaosGpuPipelineDescriptor.compute(label, shaderSource);
        bindUniformBlocks(descriptor, transformed);
        return new AvelPipelineCompile.Link<>(this.executor.beginPipeline(descriptor), pipeline -> this.output(stem, pipeline, transformed, NO_DRAW_BUFFERS, variant));
    }

    private <T> T output(String stem, ChaosGpuPipeline pipeline, AvelTransformedProgram transformed, int[] drawBuffers, Function<Output, T> variant) {
        T made = variant.apply(new Output(pipeline, transformed, drawBuffers));
        this.reportUnknownUniforms(stem, pipeline, transformed);
        return made;
    }

    private void addIntermediateStages(ChaosGpuPipelineDescriptor descriptor, AvelTransformedProgram transformed, String label) {
        String controlSource = transformed.stages().get(AvelShaderStage.TESS_CONTROL);
        String evaluationSource = transformed.stages().get(AvelShaderStage.TESS_EVALUATION);
        if (evaluationSource != null) {
            if (!this.executor.supports(ChaosGpuFeature.TESSELLATION)) throw new IllegalStateException("this GPU backend does not support tessellation stages");
            descriptor.tessellation(controlSource == null ? null : ChaosGpuShaderSource.raw(label + " tcs", controlSource), ChaosGpuShaderSource.raw(label + " tes", evaluationSource));
        }
        String geometrySource = transformed.stages().get(AvelShaderStage.GEOMETRY);
        if (geometrySource != null) descriptor.geometry(ChaosGpuShaderSource.raw(label + " gsh", geometrySource));
    }

    /** GLSL below 420 declares no block bindings, so the backend sets them by name. */
    private static void bindUniformBlocks(ChaosGpuPipelineDescriptor descriptor, AvelTransformedProgram transformed) {
        if (transformed.usesFrameBlock()) descriptor.resourceBinding(AvelFrameLayout.BLOCK_NAME, ChaosGpuResourceBinding.Kind.UNIFORM_BLOCK, AvelFrameLayout.BINDING);
        if (transformed.usesCustomBlock()) descriptor.resourceBinding(AvelFrameLayout.CUSTOM_BLOCK_NAME, ChaosGpuResourceBinding.Kind.UNIFORM_BLOCK, AvelGlslTransformer.CUSTOM_BLOCK_BINDING);
    }

    private static void bindVertexAttributes(ChaosGpuPipelineDescriptor descriptor, AvelVertexLayout layout) {
        List<String> attributes = layout.attributes();
        for (int location = 0; location < attributes.size(); location++) descriptor.attribute(attributes.get(location), location);
    }

    private boolean writesSwayMotion(AvelProgramKind kind, @Nullable AvelVertexLayout layout, int @Nullable [] drawBuffers) {
        if (!this.writesSwayMotion || kind.group() == AvelProgramKind.Group.SHADOW || layout == null || AvelVertexLayouts.isAddon(layout)) return false;
        if (drawBuffers != null && drawBuffers.length >= AvelGraphValidator.MAX_COLOR_ATTACHMENTS) return false;
        return isTerrain(kind) || swaysByLayout(layout);
    }

    /** Whether the pack wants sway motion: the temporal upscaler reads it. */
    boolean writesSwayMotion() {
        return this.writesSwayMotion;
    }

    /**
     * Whether a scene draw of {@code layout} writes sway motion: terrain, moving chaos engine geometry and vanilla entities,
     * the hand among them. A GLSL terrain program writes it for every layout; native draws have no program kind.
     */
    static boolean swaysByLayout(AvelVertexLayout layout) {
        return layout == AvelVertexLayouts.chaosEngine() || layout == AvelVertexLayouts.vanillaEntity() || layout.isSodiumTerrain() || AvelVertexLayouts.isVanillaBlock(layout);
    }

    private static boolean isTerrain(AvelProgramKind kind) {
        for (AvelProgramKind current = kind; current != null; current = current.fallback()) {
            if (current == AvelProgramKind.GBUFFERS_TERRAIN) return true;
        }
        return false;
    }

    private static int bindFragmentOutputs(ChaosGpuPipelineDescriptor descriptor, AvelTransformedProgram transformed) {
        for (Map.Entry<String, Integer> output : transformed.outputs().entrySet()) descriptor.fragmentOutput(output.getKey(), output.getValue());
        return highestOutputLocation(transformed);
    }

    static int highestOutputLocation(AvelTransformedProgram transformed) {
        int highestLocation = -1;
        for (int location : transformed.outputs().values()) highestLocation = Math.max(highestLocation, location);
        return highestLocation;
    }

    private void reportUnknownUniforms(String stem, ChaosGpuPipeline pipeline, AvelTransformedProgram transformed) {
        for (String uniform : transformed.unknownUniforms()) {
            boolean isReadByProgram = pipeline.uniform(uniform) >= 0;
            if (isReadByProgram && this.reportedUnknownUniforms.add(uniform)) Avel.LOGGER.info("Uniform {} (first read by {}) is not provided; it reads as 0", uniform, stem);
        }
    }

    private static String coreGlslVersion(AvelProgramSource source, int minimumVersion) {
        int version = minimumVersion;
        for (String stageSource : source.stages().values()) {
            Matcher matcher = VERSION_DIRECTIVE.matcher(stageSource);
            if (matcher.find()) version = Math.max(version, Integer.parseInt(matcher.group(1)));
        }
        return version + " core";
    }

    /**
     * A linked classic program.
     *
     * @param drawBuffers color buffer of each fragment output location; empty for compute
     */
    public record Output(ChaosGpuPipeline pipeline, AvelTransformedProgram transformed, int[] drawBuffers) {
    }

    private record Linker<T>(Function<AvelTransformedProgram, AvelPipelineCompile.Link<T>> link) implements AvelPipelineCompile.Linker<AvelTransformedProgram, T> {
        @Override
        public AvelPipelineCompile.Link<T> begin(AvelTransformedProgram text) {
            return this.link.apply(text);
        }

        /** Iris programs carry no map back to pack lines beyond the driver's own file and line. */
        @Override
        public String explain(AvelTransformedProgram text, String message) {
            return message;
        }
    }
}
