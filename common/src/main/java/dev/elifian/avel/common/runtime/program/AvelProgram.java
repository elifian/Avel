package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.runtime.draw.AvelGbufferBinding;
import dev.elifian.avel.common.world.terrain.AvelTerrainProgram;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.joml.Matrix4fc;

public final class AvelProgram {
    public static final String COMPUTE_LAYOUT_NAME = "avel:compute";
    private static final int ONLY_SET = 0;

    private final AvelProgramSource source;
    private final String stem;
    private final List<AvelShaderInjection> injections;
    private final DrawDirectives directives;
    private final AvelProgramCompiler compiler;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelElementVariantSelector variantSelector;
    private final AvelProgramSource[] sourcesBySet;
    private final List<Map<String, Variant>> variantsBySet;
    private final List<Map<String, Variant>> variantsWithoutAlphaTestBySet;
    private final List<Map<String, AvelProgramCompiler.Pending>> pendingDrawsBySet;
    private final List<Map<String, AvelProgramCompiler.Pending>> pendingDrawsWithoutAlphaTestBySet;
    private final AvelTerrainProgram terrainDraw = new TerrainDraw(true);
    private final AvelTerrainProgram terrainDrawWithoutAlphaTest = new TerrainDraw(false);

    AvelProgram(AvelProgramSource source, List<AvelShaderInjection> injections, DrawDirectives directives, AvelProgramCompiler compiler, AvelGbufferBinding gbufferBinding, AvelElementVariantSelector variantSelector) {
        this.source = source;
        this.stem = source.name();
        this.injections = injections;
        this.directives = directives;
        this.compiler = compiler;
        this.gbufferBinding = gbufferBinding;
        this.variantSelector = variantSelector;
        this.sourcesBySet = variantSelector.sourcesBySet(source);
        this.variantsBySet = mapsSharedBySameSource(this.sourcesBySet);
        this.variantsWithoutAlphaTestBySet = mapsSharedBySameSource(this.sourcesBySet);
        this.pendingDrawsBySet = mapsSharedBySameSource(this.sourcesBySet);
        this.pendingDrawsWithoutAlphaTestBySet = mapsSharedBySameSource(this.sourcesBySet);
    }

    public AvelProgramSource source() {
        return this.source;
    }

    public AvelProgramKind kind() {
        return this.source.id().kind();
    }

    public String stem() {
        return this.stem;
    }

    public List<AvelShaderInjection> injections() {
        return this.injections;
    }

    public AvelAlphaTest alphaTest() {
        return this.directives.alphaTest();
    }

    public ChaosGpuBlend blend() {
        return this.directives.blend();
    }

    public AvelPassDirectives.Scale viewportScale() {
        return this.directives.viewportScale();
    }

    public AvelTerrainProgram terrainDraw(AvelAlphaTest alphaTest) {
        return alphaTest.canDiscard() ? this.terrainDraw : this.terrainDrawWithoutAlphaTest;
    }

    public Variant drawVariant(AvelVertexLayout layout) {
        return drawVariant(layout, true);
    }

    public Variant drawVariant(AvelVertexLayout layout, boolean isAlphaTested) {
        Map<String, Variant> variants = activeVariants(variantMaps(isAlphaTested));
        Variant variant = variants.get(layout.name());
        if (variant != null) return variant;
        AvelProgramCompiler.Pending pending = activePendingDraws(isAlphaTested).remove(layout.name());
        variant = pending != null ? pending.finish() : this.compiler.compileDraw(this, activeSource(), layout, isAlphaTested);
        variants.put(layout.name(), variant);
        return variant;
    }

    public Variant pollDrawVariant(AvelVertexLayout layout, boolean isAlphaTested) {
        Map<String, Variant> variants = activeVariants(variantMaps(isAlphaTested));
        Variant variant = variants.get(layout.name());
        if (variant != null) return variant;
        Map<String, AvelProgramCompiler.Pending> pendingDraws = activePendingDraws(isAlphaTested);
        AvelProgramCompiler.Pending pending = pendingDraws.get(layout.name());
        if (pending == null) pending = this.compiler.beginDraw(this, activeSource(), layout, isAlphaTested);
        if (!pending.isReady()) {
            pendingDraws.put(layout.name(), pending);
            return null;
        }
        pendingDraws.remove(layout.name());
        variant = pending.finish();
        variants.put(layout.name(), variant);
        return variant;
    }

    public Variant computeVariant() {
        AvelProgramSource setSource = activeSource();
        return activeVariants(this.variantsBySet).computeIfAbsent(COMPUTE_LAYOUT_NAME, name -> this.compiler.compileCompute(this, setSource));
    }

    private Variant drawVariant(String layoutName, boolean isAlphaTested) {
        Variant variant = activeVariants(variantMaps(isAlphaTested)).get(layoutName);
        if (variant != null) return variant;
        AvelVertexLayout layout = AvelVertexLayouts.byName(layoutName);
        if (layout == null) throw new IllegalArgumentException("Unknown vertex layout " + layoutName);
        return drawVariant(layout, isAlphaTested);
    }

    public void collectDrawCompilations(AvelVertexLayout layout, boolean isAlphaTested, List<Supplier<PendingVariant>> compilations) {
        collectCompilations(variantMaps(isAlphaTested), layout.name(), setSource -> this.compiler.beginDraw(this, setSource, layout, isAlphaTested), compilations);
    }

    public void collectComputeCompilations(List<Supplier<PendingVariant>> compilations) {
        collectCompilations(this.variantsBySet, COMPUTE_LAYOUT_NAME, setSource -> this.compiler.beginCompute(this, setSource), compilations);
    }

    String compileLabel(AvelProgramSource compiledSource, String layoutName) {
        String label = "avel " + this.source.dimension().path(this.stem) + " [" + layoutName + "]";
        if (compiledSource == this.source) return label;
        return label + " [element variant " + Arrays.asList(this.sourcesBySet).indexOf(compiledSource) + "]";
    }

    void close() {
        for (Map<String, AvelProgramCompiler.Pending> pendingDraws : distinctMaps(this.pendingDrawsBySet, this.pendingDrawsWithoutAlphaTestBySet)) {
            for (AvelProgramCompiler.Pending pending : pendingDraws.values()) pending.cancel();
            pendingDraws.clear();
        }
        for (Map<String, Variant> variants : distinctMaps(this.variantsBySet, this.variantsWithoutAlphaTestBySet)) {
            for (Variant variant : variants.values()) variant.close();
            variants.clear();
        }
    }

    private List<Map<String, Variant>> variantMaps(boolean isAlphaTested) {
        return isAlphaTested ? this.variantsBySet : this.variantsWithoutAlphaTestBySet;
    }

    private Map<String, Variant> activeVariants(List<Map<String, Variant>> variantsBySet) {
        return variantsBySet.get(activeSet());
    }

    private Map<String, AvelProgramCompiler.Pending> activePendingDraws(boolean isAlphaTested) {
        return (isAlphaTested ? this.pendingDrawsBySet : this.pendingDrawsWithoutAlphaTestBySet).get(activeSet());
    }

    private AvelProgramSource activeSource() {
        return this.sourcesBySet[activeSet()];
    }

    private int activeSet() {
        return this.sourcesBySet.length > 1 ? this.variantSelector.currentSet() : ONLY_SET;
    }

    private void collectCompilations(List<Map<String, Variant>> variantsBySet, String layoutName, Function<AvelProgramSource, AvelProgramCompiler.Pending> begin, List<Supplier<PendingVariant>> compilations) {
        Map<String, Variant> variants = activeVariants(variantsBySet);
        if (!variants.containsKey(layoutName)) {
            AvelProgramSource setSource = activeSource();
            compilations.add(() -> variants.containsKey(layoutName) ? null : new PendingVariant(begin.apply(setSource), variants, layoutName));
        }
    }

    private static <T> Set<Map<String, T>> distinctMaps(List<Map<String, T>> first, List<Map<String, T>> second) {
        Set<Map<String, T>> distinctMaps = Collections.newSetFromMap(new IdentityHashMap<>());
        distinctMaps.addAll(first);
        distinctMaps.addAll(second);
        return distinctMaps;
    }

    private static <T> List<Map<String, T>> mapsSharedBySameSource(AvelProgramSource[] sourcesBySet) {
        Map<AvelProgramSource, Map<String, T>> mapsBySource = new IdentityHashMap<>();
        List<Map<String, T>> mapsBySet = new ArrayList<>(sourcesBySet.length);
        for (AvelProgramSource setSource : sourcesBySet) {
            mapsBySet.add(mapsBySource.computeIfAbsent(setSource, key -> new HashMap<>()));
        }
        return List.copyOf(mapsBySet);
    }

    private final class TerrainDraw implements AvelTerrainProgram {
        private final boolean isAlphaTested;

        private TerrainDraw(boolean isAlphaTested) {
            this.isAlphaTested = isAlphaTested;
        }

        @Override
        public String vertexSource(String layoutName) {
            return drawVariant(layoutName, this.isAlphaTested).vertexSource();
        }

        @Override
        public String fragmentSource(String layoutName) {
            return drawVariant(layoutName, this.isAlphaTested).fragmentSource();
        }

        @Override
        public ChaosGpuPipeline pipeline(String layoutName) {
            return drawVariant(layoutName, this.isAlphaTested).pipeline();
        }

        @Override
        public void bind(ChaosGpuRenderPass pass, String layoutName) {
            AvelProgram.this.gbufferBinding.bindDraw(pass, AvelProgram.this, compiledVariant(layoutName));
        }

        @Override
        public void bind(ChaosGpuRenderPass pass) {
            bind(pass, AvelVertexLayouts.vanillaBlock().name());
        }

        @Override
        public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
            AvelProgram.this.gbufferBinding.writeDrawMatrices(modelView, projection);
        }

        @Override
        public void unbind() {
            AvelProgram.this.gbufferBinding.unbindDraw();
        }

        private Variant compiledVariant(String layoutName) {
            Variant variant = drawVariant(layoutName, this.isAlphaTested);
            if (variant.isFailed()) {
                throw new IllegalStateException("Program " + AvelProgram.this.stem + " failed to compile for " + layoutName);
            }
            return variant;
        }

        //#if MC >= 26.3
        //$$ @Override
        //$$ public void bind(ChaosGpuRenderPass pass, String layoutName, ChaosGpuBlend hostBlend, ChaosGpuRenderState geometryState) {
            //$$ AvelProgram.this.gbufferBinding.bindTerrainDraw(pass, AvelProgram.this, compiledVariant(layoutName), hostBlend, geometryState);
        //$$ }
        //#endif
    }

    record DrawDirectives(AvelAlphaTest alphaTest, ChaosGpuBlend blend, AvelPassDirectives.Scale viewportScale) {
    }

    record SamplerUniform(String name, String type, int location, int binding) {
        static final int NO_BINDING = -1;

        boolean isActive() {
            return this.location >= 0;
        }
    }

    public static final class PendingVariant {
        private final AvelProgramCompiler.Pending pending;
        private final Map<String, Variant> variants;
        private final String layoutName;

        private PendingVariant(AvelProgramCompiler.Pending pending, Map<String, Variant> variants, String layoutName) {
            this.pending = pending;
            this.variants = variants;
            this.layoutName = layoutName;
        }

        public boolean isReady() {
            return this.pending.isReady();
        }

        public void finish() {
            Variant variant = this.pending.finish();
            if (this.variants.putIfAbsent(this.layoutName, variant) != null) variant.close();
        }

        public void cancel() {
            this.pending.cancel();
        }
    }

    public static final class Variant {
        private static final int[] DEFAULT_DRAW_BUFFERS = {0};
        private static final int NO_UNIT_UPLOADED = -1;

        private final ChaosGpuPipeline pipeline;
        private final String vertexSource;
        private final String fragmentSource;
        private final int[] drawBuffers;
        private final List<SamplerUniform> samplerUniforms;
        private final int[] uploadedSamplerUnits;
        private final boolean usesCustomBlock;
        private final boolean writesSwayMotion;
        private final int callerTextureUnits;
        private ChaosGpuRenderState renderState;
        private boolean hasAttachmentBlends;
        private int[] buffersFlippedAfterPass;

        Variant(ChaosGpuPipeline pipeline, String vertexSource, String fragmentSource, int[] drawBuffers, List<SamplerUniform> samplerUniforms, boolean usesCustomBlock, boolean writesSwayMotion, int callerTextureUnits) {
            this.writesSwayMotion = writesSwayMotion;
            this.callerTextureUnits = callerTextureUnits;
            this.pipeline = pipeline;
            this.vertexSource = vertexSource;
            this.fragmentSource = fragmentSource;
            this.drawBuffers = drawBuffers;
            this.samplerUniforms = samplerUniforms;
            this.uploadedSamplerUnits = new int[samplerUniforms.size()];
            Arrays.fill(this.uploadedSamplerUnits, NO_UNIT_UPLOADED);
            this.usesCustomBlock = usesCustomBlock;
        }

        static Variant compute(ChaosGpuPipeline pipeline, List<SamplerUniform> samplerUniforms, boolean usesCustomBlock) {
            return new Variant(pipeline, null, null, DEFAULT_DRAW_BUFFERS, samplerUniforms, usesCustomBlock, false, AvelVertexLayout.NO_CALLER_TEXTURE_UNITS);
        }

        static Variant failed() {
            return new Variant(null, null, null, DEFAULT_DRAW_BUFFERS, List.of(), false, false, AvelVertexLayout.NO_CALLER_TEXTURE_UNITS);
        }

        public boolean isFailed() {
            return this.pipeline == null;
        }

        public ChaosGpuPipeline pipeline() {
            return this.pipeline;
        }

        String vertexSource() {
            return this.vertexSource;
        }

        String fragmentSource() {
            return this.fragmentSource;
        }

        public boolean writesSwayMotion() {
            return this.writesSwayMotion;
        }

        int callerTextureUnits() {
            return this.callerTextureUnits;
        }

        public int[] drawBuffers() {
            return this.drawBuffers;
        }

        List<SamplerUniform> samplerUniforms() {
            return this.samplerUniforms;
        }

        boolean replaceSamplerUnit(int samplerIndex, int unit) {
            if (this.uploadedSamplerUnits[samplerIndex] == unit) return false;
            this.uploadedSamplerUnits[samplerIndex] = unit;
            return true;
        }

        boolean usesCustomBlock() {
            return this.usesCustomBlock;
        }

        public ChaosGpuRenderState renderState() {
            return this.renderState;
        }

        public boolean hasAttachmentBlends() {
            return this.hasAttachmentBlends;
        }

        public void cacheRenderState(ChaosGpuRenderState renderState, boolean hasAttachmentBlends) {
            this.renderState = renderState;
            this.hasAttachmentBlends = hasAttachmentBlends;
        }

        public int[] buffersFlippedAfterPass() {
            return this.buffersFlippedAfterPass;
        }

        public void cacheBuffersFlippedAfterPass(int[] buffers) {
            this.buffersFlippedAfterPass = buffers;
        }

        private void close() {
            if (this.pipeline != null) this.pipeline.close();
        }
    }
}
