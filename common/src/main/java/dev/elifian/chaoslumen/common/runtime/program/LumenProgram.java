package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderPass;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.runtime.draw.LumenGbufferBinding;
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
import java.util.function.Supplier;
import org.joml.Matrix4fc;

public final class LumenProgram {
    public static final String COMPUTE_LAYOUT_NAME = "lumen:compute";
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
        this.stem = source.name();
        this.injections = injections;
        this.directives = directives;
        this.compiler = compiler;
        this.gbufferBinding = gbufferBinding;
        this.variantSelector = variantSelector;
        this.sourcesBySet = variantSelector.sourcesBySet(source);
        this.variantsBySet = variantMapsSharedBySameSource(this.sourcesBySet);
        this.variantsWithoutAlphaTestBySet = variantMapsSharedBySameSource(this.sourcesBySet);
    }

    public LumenProgramSource source() {
        return this.source;
    }

    public LumenProgramKind kind() {
        return this.source.id().kind();
    }

    public String stem() {
        return this.stem;
    }

    public List<LumenShaderInjection> injections() {
        return this.injections;
    }

    public LumenAlphaTest alphaTest() {
        return this.directives.alphaTest();
    }

    public ChaosGpuBlend blend() {
        return this.directives.blend();
    }

    public LumenPassDirectives.Scale viewportScale() {
        return this.directives.viewportScale();
    }

    public LumenTerrainProgram terrainDraw(LumenAlphaTest alphaTest) {
        return alphaTest.canDiscard() ? this.terrainDraw : this.terrainDrawWithoutAlphaTest;
    }

    public Variant drawVariant(LumenVertexLayout layout) {
        return drawVariant(layout, true);
    }

    public Variant drawVariant(LumenVertexLayout layout, boolean isAlphaTested) {
        Map<String, Variant> variants = activeVariants(variantMaps(isAlphaTested));
        LumenProgramSource setSource = activeSource();
        return variants.computeIfAbsent(layout.name(),
                name -> this.compiler.compileDraw(this, setSource, layout, isAlphaTested));
    }

    public Variant computeVariant() {
        LumenProgramSource setSource = activeSource();
        return activeVariants(this.variantsBySet).computeIfAbsent(COMPUTE_LAYOUT_NAME,
                name -> this.compiler.compileCompute(this, setSource));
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

    public void collectDrawCompilations(LumenVertexLayout layout, boolean isAlphaTested,
            List<Supplier<PendingVariant>> compilations) {
        collectCompilations(variantMaps(isAlphaTested), layout.name(),
                setSource -> this.compiler.beginDraw(this, setSource, layout, isAlphaTested), compilations);
    }

    public void collectComputeCompilations(List<Supplier<PendingVariant>> compilations) {
        collectCompilations(this.variantsBySet, COMPUTE_LAYOUT_NAME,
                setSource -> this.compiler.beginCompute(this, setSource), compilations);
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
        return variantsBySet.get(activeSet());
    }

    private LumenProgramSource activeSource() {
        return this.sourcesBySet[activeSet()];
    }

    private int activeSet() {
        return this.sourcesBySet.length > 1 ? this.variantSelector.currentSet() : ONLY_SET;
    }

    private void collectCompilations(List<Map<String, Variant>> variantsBySet, String layoutName,
            Function<LumenProgramSource, LumenProgramCompiler.Pending> begin,
            List<Supplier<PendingVariant>> compilations) {
        Map<String, Variant> variants = activeVariants(variantsBySet);
        if (!variants.containsKey(layoutName)) {
            LumenProgramSource setSource = activeSource();
            compilations.add(() -> variants.containsKey(layoutName) ? null
                    : new PendingVariant(begin.apply(setSource), variants, layoutName));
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

    record SamplerUniform(String name, String type, int location, int binding) {
        static final int NO_BINDING = -1;

        boolean isActive() {
            return this.location >= 0;
        }
    }

    public static final class PendingVariant {
        private final LumenProgramCompiler.Pending pending;
        private final Map<String, Variant> variants;
        private final String layoutName;

        private PendingVariant(LumenProgramCompiler.Pending pending, Map<String, Variant> variants,
                String layoutName) {
            this.pending = pending;
            this.variants = variants;
            this.layoutName = layoutName;
        }

        public boolean isReady() {
            return this.pending.isReady();
        }

        public void finish() {
            Variant variant = this.pending.finish();
            if (this.variants.putIfAbsent(this.layoutName, variant) != null) {
                variant.close();
            }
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

        public int[] drawBuffers() {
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
            if (this.pipeline != null) {
                this.pipeline.close();
            }
        }
    }
}
