package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.glsl.transform.AvelGlslTransformer;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Graph program of a classic GLSL source: an Iris pack program, a built-in program or a mod pass. Variants are linked by
 * {@link AvelTransformCompiler}; draw variants per vertex layout, alpha test and injections, shared by the draw keys and
 * element-variant sets that need the same one.
 */
public final class AvelTransformedProgram implements AvelWarmableProgram {
    private static final String CALLER_BOUND_SAMPLER_PREFIX = "chaos_";
    private static final int DEFAULT_LOCAL_SIZE = 1;
    private static final int THIS_FRAME = 0;

    private final AvelGraphShader shader;
    private final AvelProgramSource source;
    private final AvelProgramSource[] sourcesBySet;
    private final Map<String, String> samplerIds;
    private final List<String> colorOutputs;
    private final Set<Integer> bufferObjects;
    private final @Nullable AvelAlphaTest alphaTest;
    private final AvelTransformCompiler compiler;
    private final AvelPrograms owner;
    private final AvelPendingVariant[] passBySet;
    private final List<Map<DrawVariant, AvelPendingVariant>> drawsBySet;
    private final AvelDrawSlots drawSlots;

    /**
     * @param samplerIds graph resource id or host texture name of each sampler the program declares
     * @param colorOutputs resource ids the fragment outputs write in location order, or empty to derive them from the
     *     program's draw buffers
     * @param bufferObjects indices of the storage buffers the pack declares
     * @param alphaTest the pack's {@code alphaTest.<program>} directive, which wins over the alpha test of the draw
     */
    AvelTransformedProgram(AvelGraphShader shader, AvelProgramSource source, AvelProgramSource[] sourcesBySet, Map<String, String> samplerIds, List<String> colorOutputs, Set<Integer> bufferObjects, @Nullable AvelAlphaTest alphaTest, AvelTransformCompiler compiler, AvelFamilyInjections familyInjections, AvelPrograms owner) {
        this.shader = shader;
        this.source = source;
        this.sourcesBySet = sourcesBySet;
        this.samplerIds = samplerIds;
        this.colorOutputs = colorOutputs;
        this.bufferObjects = bufferObjects;
        this.alphaTest = alphaTest;
        this.compiler = compiler;
        this.owner = owner;
        this.passBySet = new AvelPendingVariant[sourcesBySet.length];
        this.drawsBySet = new ArrayList<>(sourcesBySet.length);
        this.drawSlots = new AvelDrawSlots(this, familyInjections, sourcesBySet.length);
        Map<AvelProgramSource, Integer> firstSetOfSource = new IdentityHashMap<>();
        for (int set = 0; set < sourcesBySet.length; set++) {
            Integer first = firstSetOfSource.putIfAbsent(sourcesBySet[set], set);
            if (first != null) {
                this.passBySet[set] = this.passBySet[first];
                this.drawsBySet.add(this.drawsBySet.get(first));
                continue;
            }
            AvelProgramSource setSource = sourcesBySet[set];
            this.passBySet[set] = new AvelPendingVariant(owner, this, () -> this.beginPass(setSource));
            this.drawsBySet.add(new HashMap<>());
        }
    }

    @Override
    public AvelGraphShader shader() {
        return this.shader;
    }

    AvelProgramKind kind() {
        return this.source.id().kind();
    }

    @Override
    public @Nullable AvelProgramVariant draw(AvelDrawKey key, int elementSet, boolean isShadow) {
        return this.drawSlots.draw(key, this.setIndex(elementSet), isShadow);
    }

    @Override
    public @Nullable AvelProgramVariant pass(int elementSet) {
        return this.passBySet[this.setIndex(elementSet)].poll();
    }

    @Override
    public AvelPendingVariant passVariant(int elementSet) {
        return this.passBySet[this.setIndex(elementSet)];
    }

    @Override
    public AvelPendingVariant drawVariant(AvelDrawKey key, int elementSet, boolean isShadow, List<AvelShaderInjection> familyInjections) {
        int set = this.setIndex(elementSet);
        List<AvelShaderInjection> injections = AvelDrawSlots.injections(key, familyInjections);
        boolean isAlphaTested = (this.alphaTest != null ? this.alphaTest : key.alphaTest()).canDiscard();
        AvelProgramSource setSource = this.sourcesBySet[set];
        DrawVariant variant = new DrawVariant(key.layout().name(), isAlphaTested, injections);
        return this.drawsBySet.get(set).computeIfAbsent(variant, unused -> new AvelPendingVariant(this.owner, this, () -> this.beginDraw(setSource, key.layout(), injections, isAlphaTested)));
    }

    @Override
    public void close() {
        Set<AvelPendingVariant> closed = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AvelPendingVariant variant : this.passBySet) {
            if (closed.add(variant)) variant.close();
        }
        for (Map<DrawVariant, AvelPendingVariant> draws : this.drawsBySet) {
            for (AvelPendingVariant variant : draws.values()) {
                if (closed.add(variant)) variant.close();
            }
        }
    }

    private int setIndex(int elementSet) {
        return elementSet < this.sourcesBySet.length ? elementSet : 0;
    }

    private AvelPipelineCompile<?, AvelProgramVariant.Linked> beginPass(AvelProgramSource setSource) {
        if (this.source.stages().containsKey(AvelShaderStage.COMPUTE)) {
            String label = AvelTransformCompiler.label(this.source, this.sourcesBySet, setSource, AvelTransformCompiler.COMPUTE_LAYOUT_LABEL);
            return this.compiler.beginCompute(this.source, setSource, label, List.of(), output -> this.linked(output, null, List.of()));
        }
        return this.beginDraw(setSource, AvelVertexLayouts.fullscreen(), List.of(), true);
    }

    private AvelPipelineCompile<?, AvelProgramVariant.Linked> beginDraw(AvelProgramSource setSource, AvelVertexLayout layout, List<AvelShaderInjection> injections, boolean isAlphaTested) {
        String label = AvelTransformCompiler.label(this.source, this.sourcesBySet, setSource, AvelTransformCompiler.layoutLabel(layout, isAlphaTested));
        return this.compiler.beginDraw(this.source, setSource, label, layout, injections, isAlphaTested, output -> this.linked(output, layout, injections));
    }

    private AvelProgramVariant.Linked linked(AvelTransformCompiler.Output output, @Nullable AvelVertexLayout layout, List<AvelShaderInjection> injections) {
        List<AvelSlotDeclaration> slots = this.slots(output, layout, injections);
        if (!output.pipeline().isCompute()) return AvelProgramVariant.Linked.draw(output.pipeline(), this.colorOutputs(output), slots);
        int[] localSize = this.source.directives().localSize();
        if (localSize == null) return new AvelProgramVariant.Linked(output.pipeline(), List.of(), slots, DEFAULT_LOCAL_SIZE, DEFAULT_LOCAL_SIZE, DEFAULT_LOCAL_SIZE);
        return new AvelProgramVariant.Linked(output.pipeline(), List.of(), slots, localSize[0], localSize[1], localSize[2]);
    }

    private List<String> colorOutputs(AvelTransformCompiler.Output output) {
        if (!this.colorOutputs.isEmpty()) return this.colorOutputs;
        AvelProgramKind.Group group = this.kind().group();
        if (group == AvelProgramKind.Group.FINAL) return List.of(AvelHostGraphIds.OUTPUT);
        boolean isShadow = group == AvelProgramKind.Group.SHADOW || group == AvelProgramKind.Group.SHADOWCOMP;
        int[] drawBuffers = output.drawBuffers();
        List<String> outputs = new ArrayList<>(drawBuffers.length + 1);
        for (int buffer : drawBuffers) outputs.add(isShadow ? AvelIrisGraphImporter.shadowColor(buffer) : AvelIrisGraphImporter.colorTarget(buffer));
        if (output.transformed().writesSwayMotion()) outputs.add(AvelTransformCompiler.SWAY_MOTION_OUTPUT);
        return List.copyOf(outputs);
    }

    private List<AvelSlotDeclaration> slots(AvelTransformCompiler.Output output, @Nullable AvelVertexLayout layout, List<AvelShaderInjection> injections) {
        ChaosGpuPipeline pipeline = output.pipeline();
        boolean drawsWithBaseProgram = layout != null && this.source.id().addonName() == null;
        // Hook and layout texts sample textures their uniform providers register under the sampler names.
        Set<String> hookSamplers = AvelNativeHooks.samplers(injections, AvelVertexLayouts.addonFragment(layout)).keySet();
        List<AvelSlotDeclaration> slots = new ArrayList<>();
        for (Map.Entry<String, String> declared : output.transformed().samplerTypes().entrySet()) {
            String sampler = declared.getKey();
            int location = pipeline.uniform(sampler);
            String resource = this.samplerIds.get(sampler);
            if (resource == null) resource = AvelIrisFacts.generatedSampler(sampler);
            if (resource == null && hookSamplers.contains(sampler)) resource = sampler;
            if (location < 0 || resource == null || sampler.startsWith(CALLER_BOUND_SAMPLER_PREFIX)) continue;
            if (drawsWithBaseProgram) resource = AvelIrisFacts.drawResource(layout, resource);
            String type = declared.getValue();
            ChaosGpuBindings.Kind kind = slotKind(type);
            slots.add(new AvelSlotDeclaration(resource, kind, AvelSlotDeclaration.ASSIGNED, location, type.endsWith("Shadow"), kind == ChaosGpuBindings.Kind.IMAGE, null, THIS_FRAME));
        }
        if (output.transformed().usesFrameBlock()) slots.add(uniformBlock(AvelFrameLayout.BLOCK_NAME, AvelFrameLayout.BINDING));
        if (output.transformed().usesCustomBlock()) slots.add(uniformBlock(AvelFrameLayout.CUSTOM_BLOCK_NAME, AvelGlslTransformer.CUSTOM_BLOCK_BINDING));
        if (this.bufferObjects.isEmpty()) return List.copyOf(slots);
        for (AvelGraphAccess access : AvelIrisGraphImporter.bufferObjectAccesses(output.transformed().stages().values(), this.bufferObjects)) {
            for (int buffer : this.bufferObjects) {
                if (access.resource().equals(AvelIrisGraphImporter.bufferObject(buffer))) slots.add(new AvelSlotDeclaration(access.resource(), ChaosGpuBindings.Kind.STORAGE, buffer, -1, false, access.usage() != AvelGraphUsage.STORAGE_READ, null, THIS_FRAME));
            }
        }
        return List.copyOf(slots);
    }

    private static AvelSlotDeclaration uniformBlock(String name, int binding) {
        return new AvelSlotDeclaration(name, ChaosGpuBindings.Kind.UNIFORM, binding, -1, false, false, null, THIS_FRAME);
    }

    /** Binding kind of a GLSL sampler or image type such as {@code usampler3D} or {@code image2D}. */
    static ChaosGpuBindings.Kind slotKind(String type) {
        boolean hasScalarPrefix = (type.startsWith("i") || type.startsWith("u")) && (type.startsWith("sampler", 1) || type.startsWith("image", 1));
        String base = hasScalarPrefix ? type.substring(1) : type;
        if (base.startsWith("image")) return ChaosGpuBindings.Kind.IMAGE;
        if (base.startsWith("samplerBuffer")) return ChaosGpuBindings.Kind.TEXTURE_BUFFER;
        if (base.startsWith("sampler1D")) return ChaosGpuBindings.Kind.TEXTURE_1D;
        if (base.startsWith("sampler3D")) return ChaosGpuBindings.Kind.TEXTURE_3D;
        if (base.startsWith("sampler2DArray")) return ChaosGpuBindings.Kind.TEXTURE_2D_ARRAY;
        if (base.startsWith("samplerCube")) return ChaosGpuBindings.Kind.TEXTURE_CUBE;
        return ChaosGpuBindings.Kind.TEXTURE_2D;
    }

    private record DrawVariant(String layoutName, boolean isAlphaTested, List<AvelShaderInjection> injections) {
    }
}
