package dev.elifian.avel.common.pack.graph;

import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.CAMERA;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_FORMAT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_WITHOUT_HAND;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.JITTERED;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.MAIN_DEPTH;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.OPAQUE_TERRAIN_DEPTH;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.OUTPUT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.OUTPUT_FORMAT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SETUP_FRAME;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_DEPTH;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_DEPTH_WITHOUT_TRANSLUCENTS;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_FRAME;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_REDRAW;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.glsl.directive.AvelProgramDirectives;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer.Token;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphDrawFilter;
import dev.elifian.avel.common.graph.AvelGraphDrawKind;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSampler;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSubDraw;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jetbrains.annotations.Nullable;

/**
 * Builds the graph of the frame the runtime draws today for a classic (Iris or OptiFine) pack in one dimension.
 * Program text stays with the pack: a shader names its program source, which the GLSL transformer compiles as before.
 * Every node is pinned in declaration order, so the plan runs passes exactly in the order of the pass chains.
 */
public final class AvelIrisGraphImporter {
    /** Effect that mipmaps the shadow textures after all casters. */
    public static final String SHADOW_FINISH = "shadow_finish";
    /** Shader of geometry the pack has no program for; the host draws it with its own shader into the scene color. */
    public static final AvelGraphShader HOST_SHADER = AvelGraphShader.of("host");
    public static final int COLOR_TARGETS = 32;
    public static final int SHADOW_COLOR_TARGETS = 8;
    public static final int SHADOW_DEPTHS = 2;

    /** Name the runtime gives the final pass in mod pass points. */
    private static final String FINAL_PASS = "final";
    private static final String PRE_FLIP_SUFFIX = "_pre";
    private static final String ALPHA_TEST_PREFIX = "alphaTest.";
    private static final String MIPMAP_INFIX = ":mipmap:";
    /** Computes and the fullscreen program of one step may share a name. */
    private static final String COMPUTE_SUFFIX = ":compute";
    private static final String SCENE_COLOR = colorTarget(0);
    private static final int[] NO_BUFFERS = {};
    private static final List<AvelProgramKind> SHADOW_KINDS = List.of(AvelProgramKind.SHADOW, AvelProgramKind.SHADOW_SOLID, AvelProgramKind.SHADOW_CUTOUT, AvelProgramKind.SHADOW_WATER);
    private static final String SHADOW_DEPTH_COPY = "copy:" + SHADOW_DEPTH_WITHOUT_TRANSLUCENTS;
    private static final String STORAGE_QUALIFIER = "buffer";
    private static final String READ_ONLY = "readonly";
    private static final String WRITE_ONLY = "writeonly";
    private static final String BINDING = "binding";
    private static final Set<AvelProgramKind> PRE_FLIPPED_GROUPS = Set.of(AvelProgramKind.BEGIN, AvelProgramKind.SHADOWCOMP, AvelProgramKind.PREPARE, AvelProgramKind.DEFERRED, AvelProgramKind.COMPOSITE);
    private static final AvelGraphPin.Classic IN_ORDER = new AvelGraphPin.Classic(List.of(), false);

    private final AvelPack pack;
    private final AvelDimension dimension;
    private final AvelIrisRuntimeFacts facts;
    private final AvelPassDirectives passes;
    private final Map<AvelProgramKind, List<Step>> groups = new EnumMap<>(AvelProgramKind.class);
    private final BitSet mipmappedColorTargets = new BitSet();
    private final List<AvelGraphNode> nodes = new ArrayList<>();
    private final Map<AvelStage, AvelPassStages.Stage> stages = new EnumMap<>(AvelStage.class);
    private final Map<AvelProgramSource, Map<String, String>> samplers = new HashMap<>();
    private final Set<String> farPrograms = new HashSet<>();
    private int writtenColorBuffers;
    private AvelParticleOrdering particleOrdering;

    private AvelIrisGraphImporter(AvelPack pack, AvelDimension dimension, AvelIrisRuntimeFacts facts) {
        this.pack = pack;
        this.dimension = dimension;
        this.facts = facts;
        this.passes = pack.passes();
    }

    public static AvelIrisGraph importPack(AvelPack pack, AvelDimension dimension, AvelIrisRuntimeFacts facts) {
        return new AvelIrisGraphImporter(pack, dimension, facts).build();
    }

    public static String colorTarget(int index) {
        return "colortex" + index;
    }

    public static String shadowColor(int index) {
        return "shadowcolor" + index;
    }

    public static String shadowDepth(int index) {
        return "shadowtex" + index;
    }

    public static String image(String name) {
        return "image." + name;
    }

    public static String bufferObject(int index) {
        return "bufferObject" + index;
    }

    /**
     * Accesses to the buffer objects a program's stages declare: Iris binds every buffer object at its index for all
     * programs, so a program touches exactly the {@code buffer} blocks it declares at an existing index, reading
     * unless the block is {@code writeonly} and writing unless it is {@code readonly}.
     *
     * @param stages preprocessed stage sources of one program
     * @param bufferObjects indices the pack declares through {@code bufferObject.<index>}
     */
    public static List<AvelGraphAccess> bufferObjectAccesses(Collection<String> stages, Set<Integer> bufferObjects) {
        if (bufferObjects.isEmpty()) return List.of();
        Map<Integer, Boolean> reads = new TreeMap<>();
        Map<Integer, Boolean> writes = new TreeMap<>();
        for (String stage : stages) {
            List<Token> tokens = AvelGlslLexer.tokenize(stage);
            for (ParsedStatement parsed : AvelGlslDeclarations.parse(tokens)) {
                if (!parsed.hasQualifier(STORAGE_QUALIFIER) || !parsed.hasLayout()) continue;
                int index = AvelGlslDeclarations.layoutIntegerValue(tokens, parsed.layoutFrom(), parsed.layoutTo(), BINDING);
                if (!bufferObjects.contains(index)) continue;
                reads.merge(index, !parsed.hasQualifier(WRITE_ONLY), Boolean::logicalOr);
                writes.merge(index, !parsed.hasQualifier(READ_ONLY), Boolean::logicalOr);
            }
        }
        List<AvelGraphAccess> accesses = new ArrayList<>();
        for (int index : reads.keySet()) accesses.add(AvelGraphAccess.of(bufferObject(index), storageUsage(reads.get(index), writes.get(index))));
        return accesses;
    }

    private static AvelGraphUsage storageUsage(boolean reads, boolean writes) {
        if (!writes) return AvelGraphUsage.STORAGE_READ;
        return reads ? AvelGraphUsage.STORAGE_READ_WRITE : AvelGraphUsage.STORAGE_WRITE;
    }

    /** Shader of a pack program; the dimension folder keeps programs of different dimensions apart. */
    public static AvelGraphShader shader(AvelProgramSource source, String variant) {
        String folder = source.dimension().folder();
        return new AvelGraphShader(folder.isEmpty() ? source.name() : folder + "/" + source.name(), variant);
    }

    private AvelIrisGraph build() {
        for (AvelProgramKind kind : List.of(AvelProgramKind.SETUP, AvelProgramKind.BEGIN, AvelProgramKind.SHADOWCOMP, AvelProgramKind.PREPARE, AvelProgramKind.DEFERRED, AvelProgramKind.COMPOSITE, AvelProgramKind.FINAL)) this.groups.put(kind, collectSteps(kind));
        collectMipmappedTargets();
        addGroup(AvelProgramKind.SETUP, AvelStage.SETUP, new AvelGraphCondition.Flag(SETUP_FRAME));
        addGroup(AvelProgramKind.BEGIN, AvelStage.BEGIN, AvelGraphCondition.ALWAYS);
        if (hasShadowPass()) addShadowPass();
        addGroup(AvelProgramKind.PREPARE, AvelStage.PREPARE, AvelGraphCondition.ALWAYS);
        addOpaqueScene();
        addGroup(AvelProgramKind.DEFERRED, AvelStage.DEFERRED, AvelGraphCondition.ALWAYS);
        addTranslucentScene();
        addGroup(AvelProgramKind.COMPOSITE, AvelStage.COMPOSITE, AvelGraphCondition.ALWAYS);
        addFinal();
        // The translucent-free shadow depth is copied only when a program samples it.
        if (!isAccessedOutsideCopy(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, SHADOW_DEPTH_COPY)) this.nodes.removeIf(node -> node.id().equals(SHADOW_DEPTH_COPY));
        AvelGraphPipeline pipeline = new AvelGraphPipeline(List.of(new AvelGraphView.Camera(CAMERA), new AvelGraphView.Shadow(SHADOW, 1)), resources(), this.nodes, List.of());
        return new AvelIrisGraph(pipeline, new AvelPassStages(this.stages), this.samplers, this.farPrograms);
    }

    /** Accesses of a program at its node; every program the graph runs passes here, so its samplers are recorded too. */
    private List<AvelGraphAccess> reads(AvelProgramSource program, int writtenColorBuffers) {
        this.samplers.computeIfAbsent(program, source -> this.facts.samplers(source, writtenColorBuffers));
        return this.facts.reads(program, writtenColorBuffers);
    }

    private boolean isAccessedOutsideCopy(String resource, String copy) {
        for (AvelGraphNode node : this.nodes) {
            if (node.id().equals(copy)) continue;
            for (AvelGraphAccess access : node.accesses()) {
                if (access.resource().equals(resource)) return true;
            }
        }
        return false;
    }

    private List<Step> collectSteps(AvelProgramKind kind) {
        List<Step> steps = new ArrayList<>();
        int lastIndex = kind == AvelProgramKind.FINAL ? 0 : AvelProgramId.MAX_INDEX;
        for (int index = 0; index <= lastIndex; index++) {
            AvelProgramId id = new AvelProgramId(kind, index);
            AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
            AvelProgramSource fullscreen = this.pack.program(this.dimension, id);
            if (fullscreen != null && fullscreen.isCompute()) fullscreen = null;
            List<AvelProgramSource> computes = chain == null ? List.of() : chain.stages();
            if (fullscreen != null || !computes.isEmpty()) steps.add(new Step(stepName(id, fullscreen, computes), computes, fullscreen));
        }
        return steps;
    }

    /** Name the profiler and problems report for a step: its fullscreen program, a lone compute, or the file stem. */
    private static String stepName(AvelProgramId id, AvelProgramSource fullscreen, List<AvelProgramSource> computes) {
        if (fullscreen != null) return fullscreen.name();
        return computes.size() == 1 ? computes.get(0).name() : id.fileStem();
    }

    private void collectMipmappedTargets() {
        for (Map.Entry<AvelProgramKind, List<Step>> group : this.groups.entrySet()) {
            if (group.getKey() == AvelProgramKind.SHADOWCOMP || group.getKey() == AvelProgramKind.FINAL) continue;
            for (Step step : group.getValue()) {
                if (step.fullscreen() == null) continue;
                for (int buffer : mipmappedBuffers(step.fullscreen())) this.mipmappedColorTargets.set(buffer);
            }
        }
    }

    private static int[] mipmappedBuffers(AvelProgramSource source) {
        int[] buffers = source.directives().mipmappedBuffers();
        return buffers == null ? NO_BUFFERS : buffers;
    }

    private boolean hasShadowPass() {
        if (!this.pack.properties().flag("shadow.enabled", true)) return false;
        for (AvelProgramKind kind : SHADOW_KINDS) {
            if (resolveDraw(kind) != null) return true;
        }
        return false;
    }

    private AvelProgramSource resolveDraw(AvelProgramKind kind) {
        return this.pack.resolve(this.dimension, kind, source -> !source.isCompute());
    }

    /**
     * Addon program of a base kind the far classes draw with: of the registered addon programs of that kind the pack
     * has, the first by name, so a second source sharing the kind falls back to terrain instead of taking this one.
     */
    private @Nullable AvelProgramSource farProgram(AvelProgramKind baseKind) {
        AvelProgramId first = null;
        for (AvelDimension folder : List.of(this.dimension, AvelDimension.ROOT)) {
            for (Map.Entry<AvelProgramId, AvelProgramSource> program : this.pack.programs().getOrDefault(folder, Map.of()).entrySet()) {
                AvelProgramId id = program.getKey();
                if (id.addonName() == null || id.kind() != baseKind || program.getValue().isCompute()) continue;
                if (first == null || id.addonName().compareTo(first.addonName()) < 0) first = id;
            }
        }
        if (first == null) return null;
        this.farPrograms.add(first.addonName());
        return this.pack.program(this.dimension, first);
    }

    private void addGroup(AvelProgramKind kind, AvelStage stage, AvelGraphCondition condition) {
        boolean isShadowComposite = kind == AvelProgramKind.SHADOWCOMP;
        if (kind != AvelProgramKind.FINAL) this.writtenColorBuffers = 0;
        int groupStart = this.nodes.size();
        String preFlip = null;
        if (PRE_FLIPPED_GROUPS.contains(kind)) {
            List<String> flips = targetIds(this.passes.passFlips(kind.fileName() + PRE_FLIP_SUFFIX, NO_BUFFERS), isShadowComposite);
            if (!flips.isEmpty()) {
                preFlip = kind.fileName() + PRE_FLIP_SUFFIX;
                add(AvelGraphNode.of(preFlip, AvelGraphWork.FLIP).withPin(new AvelGraphPin.Classic(flips, false)), condition);
            }
        }
        boolean isWindowed = kind == AvelProgramKind.DEFERRED || kind == AvelProgramKind.COMPOSITE;
        List<AvelPassStages.Step> steps = new ArrayList<>();
        for (Step step : this.groups.get(kind)) {
            int stepStart = this.nodes.size();
            for (AvelProgramSource compute : step.computes()) addCompute(compute, false, condition);
            if (step.fullscreen() != null && kind != AvelProgramKind.FINAL) addFullscreen(step.fullscreen(), isShadowComposite, isWindowed, condition);
            if (this.nodes.size() > stepStart) steps.add(new AvelPassStages.Step(step.name(), this.nodes.get(stepStart).id(), this.nodes.get(this.nodes.size() - 1).id()));
        }
        this.stages.put(stage, new AvelPassStages.Stage(preFlip, nodeIds(groupStart), steps));
    }

    private List<String> nodeIds(int from) {
        List<String> ids = new ArrayList<>();
        for (int i = from; i < this.nodes.size(); i++) ids.add(this.nodes.get(i).id());
        return ids;
    }

    private void addCompute(AvelProgramSource compute, boolean isShadow, AvelGraphCondition condition) {
        Set<AvelGraphAccess> accesses = new LinkedHashSet<>(this.reads(compute, this.writtenColorBuffers));
        AvelGraphDispatch dispatch = dispatch(compute, isShadow, accesses);
        add(node(compute.name() + COMPUTE_SUFFIX, new AvelGraphWork.Compute(shader(compute, ""), dispatch), accesses).withPin(IN_ORDER), condition);
    }

    /**
     * Work groups like Iris counts them: an indirect buffer that exists wins, then fixed groups,
     * then one invocation per pixel of the render size, or of the shadow map for shadow computes.
     */
    private AvelGraphDispatch dispatch(AvelProgramSource compute, boolean isShadow, Set<AvelGraphAccess> accesses) {
        AvelPassDirectives.IndirectDispatch indirect = this.passes.indirectDispatch(compute.name());
        if (indirect != null && this.passes.bufferObjects().containsKey(indirect.buffer())) {
            String buffer = bufferObject(indirect.buffer());
            accesses.add(AvelGraphAccess.of(buffer, AvelGraphUsage.INDIRECT));
            return new AvelGraphDispatch.Indirect(buffer, indirect.offset());
        }
        AvelProgramDirectives directives = compute.directives();
        int[] groups = directives.workGroups();
        if (groups != null) return new AvelGraphDispatch.Groups(groups[0], groups[1], groups[2]);
        float[] scale = directives.workGroupsRender();
        float x = scale == null ? 1.0f : scale[0];
        float y = scale == null ? 1.0f : scale[1];
        return isShadow ? new AvelGraphDispatch.ShadowScaled(SHADOW, x, y) : new AvelGraphDispatch.Scaled(x, y);
    }

    private void addFullscreen(AvelProgramSource source, boolean isShadowComposite, boolean isWindowed, AvelGraphCondition condition) {
        String stem = source.name();
        if (!isShadowComposite) {
            for (int buffer : mipmappedBuffers(source)) {
                String target = colorTarget(buffer);
                add(AvelGraphNode.of(stem + MIPMAP_INFIX + target, AvelGraphWork.MIPMAPS, AvelGraphAccess.of(target, AvelGraphUsage.MIPMAP)).withPin(IN_ORDER), condition);
            }
        }
        int[] drawBuffers = this.facts.drawBuffers(source);
        Set<AvelGraphAccess> accesses = new LinkedHashSet<>(this.reads(source, this.writtenColorBuffers));
        for (String target : targetIds(drawBuffers, isShadowComposite)) accesses.add(AvelGraphAccess.color(target));
        int[] flips = this.passes.passFlips(stem, drawBuffers);
        AvelGraphRaster raster = raster(stem, source.id().kind(), drawBuffers, isShadowComposite, AvelGraphBlend.OFF, AvelGraphDepthTest.OFF);
        AvelPassDirectives.Scale scale = this.passes.scale(stem);
        AvelGraphViewport viewport = scale == null ? AvelGraphViewport.FULL : new AvelGraphViewport(scale.scale(), scale.x(), scale.y());
        AvelGraphWork.Fullscreen work = new AvelGraphWork.Fullscreen(shader(source, ""), raster, viewport, isWindowed);
        add(node(stem, work, accesses).withPin(new AvelGraphPin.Classic(targetIds(flips, isShadowComposite), true)), condition);
        if (isShadowComposite) return;
        for (int buffer : flips) this.writtenColorBuffers |= 1 << buffer;
    }

    private void addShadowPass() {
        AvelGraphCondition shadowFrame = new AvelGraphCondition.Flag(SHADOW_FRAME);
        AvelComputeChain shadowCompute = this.pack.computeChain(this.dimension, new AvelProgramId(AvelProgramKind.SHADOW, 0));
        if (shadowCompute != null) {
            for (AvelProgramSource compute : shadowCompute.stages()) addCompute(compute, true, shadowFrame);
        }
        addShadowCasters(shadowFrame);
        addGroup(AvelProgramKind.SHADOWCOMP, AvelStage.SHADOW_COMPUTE, shadowFrame);
    }

    /**
     * Opaque casters, the copy into the depth without translucents, translucent casters, then the mipmaps.
     */
    private void addShadowCasters(AvelGraphCondition shadowFrame) {
        addShadowCasterSegment("shadow:opaque", false, shadowFrame);
        add(AvelGraphNode.of(SHADOW_DEPTH_COPY, AvelGraphWork.COPY, AvelGraphAccess.of(SHADOW_DEPTH, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, AvelGraphUsage.COPY_TARGET)).withPin(IN_ORDER), shadowFrame);
        addShadowCasterSegment("shadow:translucent", true, shadowFrame);
        List<AvelGraphAccess> finish = new ArrayList<>();
        for (int index = 0; index < SHADOW_DEPTHS; index++) {
            if (this.facts.shadowDepth(index).isMipmapped()) finish.add(AvelGraphAccess.of(shadowDepth(index), AvelGraphUsage.MIPMAP));
        }
        for (int index = 0; index < SHADOW_COLOR_TARGETS; index++) {
            if (this.facts.shadowColor(index).isMipmapped()) finish.add(AvelGraphAccess.of(shadowColor(index), AvelGraphUsage.MIPMAP));
        }
        if (!finish.isEmpty()) add(new AvelGraphNode(SHADOW_FINISH, new AvelGraphWork.External(SHADOW_FINISH), finish, AvelGraphCondition.ALWAYS, IN_ORDER, true), shadowFrame);
    }

    private void addShadowCasterSegment(String id, boolean isTranslucent, AvelGraphCondition shadowFrame) {
        Map<AvelGraphGeometry, AvelGraphShader> shaders = new EnumMap<>(AvelGraphGeometry.class);
        Set<AvelGraphAccess> accesses = new LinkedHashSet<>();
        AvelProgramSource defaultProgram = null;
        for (AvelGraphGeometry geometry : AvelGraphGeometry.values()) {
            if (geometry.isTranslucent() != isTranslucent) continue;
            AvelProgramKind kind = shadowKind(geometry);
            AvelProgramSource source = kind == null ? null : resolveDraw(kind);
            if (source == null) continue;
            if (defaultProgram == null || kind == AvelProgramKind.SHADOW_SOLID) defaultProgram = source;
            addCaster(geometry, source, shaders, accesses);
        }
        if (defaultProgram == null) return;
        AvelProgramSource farCaster = isTranslucent ? null : farProgram(AvelProgramKind.SHADOW_SOLID);
        if (farCaster != null) addCaster(AvelGraphGeometry.FAR_TERRAIN, farCaster, shaders, accesses);
        accesses.add(AvelGraphAccess.depth(SHADOW_DEPTH));
        AvelGraphShader defaultShader = shader(defaultProgram, alphaTestVariant(defaultProgram));
        AvelGraphRaster raster = raster(defaultProgram.name(), defaultProgram.id().kind(), this.facts.drawBuffers(defaultProgram), true, AvelGraphBlend.HOST, AvelGraphDepthTest.HOST);
        AvelGraphDrawFilter filter = new AvelGraphDrawFilter(shaders.keySet(), AvelGraphDrawFilter.Casters.ALL);
        add(node(id, new AvelGraphWork.SceneDraw(SHADOW, filter, 0, shaders, defaultShader, raster, Map.of()), accesses).withPin(IN_ORDER), shadowFrame);
    }

    private void addCaster(AvelGraphGeometry geometry, AvelProgramSource source, Map<AvelGraphGeometry, AvelGraphShader> shaders, Set<AvelGraphAccess> accesses) {
        shaders.put(geometry, shader(source, alphaTestVariant(source)));
        accesses.addAll(this.reads(source, 0));
        for (String target : targetIds(this.facts.drawBuffers(source), true)) accesses.add(AvelGraphAccess.color(target));
    }

    /** Program kind that draws a geometry class into the shadow map, or null when the shadow pass skips the class. */
    public static @Nullable AvelProgramKind shadowKind(AvelGraphGeometry geometry) {
        return switch (geometry) {
            case TERRAIN_SOLID -> AvelProgramKind.SHADOW_SOLID;
            case TERRAIN_CUTOUT_MIPPED, TERRAIN_CUTOUT -> AvelProgramKind.SHADOW_CUTOUT;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelProgramKind.SHADOW_WATER;
            case ENTITIES, TRANSLUCENT_ENTITIES -> AvelProgramKind.SHADOW_ENTITIES;
            case LIGHTNING -> AvelProgramKind.SHADOW_LIGHTNING;
            case BLOCK_ENTITIES -> AvelProgramKind.SHADOW_BLOCK;
            // Shadow batches without a shadow kind of their own (lines, leashes, particles, position shaders) draw as lines with the bare shadow program.
            case LINES -> AvelProgramKind.SHADOW;
            // Far terrain casts only with the pack's addon shadow program, never with the terrain one.
            case FAR_TERRAIN, FAR_WATER -> null;
            case SKY, CELESTIAL, BASIC, DESTROY_OVERLAY, OPAQUE_PARTICLES, EARLY_PARTICLES, HAND_SOLID, PARTICLES, CLOUDS, WEATHER, WORLD_BORDER, HAND_TRANSLUCENT -> null;
        };
    }

    /**
     * Further kinds the runtime may pick for batches of a class by render type ({@code AvelVanillaShaderMap}); the
     * scene draw holds the union of their accesses and a sub-draw for each that resolves to another program.
     */
    public static List<AvelProgramKind> subKinds(AvelGraphGeometry geometry) {
        return switch (geometry) {
            case ENTITIES -> List.of(AvelProgramKind.GBUFFERS_ENTITIES_GLOWING, AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT, AvelProgramKind.GBUFFERS_SPIDEREYES, AvelProgramKind.GBUFFERS_ARMOR_GLINT, AvelProgramKind.GBUFFERS_ITEM, AvelProgramKind.GBUFFERS_TERRAIN_SOLID, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT, AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP, AvelProgramKind.GBUFFERS_WATER, AvelProgramKind.GBUFFERS_TEXTURED);
            case BLOCK_ENTITIES -> List.of(AvelProgramKind.GBUFFERS_BEACONBEAM, AvelProgramKind.GBUFFERS_ARMOR_GLINT, AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT, AvelProgramKind.GBUFFERS_WATER, AvelProgramKind.GBUFFERS_TEXTURED);
            case LINES -> List.of(AvelProgramKind.GBUFFERS_BASIC);
            case HAND_SOLID -> List.of(AvelProgramKind.GBUFFERS_ARMOR_GLINT, AvelProgramKind.GBUFFERS_HAND_WATER, AvelProgramKind.GBUFFERS_TEXTURED);
            case HAND_TRANSLUCENT -> List.of(AvelProgramKind.GBUFFERS_ARMOR_GLINT);
            // Without mixed ordering every particle draws after deferred with the opaque particle program.
            case PARTICLES -> List.of(AvelProgramKind.GBUFFERS_PARTICLES);
            case TRANSLUCENT_ENTITIES -> List.of(AvelProgramKind.GBUFFERS_ENTITIES, AvelProgramKind.GBUFFERS_BLOCK_TRANSLUCENT, AvelProgramKind.GBUFFERS_ARMOR_GLINT, AvelProgramKind.GBUFFERS_BEACONBEAM);
            case WORLD_BORDER -> List.of(AvelProgramKind.GBUFFERS_TEXTURED_LIT);
            case SKY, CELESTIAL, FAR_TERRAIN, TERRAIN_SOLID, TERRAIN_CUTOUT_MIPPED, TERRAIN_CUTOUT, BASIC, DESTROY_OVERLAY, OPAQUE_PARTICLES, EARLY_PARTICLES, FAR_WATER, TERRAIN_TRANSLUCENT, TRIPWIRE, LIGHTNING, CLOUDS, WEATHER -> List.of();
        };
    }

    /**
     * Program kind that draws the batches of a sub kind. Like Iris, block models among entities and block entities
     * (falling blocks, pistons, tank fluids) take the block program: they draw before the deferred passes, whose output
     * packs read in their water program.
     */
    public static AvelProgramKind programKind(AvelGraphGeometry geometry, AvelProgramKind subKind) {
        if (geometry != AvelGraphGeometry.ENTITIES && geometry != AvelGraphGeometry.BLOCK_ENTITIES) return subKind;
        return switch (subKind) {
            case GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_WATER -> AvelProgramKind.GBUFFERS_BLOCK;
            default -> subKind;
        };
    }

    /** Draw kind the host picks a program kind for inside a scene draw, or null when the kind is no sub-program. */
    public static @Nullable AvelGraphDrawKind drawKind(AvelProgramKind kind) {
        switch (kind) {
            case GBUFFERS_ENTITIES: return AvelGraphDrawKind.ENTITY;
            case GBUFFERS_ENTITIES_TRANSLUCENT: return AvelGraphDrawKind.TRANSLUCENT_ENTITY;
            case GBUFFERS_ENTITIES_GLOWING: return AvelGraphDrawKind.GLOWING_ENTITY;
            case GBUFFERS_SPIDEREYES: return AvelGraphDrawKind.EYES;
            case GBUFFERS_ARMOR_GLINT: return AvelGraphDrawKind.GLINT;
            case GBUFFERS_ITEM: return AvelGraphDrawKind.ITEM;
            case GBUFFERS_TERRAIN_SOLID: return AvelGraphDrawKind.SOLID_BLOCK;
            case GBUFFERS_TERRAIN_CUTOUT: return AvelGraphDrawKind.CUTOUT_BLOCK;
            case GBUFFERS_TERRAIN_CUTOUT_MIP: return AvelGraphDrawKind.CUTOUT_MIPPED_BLOCK;
            case GBUFFERS_BLOCK_TRANSLUCENT: return AvelGraphDrawKind.TRANSLUCENT_BLOCK;
            case GBUFFERS_WATER: return AvelGraphDrawKind.WATER;
            case GBUFFERS_BEACONBEAM: return AvelGraphDrawKind.BEACON_BEAM;
            case GBUFFERS_HAND_WATER: return AvelGraphDrawKind.TRANSLUCENT_HAND;
            case GBUFFERS_BASIC: return AvelGraphDrawKind.BASIC;
            case GBUFFERS_TEXTURED: return AvelGraphDrawKind.TEXTURED;
            case GBUFFERS_TEXTURED_LIT: return AvelGraphDrawKind.TEXTURED_LIT;
            case GBUFFERS_PARTICLES: return AvelGraphDrawKind.OPAQUE_PARTICLE;
            default: return null;
        }
    }

    /** Program kind the main view draws a geometry class with; a far class's is the base kind of its addon programs. */
    public static AvelProgramKind sceneKind(AvelGraphGeometry geometry) {
        return switch (geometry) {
            case SKY -> AvelProgramKind.GBUFFERS_SKYBASIC;
            case CELESTIAL -> AvelProgramKind.GBUFFERS_SKYTEXTURED;
            case FAR_TERRAIN -> AvelProgramKind.GBUFFERS_TERRAIN;
            case FAR_WATER -> AvelProgramKind.GBUFFERS_WATER;
            case TERRAIN_SOLID -> AvelProgramKind.GBUFFERS_TERRAIN_SOLID;
            case TERRAIN_CUTOUT_MIPPED -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case TERRAIN_CUTOUT -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES;
            case BLOCK_ENTITIES -> AvelProgramKind.GBUFFERS_BLOCK;
            case LINES -> AvelProgramKind.GBUFFERS_LINE;
            case BASIC -> AvelProgramKind.GBUFFERS_BASIC;
            case DESTROY_OVERLAY -> AvelProgramKind.GBUFFERS_DAMAGEDBLOCK;
            case OPAQUE_PARTICLES, EARLY_PARTICLES -> AvelProgramKind.GBUFFERS_PARTICLES;
            case PARTICLES -> AvelProgramKind.GBUFFERS_PARTICLES_TRANSLUCENT;
            case HAND_SOLID -> AvelProgramKind.GBUFFERS_HAND;
            case TERRAIN_TRANSLUCENT, TRIPWIRE -> AvelProgramKind.GBUFFERS_WATER;
            case TRANSLUCENT_ENTITIES -> AvelProgramKind.GBUFFERS_ENTITIES_TRANSLUCENT;
            case LIGHTNING -> AvelProgramKind.GBUFFERS_LIGHTNING;
            case CLOUDS -> AvelProgramKind.GBUFFERS_CLOUDS;
            case WEATHER -> AvelProgramKind.GBUFFERS_WEATHER;
            case WORLD_BORDER -> AvelProgramKind.GBUFFERS_TEXTURED;
            case HAND_TRANSLUCENT -> AvelProgramKind.GBUFFERS_HAND_WATER;
        };
    }

    /**
     * Opaque geometry up to the solid hand, with the depth snapshots the runtime takes between host segments: the
     * opaque terrain depth on jittered frames before entities, the depth without hand before the hand and the depth
     * without translucents before the deferred passes.
     */
    private void addOpaqueScene() {
        AvelParticleOrdering particles = AvelParticleOrdering.resolve(this.pack.properties().flags(), hasDeferredDrawPrograms());
        addSceneDraws(AvelGraphGeometry.SKY, AvelGraphGeometry.CELESTIAL);
        addFarDraw(AvelGraphGeometry.FAR_TERRAIN);
        addSceneDraws(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT);
        this.nodes.add(depthCopy(OPAQUE_TERRAIN_DEPTH).withPin(IN_ORDER).withCondition(new AvelGraphCondition.Flag(JITTERED)));
        addSceneDraws(AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.DESTROY_OVERLAY, AvelGraphGeometry.LINES);
        if (particles != AvelParticleOrdering.AFTER) addSceneDraws(AvelGraphGeometry.OPAQUE_PARTICLES);
        if (particles == AvelParticleOrdering.BEFORE) addSceneDraws(AvelGraphGeometry.EARLY_PARTICLES);
        this.nodes.add(depthCopy(DEPTH_WITHOUT_HAND));
        addSceneDraws(AvelGraphGeometry.HAND_SOLID);
        this.nodes.add(depthCopy(DEPTH_WITHOUT_TRANSLUCENTS));
        this.particleOrdering = particles;
    }

    private void addTranslucentScene() {
        // Held translucent entities draw right after deferred, before translucent terrain (AvelPhaseHooks.finishOpaqueGeometry).
        addSceneDraws(AvelGraphGeometry.TRANSLUCENT_ENTITIES);
        addFarDraw(AvelGraphGeometry.FAR_WATER);
        addSceneDraws(AvelGraphGeometry.TERRAIN_TRANSLUCENT, AvelGraphGeometry.TRIPWIRE, AvelGraphGeometry.LIGHTNING);
        if (this.particleOrdering != AvelParticleOrdering.BEFORE) addSceneDraws(AvelGraphGeometry.PARTICLES);
        addSceneDraws(AvelGraphGeometry.CLOUDS, AvelGraphGeometry.WEATHER, AvelGraphGeometry.WORLD_BORDER, AvelGraphGeometry.HAND_TRANSLUCENT);
    }

    private boolean hasDeferredDrawPrograms() {
        for (Step step : this.groups.get(AvelProgramKind.DEFERRED)) {
            if (step.fullscreen() != null) return true;
        }
        return false;
    }

    /** Free copy of the main depth; it runs only when something samples the copy. */
    private static AvelGraphNode depthCopy(String target) {
        return AvelGraphNode.of("copy:" + target, AvelGraphWork.COPY, AvelGraphAccess.of(MAIN_DEPTH, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(target, AvelGraphUsage.COPY_TARGET));
    }

    private void addSceneDraws(AvelGraphGeometry... geometries) {
        for (AvelGraphGeometry geometry : geometries) this.nodes.add(sceneDraw(geometry, resolveDraw(classKind(geometry))));
    }

    /** A far class gets a node only with the pack's addon program; without one the sources draw as terrain. */
    private void addFarDraw(AvelGraphGeometry geometry) {
        AvelProgramSource source = farProgram(sceneKind(geometry));
        if (source != null) this.nodes.add(sceneDraw(geometry, source));
    }

    /** Scene draw of one class; without a pack program the host redirects its vanilla draw into the scene color. */
    private AvelGraphNode sceneDraw(AvelGraphGeometry geometry, @Nullable AvelProgramSource source) {
        String id = "gbuffers:" + geometry.name().toLowerCase(Locale.ROOT);
        AvelProgramKind kind = classKind(geometry);
        Set<AvelGraphAccess> accesses = new LinkedHashSet<>();
        AvelGraphShader shader = HOST_SHADER;
        AvelGraphRaster raster = AvelGraphRaster.SCENE;
        if (source == null) {
            accesses.add(AvelGraphAccess.color(SCENE_COLOR));
        } else {
            int[] drawBuffers = this.facts.drawBuffers(source);
            accesses.addAll(this.reads(source, 0));
            for (String target : targetIds(drawBuffers, false)) accesses.add(AvelGraphAccess.color(target));
            shader = shader(source, alphaTestVariant(source));
            raster = raster(source.name(), kind, drawBuffers, false, AvelGraphBlend.HOST, AvelGraphDepthTest.HOST);
        }
        // Without a program for the class the host still draws the kinds it picks by render type with the pack's programs.
        Map<AvelGraphDrawKind, AvelGraphSubDraw> subDraws = new EnumMap<>(AvelGraphDrawKind.class);
        for (AvelProgramKind subKind : subKinds(geometry)) {
            AvelProgramKind drawnKind = programKind(geometry, subKind);
            AvelProgramSource subProgram = asksForSubKinds(geometry) ? resolveDraw(drawnKind) : null;
            if (subProgram == null || subProgram.equals(source)) continue;
            int[] subBuffers = this.facts.drawBuffers(subProgram);
            accesses.addAll(this.reads(subProgram, 0));
            for (String target : targetIds(subBuffers, false)) accesses.add(AvelGraphAccess.color(target));
            AvelGraphRaster subRaster = raster(subProgram.name(), drawnKind, subBuffers, false, AvelGraphBlend.HOST, AvelGraphDepthTest.HOST);
            subDraws.put(drawKind(subKind), new AvelGraphSubDraw(shader(subProgram, alphaTestVariant(subProgram)), subRaster));
        }
        accesses.add(mainDepth(geometry));
        AvelGraphWork.SceneDraw work = new AvelGraphWork.SceneDraw(CAMERA, drawFilter(geometry), 0, Map.of(), shader, raster, subDraws);
        return node(id, work, accesses).withPin(IN_ORDER);
    }

    /** Iris has no segment for basic batches: the line draw takes them and draws them with its gbuffers_basic sub-draw. */
    private static AvelGraphDrawFilter drawFilter(AvelGraphGeometry geometry) {
        return geometry == AvelGraphGeometry.LINES ? AvelGraphDrawFilter.of(AvelGraphGeometry.LINES, AvelGraphGeometry.BASIC) : AvelGraphDrawFilter.of(geometry);
    }

    /** Program kind of the class's own batches; particles after deferred are translucent only under mixed ordering. */
    private AvelProgramKind classKind(AvelGraphGeometry geometry) {
        if (geometry == AvelGraphGeometry.PARTICLES && this.particleOrdering != AvelParticleOrdering.MIXED) return AvelProgramKind.GBUFFERS_PARTICLES;
        return sceneKind(geometry);
    }

    /** Mixed ordering draws opaque particles before deferred, so its particle class never asks for the opaque program. */
    private boolean asksForSubKinds(AvelGraphGeometry geometry) {
        return geometry != AvelGraphGeometry.PARTICLES || this.particleOrdering != AvelParticleOrdering.MIXED;
    }

    /** Vanilla draws weather with depth writes off outside Fabulous, so weather programs may sample the main depth. */
    private static AvelGraphAccess mainDepth(AvelGraphGeometry geometry) {
        return geometry == AvelGraphGeometry.WEATHER ? AvelGraphAccess.of(MAIN_DEPTH, AvelGraphUsage.DEPTH_READ) : AvelGraphAccess.depth(MAIN_DEPTH);
    }

    /** Variant naming the {@code alphaTest.<program>} directive, which the runtime compiles into the program. */
    private String alphaTestVariant(AvelProgramSource source) {
        String directive = this.pack.properties().renderTargets().get(ALPHA_TEST_PREFIX + source.name());
        return directive == null ? "" : ALPHA_TEST_PREFIX + directive.trim();
    }

    /**
     * Final group: its computes, then the final program into the output, unblended and unscaled, or a copy of
     * the scene color for a pack without one.
     */
    private void addFinal() {
        int groupStart = this.nodes.size();
        addGroup(AvelProgramKind.FINAL, AvelStage.FINAL, AvelGraphCondition.ALWAYS);
        AvelProgramSource finalProgram = null;
        for (Step step : this.groups.get(AvelProgramKind.FINAL)) {
            if (step.fullscreen() != null) finalProgram = step.fullscreen();
        }
        if (finalProgram == null) {
            this.nodes.add(AvelGraphNode.of(FINAL_PASS, AvelGraphWork.COPY, AvelGraphAccess.of(SCENE_COLOR, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(OUTPUT, AvelGraphUsage.COPY_TARGET)).withPin(IN_ORDER));
        } else {
            Set<AvelGraphAccess> accesses = new LinkedHashSet<>(this.reads(finalProgram, this.writtenColorBuffers));
            accesses.add(AvelGraphAccess.color(OUTPUT));
            AvelGraphWork.Fullscreen work = new AvelGraphWork.Fullscreen(shader(finalProgram, ""), AvelGraphRaster.SCREEN, AvelGraphViewport.FULL, false);
            this.nodes.add(node(finalProgram.name(), work, accesses).withPin(IN_ORDER));
        }
        // Mod passes name the final pass by the runtime's fixed name, whatever program draws it.
        String finalNode = this.nodes.get(this.nodes.size() - 1).id();
        this.stages.put(AvelStage.FINAL, new AvelPassStages.Stage(null, nodeIds(groupStart), List.of(new AvelPassStages.Step(FINAL_PASS, finalNode, finalNode))));
    }

    /**
     * Raster state of a pack program: its {@code blend.<program>} directive, or the default of its kind, and the
     * per-buffer blends of the attachments it writes.
     *
     * @param unsetBlend blend of attachments the program sets nothing for: the host's for scene draws, off for passes
     */
    private AvelGraphRaster raster(String stem, AvelProgramKind kind, int[] drawBuffers, boolean isShadow, AvelGraphBlend unsetBlend, AvelGraphDepthTest depthTest) {
        AvelPassDirectives.Blend programBlend = this.passes.programBlend(stem, kind);
        AvelGraphBlend blend = programBlend == null ? unsetBlend : blend(programBlend);
        Map<String, AvelGraphBlend> blendByResource = new LinkedHashMap<>();
        AvelPassDirectives.Blend[] attachmentBlends = this.passes.attachmentBlends(stem, drawBuffers);
        if (attachmentBlends != null) {
            for (int attachment = 0; attachment < drawBuffers.length; attachment++) {
                if (attachmentBlends[attachment] != null) blendByResource.put(targetId(drawBuffers[attachment], isShadow), blend(attachmentBlends[attachment]));
            }
        }
        return new AvelGraphRaster(blend, blendByResource, depthTest);
    }

    private static AvelGraphBlend blend(AvelPassDirectives.Blend blend) {
        if (!blend.isEnabled()) return AvelGraphBlend.OFF;
        return new AvelGraphBlend(factor(blend.srcRgb()), factor(blend.dstRgb()), factor(blend.srcAlpha()), factor(blend.dstAlpha()));
    }

    private static AvelGraphBlend.Factor factor(AvelPassDirectives.Factor factor) {
        return AvelGraphBlend.Factor.valueOf(factor.name());
    }

    private static List<String> targetIds(int[] buffers, boolean isShadow) {
        List<String> ids = new ArrayList<>(buffers.length);
        for (int buffer : buffers) {
            String id = targetId(buffer, isShadow);
            if (!ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    private static String targetId(int buffer, boolean isShadow) {
        return isShadow ? shadowColor(buffer) : colorTarget(buffer);
    }

    private static AvelGraphNode node(String id, AvelGraphWork work, Set<AvelGraphAccess> accesses) {
        return new AvelGraphNode(id, work, List.copyOf(accesses), AvelGraphCondition.ALWAYS, AvelGraphPin.FREE, true);
    }

    private void add(AvelGraphNode node, AvelGraphCondition condition) {
        this.nodes.add(node.withCondition(condition));
    }

    /** A shadow target clears on every shadow frame unless the shadow scene restores it. */
    private static AvelGraphClear shadowClear(String id, AvelGraphClear clear, Set<String> sceneTargets) {
        return new AvelGraphClear.When(new AvelGraphCondition.Flag(sceneTargets.contains(id) ? SHADOW_REDRAW : SHADOW_FRAME), clear);
    }

    private List<AvelGraphResource> resources() {
        List<AvelGraphResource> resources = new ArrayList<>();
        resources.add(AvelGraphResource.Texture.of(OUTPUT, OUTPUT_FORMAT, AvelGraphSize.SCREEN).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP));
        resources.add(AvelGraphResource.Texture.of(MAIN_DEPTH, DEPTH_FORMAT, AvelGraphSize.RENDER).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP));
        for (String copy : List.of(DEPTH_WITHOUT_TRANSLUCENTS, DEPTH_WITHOUT_HAND, OPAQUE_TERRAIN_DEPTH)) resources.add(AvelGraphResource.Texture.of(copy, DEPTH_FORMAT, AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE));
        for (int index = 0; index < COLOR_TARGETS; index++) resources.add(colorTargetResource(index));
        Set<String> sceneTargets = AvelHostGraphIds.shadowSceneTargets(this.nodes);
        for (int index = 0; index < SHADOW_DEPTHS; index++) {
            // Only the opaque depth is cleared to far; the other depth is a copy of it.
            AvelGraphClear clear = index == 0 ? shadowClear(shadowDepth(index), new AvelGraphClear.Depth(1.0f), sceneTargets) : AvelGraphClear.KEEP;
            resources.add(texture(shadowDepth(index), this.facts.shadowDepth(index), false).withFormat(DEPTH_FORMAT).withClear(clear));
        }
        for (int index = 0; index < SHADOW_COLOR_TARGETS; index++) {
            AvelIrisRuntimeFacts.AvelIrisTarget target = this.facts.shadowColor(index);
            AvelGraphClear clear = target.clears() ? shadowClear(shadowColor(index), target.clearColor(), sceneTargets) : AvelGraphClear.KEEP;
            resources.add(texture(shadowColor(index), target, false).withClear(clear));
        }
        for (AvelGraphResource.Texture image : this.facts.images()) {
            boolean isShadowStored = sceneTargets.contains(image.id()) && !(image.clear() instanceof AvelGraphClear.Keep);
            resources.add(isShadowStored ? image.withClear(new AvelGraphClear.When(new AvelGraphCondition.Flag(SHADOW_REDRAW), image.clear())) : image);
        }
        for (AvelPassDirectives.BufferObject buffer : this.passes.bufferObjects().values()) resources.add(bufferResource(buffer));
        return resources;
    }

    private AvelGraphResource colorTargetResource(int index) {
        AvelIrisRuntimeFacts.AvelIrisTarget target = this.facts.colorTarget(index);
        AvelGraphClear clear = AvelGraphClear.KEEP;
        if (target.clears()) clear = index == 0 && !target.hasExplicitClearColor() ? AvelGraphClear.FOG : target.clearColor();
        return texture(colorTarget(index), target, this.mipmappedColorTargets.get(index)).withClear(clear);
    }

    /**
     * Texture of a target. A chain the settings ask for samples between levels with the filter of the base sampler; one
     * a pass requests is read by the accesses that follow its mipmap node.
     */
    private static AvelGraphResource.Texture texture(String id, AvelIrisRuntimeFacts.AvelIrisTarget target, boolean isRequestedMipmapped) {
        AvelGraphSampler sampler = target.sampler();
        if (target.isMipmapped()) sampler = new AvelGraphSampler(sampler.filter(), sampler.filter() == AvelGraphSampler.Filter.LINEAR ? AvelGraphSampler.MipFilter.LINEAR : AvelGraphSampler.MipFilter.NEAREST, sampler.wrap());
        return AvelGraphResource.Texture.of(id, target.format(), target.size()).withMipLevels(target.isMipmapped() || isRequestedMipmapped ? 0 : 1).withSampler(sampler);
    }

    /** Storage buffer zeroed once at allocation; a relative one holds its size in bytes per scaled pixel. */
    private static AvelGraphResource bufferResource(AvelPassDirectives.BufferObject buffer) {
        String id = bufferObject(buffer.index());
        if (buffer.isRelative()) return AvelGraphResource.Buffer.of(id, buffer.size(), new AvelGraphSize.Scaled(buffer.scaleX(), buffer.scaleY(), AvelGraphSize.Rounding.DOWN));
        return AvelGraphResource.Buffer.of(id, buffer.size(), new AvelGraphSize.Fixed(1, 1, 1));
    }

    /** One pass step: the compute chain of a program id, then its fullscreen program. */
    private record Step(String name, List<AvelProgramSource> computes, AvelProgramSource fullscreen) {
    }
}
