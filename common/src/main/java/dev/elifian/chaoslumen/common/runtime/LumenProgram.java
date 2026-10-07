package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.LumenPassDirectives;
import dev.elifian.chaoslumen.common.world.terrain.LumenTerrainProgram;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.joml.Matrix4fc;

final class LumenProgram {
    static final String COMPUTE_LAYOUT_NAME = "lumen:compute";
    private static final int ONLY_SET = 0;

    private final LumenProgramSource source;
    private final String stem;
    private final List<LumenShaderInjection> injections;
    private final DrawDirectives directives;
    private final LumenProgramCompiler compiler;
    private final LumenGbufferBinding gbufferBinding;
    private final LumenElementVariantSelector variantSelector;
    private final LumenProgramSource[] sourcesBySet;
    private final List<Map<String, Variant>> variantsBySet;
    private final List<Map<String, Variant>> variantsWithoutAlphaTestBySet;
    private final LumenTerrainProgram terrainDraw = new TerrainDraw(true);
    private final LumenTerrainProgram terrainDrawWithoutAlphaTest = new TerrainDraw(false);

    LumenProgram(LumenProgramSource source, List<LumenShaderInjection> injections, DrawDirectives directives,
            LumenProgramCompiler compiler, LumenGbufferBinding gbufferBinding,
            LumenElementVariantSelector variantSelector) {
        this.source = source;
        this.stem = source.id().fileStem();
        this.injections = injections;
        this.directives = directives;
        this.compiler = compiler;
        this.gbufferBinding = gbufferBinding;
        this.variantSelector = variantSelector;
        this.sourcesBySet = variantSelector.sourcesBySet(source);
        this.variantsBySet = variantMapsSharedBySameSource(this.sourcesBySet);
        this.variantsWithoutAlphaTestBySet = variantMapsSharedBySameSource(this.sourcesBySet);
    }

    LumenProgramSource source() {
        return this.source;
    }

    LumenProgramKind kind() {
        return this.source.id().kind();
    }

    String stem() {
        return this.stem;
    }

    List<LumenShaderInjection> injections() {
        return this.injections;
    }

    LumenAlphaTest alphaTest() {
        return this.directives.alphaTest();
    }

    ChaosGpuBlend blend() {
        return this.directives.blend();
    }

    LumenPassDirectives.Scale viewportScale() {
        return this.directives.viewportScale();
    }

    LumenTerrainProgram terrainDraw(LumenAlphaTest alphaTest) {
        return alphaTest.canDiscard() ? this.terrainDraw : this.terrainDrawWithoutAlphaTest;
    }

    Variant drawVariant(LumenVertexLayout layout) {
        return drawVariant(layout, true);
    }

    Variant drawVariant(LumenVertexLayout layout, boolean isAlphaTested) {
        List<Map<String, Variant>> variantsBySet = variantMaps(isAlphaTested);
        Variant variant = activeVariants(variantsBySet).get(layout.name());
        if (variant == null) {
            compileForEverySet(variantsBySet, layout.name(),
                    setSource -> this.compiler.compileDraw(this, setSource, layout, isAlphaTested));
            variant = activeVariants(variantsBySet).get(layout.name());
        }
        return variant;
    }

    Variant computeVariant() {
        Variant variant = activeVariants(this.variantsBySet).get(COMPUTE_LAYOUT_NAME);
        if (variant == null) {
            compileForEverySet(this.variantsBySet, COMPUTE_LAYOUT_NAME,
                    setSource -> this.compiler.compileCompute(this, setSource));
            variant = activeVariants(this.variantsBySet).get(COMPUTE_LAYOUT_NAME);
        }
        return variant;
    }

    private Variant drawVariant(String layoutName, boolean isAlphaTested) {
        Variant variant = activeVariants(variantMaps(isAlphaTested)).get(layoutName);
        if (variant != null) {
            return variant;
        }
        LumenVertexLayout layout = LumenVertexLayouts.byName(layoutName);
        if (layout == null) {
            throw new IllegalArgumentException("Unknown vertex layout " + layoutName);
        }
        return drawVariant(layout, isAlphaTested);
    }

    void collectDrawCompilations(LumenVertexLayout layout, boolean isAlphaTested, List<Runnable> compilations) {
        collectCompilations(variantMaps(isAlphaTested), layout.name(),
                setSource -> this.compiler.compileDraw(this, setSource, layout, isAlphaTested), compilations);
    }

    void collectComputeCompilations(List<Runnable> compilations) {
        collectCompilations(this.variantsBySet, COMPUTE_LAYOUT_NAME,
                setSource -> this.compiler.compileCompute(this, setSource), compilations);
    }

    String compileLabel(LumenProgramSource compiledSource, String layoutName) {
        String label = "lumen " + this.source.dimension().path(this.stem) + " [" + layoutName + "]";
        if (compiledSource == this.source) {
            return label;
        }
        return label + " [element variant " + Arrays.asList(this.sourcesBySet).indexOf(compiledSource) + "]";
    }

    void close() {
        for (Map<String, Variant> variants : distinctVariantMaps()) {
            for (Variant variant : variants.values()) {
                variant.close();
            }
            variants.clear();
        }
    }

    private List<Map<String, Variant>> variantMaps(boolean isAlphaTested) {
        return isAlphaTested ? this.variantsBySet : this.variantsWithoutAlphaTestBySet;
    }

    private Map<String, Variant> activeVariants(List<Map<String, Variant>> variantsBySet) {
        boolean hasElementVariants = this.sourcesBySet.length > 1;
        return variantsBySet.get(hasElementVariants ? this.variantSelector.currentSet() : ONLY_SET);
    }

    private void compileForEverySet(List<Map<String, Variant>> variantsBySet, String layoutName,
            Function<LumenProgramSource, Variant> compile) {
        for (int set = 0; set < this.sourcesBySet.length; set++) {
            LumenProgramSource setSource = this.sourcesBySet[set];
            variantsBySet.get(set).computeIfAbsent(layoutName, name -> compile.apply(setSource));
        }
    }

    private void collectCompilations(List<Map<String, Variant>> variantsBySet, String layoutName,
            Function<LumenProgramSource, Variant> compile, List<Runnable> compilations) {
        Set<Map<String, Variant>> collectedMaps = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int set = 0; set < this.sourcesBySet.length; set++) {
            Map<String, Variant> variants = variantsBySet.get(set);
            if (!variants.containsKey(layoutName) && collectedMaps.add(variants)) {
                LumenProgramSource setSource = this.sourcesBySet[set];
                compilations.add(() -> variants.computeIfAbsent(layoutName, name -> compile.apply(setSource)));
            }
        }
    }

    private Set<Map<String, Variant>> distinctVariantMaps() {
        Set<Map<String, Variant>> distinctMaps = Collections.newSetFromMap(new IdentityHashMap<>());
        distinctMaps.addAll(this.variantsBySet);
        distinctMaps.addAll(this.variantsWithoutAlphaTestBySet);
        return distinctMaps;
    }

    private static List<Map<String, Variant>> variantMapsSharedBySameSource(LumenProgramSource[] sourcesBySet) {
        Map<LumenProgramSource, Map<String, Variant>> variantsBySource = new IdentityHashMap<>();
        List<Map<String, Variant>> variantsBySet = new ArrayList<>(sourcesBySet.length);
        for (LumenProgramSource setSource : sourcesBySet) {
            variantsBySet.add(variantsBySource.computeIfAbsent(setSource, key -> new HashMap<>()));
        }
        return List.copyOf(variantsBySet);
    }

    private final class TerrainDraw implements LumenTerrainProgram {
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
            Variant variant = drawVariant(layoutName, this.isAlphaTested);
            if (variant.isFailed()) {
                throw new IllegalStateException("Program " + LumenProgram.this.stem + " failed to compile for "
                        + layoutName);
            }
            LumenProgram.this.gbufferBinding.bindDraw(pass, LumenProgram.this, variant);
        }

        @Override
        public void bind(ChaosGpuRenderPass pass) {
            bind(pass, LumenVertexLayouts.vanillaBlock().name());
        }

        @Override
        public void setMatrices(Matrix4fc modelView, Matrix4fc projection) {
            LumenProgram.this.gbufferBinding.writeDrawMatrices(modelView, projection);
        }

        @Override
        public void unbind() {
            LumenProgram.this.gbufferBinding.unbindDraw();
        }
    }

    record DrawDirectives(LumenAlphaTest alphaTest, ChaosGpuBlend blend, LumenPassDirectives.Scale viewportScale) {
    }

    record SamplerUniform(String name, int location) {
        boolean isActive() {
            return this.location >= 0;
        }
    }

    static final class Variant {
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
        private ChaosGpuRenderState renderState;
        private boolean hasAttachmentBlends;
        private int[] buffersFlippedAfterPass;

        Variant(ChaosGpuPipeline pipeline, String vertexSource, String fragmentSource, int[] drawBuffers,
                List<SamplerUniform> samplerUniforms, boolean usesCustomBlock, boolean writesSwayMotion) {
            this.writesSwayMotion = writesSwayMotion;
            this.pipeline = pipeline;
            this.vertexSource = vertexSource;
            this.fragmentSource = fragmentSource;
            this.drawBuffers = drawBuffers;
            this.samplerUniforms = samplerUniforms;
            this.uploadedSamplerUnits = new int[samplerUniforms.size()];
            Arrays.fill(this.uploadedSamplerUnits, NO_UNIT_UPLOADED);
            this.usesCustomBlock = usesCustomBlock;
        }

        static Variant compute(ChaosGpuPipeline pipeline, List<SamplerUniform> samplerUniforms,
                boolean usesCustomBlock) {
            return new Variant(pipeline, null, null, DEFAULT_DRAW_BUFFERS, samplerUniforms, usesCustomBlock, false);
        }

        static Variant failed() {
            return new Variant(null, null, null, DEFAULT_DRAW_BUFFERS, List.of(), false, false);
        }

        boolean isFailed() {
            return this.pipeline == null;
        }

        ChaosGpuPipeline pipeline() {
            return this.pipeline;
        }

        String vertexSource() {
            return this.vertexSource;
        }

        String fragmentSource() {
            return this.fragmentSource;
        }

        boolean writesSwayMotion() {
            return this.writesSwayMotion;
        }

        int[] drawBuffers() {
            return this.drawBuffers;
        }

        List<SamplerUniform> samplerUniforms() {
            return this.samplerUniforms;
        }

        boolean replaceSamplerUnit(int samplerIndex, int unit) {
            if (this.uploadedSamplerUnits[samplerIndex] == unit) {
                return false;
            }
            this.uploadedSamplerUnits[samplerIndex] = unit;
            return true;
        }

        boolean usesCustomBlock() {
            return this.usesCustomBlock;
        }

        ChaosGpuRenderState renderState() {
            return this.renderState;
        }

        boolean hasAttachmentBlends() {
            return this.hasAttachmentBlends;
        }

        void cacheRenderState(ChaosGpuRenderState renderState, boolean hasAttachmentBlends) {
            this.renderState = renderState;
            this.hasAttachmentBlends = hasAttachmentBlends;
        }

        int[] buffersFlippedAfterPass() {
            return this.buffersFlippedAfterPass;
        }

        void cacheBuffersFlippedAfterPass(int[] buffers) {
            this.buffersFlippedAfterPass = buffers;
        }

        private void close() {
            if (this.pipeline != null) {
                this.pipeline.close();
            }
        }
    }
}
