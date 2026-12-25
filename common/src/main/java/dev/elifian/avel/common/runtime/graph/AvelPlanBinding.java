package dev.elifian.avel.common.runtime.graph;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphSampler;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSubDraw;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanAccess;
import dev.elifian.avel.common.graph.AvelPlanAttachment;
import dev.elifian.avel.common.graph.AvelPlanSegment;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.runtime.program.AvelGraphProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramVariant;
import dev.elifian.avel.common.runtime.program.AvelSlotDeclaration;
import dev.elifian.avel.common.runtime.texture.target.AvelGraphTextures;
import dev.elifian.avel.common.shader.host.AvelHostTexture;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBindings;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuBlend;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCompare;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuRenderState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSamplerDescriptor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuSamplerObject;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTextureFormat;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

/**
 * The {@link AvelBoundPlan} of the runtime. Programs, effects and scene sources are looked up when it is built; slot
 * tables, attachment orders and render states of each program variant are built on the first request for that
 * variant and kept, so a frame after warmup only reads arrays.
 *
 * <p>Slot names resolve in this order: a resource the step accesses, the host's batch albedo for scene draws, a fixed
 * resource, a per-frame resource. A name that resolves to nothing is reported once and left unbound.
 */
public final class AvelPlanBinding implements AvelBoundPlan {
    private static final int NONE = -1;
    private static final int UNIT_SPACES = 5;
    private static final int TEXTURE_UNITS = 0;
    private static final int IMAGE_UNITS = 1;
    private static final int STORAGE_BINDINGS = 2;
    private static final int UNIFORM_BINDINGS = 3;
    private static final int FEEDBACK_BINDINGS = 4;

    private final AvelFramePlan plan;
    private final AvelGraphTextures textures;
    private final AvelFrameResources frameResources;
    /** Programs of the scene draws, taken with the plan: the registry may already hold the next plan's under the same ids. */
    private final Map<AvelGraphShader, AvelGraphProgram> scenePrograms = new HashMap<>();
    private final ChaosGpuExecutor executor;
    private final Consumer<String> problems;
    private final @Nullable AvelPlanStep.Run[] runs;
    private final @Nullable AvelGraphProgram[] passPrograms;
    private final @Nullable PassVariant[][] passVariants;
    private final @Nullable AvelGraphEffect[] effects;
    private final @Nullable AvelSceneSource[] sceneSources;
    private final boolean[] isShadowStep;
    private final Entry[][] segmentTables = new Entry[AvelGraphAnchor.values().length][];
    private final @Nullable Entry[][] stepTables;
    private final Map<ChaosGpuSamplerDescriptor, ChaosGpuSamplerObject> samplers = new HashMap<>();
    private final Set<String> reported = new HashSet<>();

    /**
     * @param views views of the pipeline the plan was compiled from; a scene step into a shadow view asks programs for
     *     their shadow variants
     * @param programs program registry; keeps the programs open while this binding draws them
     * @param problems receives one message per unresolved name or failed variant
     * @throws IllegalStateException when an {@code External} step's effect or a scene step's view has nothing registered
     */
    public AvelPlanBinding(AvelFramePlan plan, List<AvelGraphView> views, AvelGraphTextures textures, AvelFrameResources frameResources, Function<AvelGraphShader, AvelGraphProgram> programs, AvelGraphEffects registry, ChaosGpuExecutor executor, Consumer<String> problems) {
        this.plan = plan;
        this.textures = textures;
        this.frameResources = frameResources;
        this.executor = executor;
        this.problems = problems;
        int stepCount = plan.steps().size();
        this.runs = new AvelPlanStep.Run[stepCount];
        this.passPrograms = new AvelGraphProgram[stepCount];
        this.passVariants = new PassVariant[stepCount][];
        this.effects = new AvelGraphEffect[stepCount];
        this.sceneSources = new AvelSceneSource[stepCount];
        this.isShadowStep = new boolean[stepCount];
        this.stepTables = new Entry[stepCount][];
        Arrays.fill(this.segmentTables, new Entry[0]);
        Set<String> shadowViews = new HashSet<>();
        for (AvelGraphView view : views) {
            if (view instanceof AvelGraphView.Shadow) shadowViews.add(view.id());
        }
        for (int step = 0; step < stepCount; step++) {
            if (!(plan.steps().get(step) instanceof AvelPlanStep.Run run)) continue;
            this.runs[step] = run;
            AvelGraphWork work = run.node().work();
            if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
                this.passPrograms[step] = programs.apply(fullscreen.shader());
            } else if (work instanceof AvelGraphWork.Compute compute) {
                this.passPrograms[step] = programs.apply(compute.shader());
            } else if (work instanceof AvelGraphWork.External external) {
                this.effects[step] = required(registry.effect(external.effect()), "effect", external.effect());
            } else if (work instanceof AvelGraphWork.SceneDraw scene) {
                this.isShadowStep[step] = shadowViews.contains(scene.view());
                for (AvelGraphGeometry geometry : scene.filter().geometry()) this.scenePrograms.computeIfAbsent(scene.shaderFor(geometry), programs);
                for (AvelGraphSubDraw subDraw : scene.subDraws().values()) this.scenePrograms.computeIfAbsent(subDraw.shader(), programs);
                if (!isMember(step)) this.sceneSources[step] = required(registry.sceneSource(scene.view()), "scene source for view", scene.view());
            }
        }
    }

    @Override
    public AvelFramePlan plan() {
        return this.plan;
    }

    @Override
    public AvelSlotTable slots(int step, int elementSet) {
        return passVariant(step, elementSet).slots;
    }

    @Override
    public @Nullable AvelDrawBinding segmentDraw(AvelGraphAnchor anchor, AvelDrawKey key, int elementSet) {
        Entry[] table = this.segmentTables[anchor.ordinal()];
        if (table.length <= key.slot()) {
            table = Arrays.copyOf(table, AvelDrawKey.count());
            this.segmentTables[anchor.ordinal()] = table;
        }
        Entry entry = table[key.slot()];
        if (entry == null) {
            AvelPlanSegment segment = this.plan.segment(anchor);
            entry = entry(memberDrawing(segment.first(), segment.end(), key.geometry()), key);
            table[key.slot()] = entry;
        }
        return entry.ready(elementSet);
    }

    @Override
    public @Nullable AvelDrawBinding stepDraw(int step, AvelDrawKey key, int elementSet) {
        Entry[] table = this.stepTables[step];
        if (table == null || table.length <= key.slot()) {
            table = table == null ? new Entry[AvelDrawKey.count()] : Arrays.copyOf(table, AvelDrawKey.count());
            this.stepTables[step] = table;
        }
        Entry entry = table[key.slot()];
        if (entry == null) {
            entry = entry(memberDrawing(step, step + 1, key.geometry()), key);
            table[key.slot()] = entry;
        }
        return entry.ready(elementSet);
    }

    @Override
    public AvelGraphEffect effect(int step) {
        return this.effects[step];
    }

    @Override
    public AvelSceneSource sceneSource(int step) {
        return this.sceneSources[step];
    }

    @Override
    public void close() {
        for (ChaosGpuSamplerObject sampler : this.samplers.values()) sampler.close();
        this.samplers.clear();
    }

    /**
     * Returns the prepared variant of a {@code Fullscreen} or {@code Compute} step for the element set. The lifecycle
     * hands out only element sets whose variants have linked, so the throw is left to a failed variant, until the plan
     * that disables its node swaps in.
     */
    PassVariant passVariant(int step, int elementSet) {
        PassVariant[] variants = this.passVariants[step];
        if (variants == null || variants.length <= elementSet) {
            variants = variants == null ? new PassVariant[elementSet + 1] : Arrays.copyOf(variants, elementSet + 1);
            this.passVariants[step] = variants;
        }
        PassVariant variant = variants[elementSet];
        if (variant == null) {
            AvelGraphProgram program = this.passPrograms[step];
            AvelProgramVariant polled = program.pass(elementSet);
            if (!(polled instanceof AvelProgramVariant.Linked linked)) throw new IllegalStateException("Program " + program.shader().program() + " of step " + this.runs[step].node().id() + " has no linked pass variant: " + polled);
            variant = new PassVariant(this.runs[step], linked, table(this.runs[step], linked.slots(), 0, null));
            variants[elementSet] = variant;
        }
        return variant;
    }

    /** Returns the first scene step in [first, end) whose draw filter holds geometry, or -1. */
    private int memberDrawing(int first, int end, AvelGraphGeometry geometry) {
        for (int step = first; step < end; step++) {
            AvelPlanStep.Run run = this.runs[step];
            if (run != null && run.node().work() instanceof AvelGraphWork.SceneDraw scene && scene.filter().geometry().contains(geometry)) return step;
        }
        return NONE;
    }

    private Entry entry(int step, AvelDrawKey key) {
        if (step == NONE) return new Entry(NONE, key, null, AvelGraphRaster.SCENE, false);
        AvelGraphWork.SceneDraw scene = (AvelGraphWork.SceneDraw) this.runs[step].node().work();
        return new Entry(step, key, this.scenePrograms.get(scene.shaderFor(key.geometry(), key.drawKind())), scene.rasterFor(key.drawKind()), this.isShadowStep[step]);
    }

    private boolean isMember(int step) {
        for (AvelGraphAnchor anchor : AvelGraphAnchor.values()) {
            if (this.plan.segment(anchor).contains(step)) return true;
        }
        return false;
    }

    /** Builds the slot table of a variant's declarations for a step; key is the drawn class for scene draws. */
    private AvelSlotTable table(AvelPlanStep.Run run, List<AvelSlotDeclaration> declarations, int reservedTextureUnits, @Nullable AvelDrawKey key) {
        int size = declarations.size();
        ChaosGpuBindings.Kind[] kinds = new ChaosGpuBindings.Kind[size];
        int[] bindings = new int[size];
        int[] uniforms = new int[size];
        AvelSlotTable.Source[] sources = new AvelSlotTable.Source[size];
        int[] indices = new int[size];
        ChaosGpuSamplerObject[] slotSamplers = new ChaosGpuSamplerObject[size];
        boolean[] writes = new boolean[size];
        ChaosGpuTextureFormat[] formats = new ChaosGpuTextureFormat[size];
        long[] usedUnits = new long[UNIT_SPACES];
        usedUnits[TEXTURE_UNITS] = reservedTextureUnits;
        for (AvelSlotDeclaration declaration : declarations) {
            if (declaration.binding() != AvelSlotDeclaration.ASSIGNED) usedUnits[unitSpace(declaration.kind())] |= 1L << declaration.binding();
        }
        int count = 0;
        for (AvelSlotDeclaration declaration : declarations) {
            if (!resolve(run, declaration, key, sources, indices, count)) continue;
            formats[count] = imageFormat(run, declaration, sources[count], indices[count]);
            if (declaration.kind() == ChaosGpuBindings.Kind.IMAGE && formats[count] == null) {
                report("Node " + run.node().id() + " binds " + declaration.name() + " as an image of unknown format");
                continue;
            }
            int space = unitSpace(declaration.kind());
            int binding = declaration.binding();
            if (binding == AvelSlotDeclaration.ASSIGNED) {
                binding = Long.numberOfTrailingZeros(~usedUnits[space]);
                usedUnits[space] |= 1L << binding;
            }
            kinds[count] = declaration.kind();
            bindings[count] = binding;
            uniforms[count] = declaration.binding() == AvelSlotDeclaration.ASSIGNED ? declaration.uniform() : NONE;
            slotSamplers[count] = space == TEXTURE_UNITS ? sampler(run, declaration, sources[count], indices[count]) : null;
            writes[count] = declaration.writes();
            count++;
        }
        return new AvelSlotTable(Arrays.copyOf(kinds, count), Arrays.copyOf(bindings, count), Arrays.copyOf(uniforms, count), Arrays.copyOf(sources, count), Arrays.copyOf(indices, count), Arrays.copyOf(slotSamplers, count), Arrays.copyOf(writes, count), Arrays.copyOf(formats, count));
    }

    /** Fills the source and index of slot at from the declaration's name; false when the name resolves to nothing. */
    private boolean resolve(AvelPlanStep.Run run, AvelSlotDeclaration declaration, @Nullable AvelDrawKey key, AvelSlotTable.Source[] sources, int[] indices, int slot) {
        String name = declaration.name();
        List<AvelPlanAccess> accesses = run.accesses();
        for (int i = 0; i < accesses.size(); i++) {
            AvelPlanAccess access = accesses.get(i);
            if (access.binding().equals(name) && access.age() == declaration.age() && access.usage().isBinding()) {
                sources[slot] = AvelSlotTable.Source.PLAN;
                indices[slot] = i;
                return true;
            }
        }
        if (this.plan.resourceIndex(name) >= 0) {
            report("Node " + run.node().id() + " binds " + name + " without declaring a shader access to it");
            return false;
        }
        if (key != null && name.equals(AvelHostTexture.GTEXTURE.slName())) {
            if (key.hasUv0()) {
                sources[slot] = AvelSlotTable.Source.BATCH;
                indices[slot] = AvelSlotTable.BatchTexture.ALBEDO.ordinal();
                return true;
            }
            int white = this.frameResources.fixedIndex(AvelFrameResources.WHITE);
            if (white < 0) throw new IllegalStateException("Geometry without texture coordinates needs the fixed resource " + AvelFrameResources.WHITE);
            sources[slot] = AvelSlotTable.Source.FIXED;
            indices[slot] = white;
            return true;
        }
        if (key != null && this.frameResources.materialMaps() != null && (name.equals(AvelHostTexture.NORMALS.slName()) || name.equals(AvelHostTexture.SPECULAR.slName()))) {
            boolean isNormals = name.equals(AvelHostTexture.NORMALS.slName());
            sources[slot] = AvelSlotTable.Source.BATCH;
            indices[slot] = (isNormals ? AvelSlotTable.BatchTexture.NORMALS : AvelSlotTable.BatchTexture.SPECULAR).ordinal();
            return true;
        }
        if (name.startsWith(AvelSlotTable.SHADER_TEXTURE_PREFIX)) {
            sources[slot] = AvelSlotTable.Source.SHADER_TEXTURE;
            indices[slot] = Integer.parseInt(name.substring(AvelSlotTable.SHADER_TEXTURE_PREFIX.length()));
            return true;
        }
        int fixed = this.frameResources.fixedIndex(name);
        if (fixed >= 0) {
            sources[slot] = AvelSlotTable.Source.FIXED;
            indices[slot] = fixed;
            return true;
        }
        int frame = this.frameResources.frameIndex(name);
        if (frame >= 0) {
            sources[slot] = AvelSlotTable.Source.FRAME;
            indices[slot] = frame;
            return true;
        }
        report("Node " + run.node().id() + " binds " + name + ", which is neither a resource nor a host texture");
        return false;
    }

    /** Format of an image slot: the declared one, else that of the plan texture the slot names. */
    private @Nullable ChaosGpuTextureFormat imageFormat(AvelPlanStep.Run run, AvelSlotDeclaration declaration, AvelSlotTable.Source source, int index) {
        if (declaration.kind() != ChaosGpuBindings.Kind.IMAGE || declaration.format() != null || source != AvelSlotTable.Source.PLAN) return declaration.format();
        return this.textures.format(run.accesses().get(index).resource());
    }

    /** Sampler object of a texture slot: the resource's sampler, nearest for integer formats, compare for shadow samplers. */
    private @Nullable ChaosGpuSamplerObject sampler(AvelPlanStep.Run run, AvelSlotDeclaration declaration, AvelSlotTable.Source source, int index) {
        ChaosGpuSamplerDescriptor descriptor = null;
        if (source == AvelSlotTable.Source.PLAN) {
            AvelPlanAccess access = run.accesses().get(index);
            int resource = access.resource();
            if (this.plan.resources().get(resource).definition() instanceof AvelGraphResource.Texture texture) {
                ChaosGpuTextureFormat format = this.textures.format(resource);
                descriptor = descriptor(texture.sampler(), access.isMipmapped(), format != null && format.isInteger());
            }
        }
        if (declaration.isDepthCompare()) descriptor = (descriptor == null ? ChaosGpuSamplerDescriptor.LINEAR_CLAMP : descriptor).withCompare(ChaosGpuCompare.LESS_EQUAL);
        if (descriptor == null) return null;
        return this.samplers.computeIfAbsent(descriptor, this.executor::createSampler);
    }

    private void report(String problem) {
        if (this.reported.add(problem)) this.problems.accept(problem);
    }

    private static <T> T required(@Nullable T registered, String what, String id) {
        if (registered == null) throw new IllegalStateException("No " + what + " " + id + " is registered");
        return registered;
    }

    private static int unitSpace(ChaosGpuBindings.Kind kind) {
        return switch (kind) {
            case IMAGE -> IMAGE_UNITS;
            case STORAGE -> STORAGE_BINDINGS;
            case UNIFORM -> UNIFORM_BINDINGS;
            case FEEDBACK -> FEEDBACK_BINDINGS;
            case TEXTURE_BUFFER, TEXTURE_1D, TEXTURE_2D, TEXTURE_3D, TEXTURE_2D_ARRAY, TEXTURE_CUBE, SAMPLER -> TEXTURE_UNITS;
        };
    }

    private static ChaosGpuSamplerDescriptor descriptor(AvelGraphSampler sampler, boolean isMipmapped, boolean isInteger) {
        ChaosGpuSamplerDescriptor.Filter filter = isInteger || sampler.filter() == AvelGraphSampler.Filter.NEAREST ? ChaosGpuSamplerDescriptor.Filter.NEAREST : ChaosGpuSamplerDescriptor.Filter.LINEAR;
        ChaosGpuSamplerDescriptor.Wrap wrap = sampler.wrap() == AvelGraphSampler.Wrap.REPEAT ? ChaosGpuSamplerDescriptor.Wrap.REPEAT : ChaosGpuSamplerDescriptor.Wrap.CLAMP_TO_EDGE;
        ChaosGpuSamplerDescriptor.MipmapMode mipmaps = switch (sampler.mipFilter()) {
            case NONE -> isMipmapped ? mipmapsLike(filter) : ChaosGpuSamplerDescriptor.MipmapMode.NONE;
            case NEAREST -> ChaosGpuSamplerDescriptor.MipmapMode.NEAREST;
            case LINEAR -> isInteger ? ChaosGpuSamplerDescriptor.MipmapMode.NEAREST : ChaosGpuSamplerDescriptor.MipmapMode.LINEAR;
        };
        return ChaosGpuSamplerDescriptor.of(filter, wrap).withMipmaps(mipmaps);
    }

    private static ChaosGpuSamplerDescriptor.MipmapMode mipmapsLike(ChaosGpuSamplerDescriptor.Filter filter) {
        return filter == ChaosGpuSamplerDescriptor.Filter.LINEAR ? ChaosGpuSamplerDescriptor.MipmapMode.LINEAR : ChaosGpuSamplerDescriptor.MipmapMode.NEAREST;
    }

    /** Positions in the step's attachments of the variant's color outputs, in output order. */
    private static int[] colorAttachments(AvelPlanStep.Run run, AvelProgramVariant.Linked variant) {
        List<String> outputs = variant.colorOutputs();
        int[] positions = new int[outputs.size()];
        for (int output = 0; output < outputs.size(); output++) {
            positions[output] = attachmentOf(run, outputs.get(output));
            if (positions[output] == NONE) throw new IllegalStateException("Node " + run.node().id() + " draws to " + outputs.get(output) + " without attaching it");
        }
        return positions;
    }

    private static int attachmentOf(AvelPlanStep.Run run, String output) {
        List<AvelPlanAttachment> attachments = run.attachments();
        for (int i = 0; i < attachments.size(); i++) {
            if (attachments.get(i).access().binding().equals(output) && attachments.get(i).access().usage() == AvelGraphUsage.COLOR_ATTACHMENT) return i;
        }
        return NONE;
    }

    private static int depthAttachment(AvelPlanStep.Run run) {
        List<AvelPlanAttachment> attachments = run.attachments();
        for (int i = 0; i < attachments.size(); i++) {
            AvelGraphUsage usage = attachments.get(i).access().usage();
            if (usage == AvelGraphUsage.DEPTH_ATTACHMENT || usage == AvelGraphUsage.DEPTH_READ) return i;
        }
        return NONE;
    }

    private static ChaosGpuBlend blend(AvelGraphBlend blend) {
        if (!blend.isEnabled()) return ChaosGpuBlend.OFF;
        return new ChaosGpuBlend(factor(blend.sourceColor()), factor(blend.destinationColor()), factor(blend.sourceAlpha()), factor(blend.destinationAlpha()));
    }

    private static ChaosGpuBlend.Factor factor(AvelGraphBlend.Factor factor) {
        return ChaosGpuBlend.Factor.valueOf(factor.name());
    }

    /**
     * Fixed-function state of a draw node with its attachments in variant order; viewport and scissor are left to the
     * recorder. Host blend and depth entries are skipped, so the batch's own state stays.
     */
    private ChaosGpuRenderState renderState(AvelPlanStep.Run run, AvelGraphRaster raster, int[] colors, int depth) {
        ChaosGpuRenderState state = ChaosGpuRenderState.create().colorWrite(true);
        AvelGraphDepthTest depthTest = raster.depthTest();
        if (!depthTest.isHost()) {
            boolean hasDepth = depth != NONE;
            state.depthTest(hasDepth ? ChaosGpuCompare.valueOf(depthTest.compare().name()) : ChaosGpuCompare.ALWAYS).depthWrite(hasDepth && depthTest.writes());
        }
        if (!raster.blend().isHost()) state.blend(blend(raster.blend()));
        if (raster.blendByResource().isEmpty() || !this.executor.supports(ChaosGpuFeature.PER_ATTACHMENT_BLEND)) return state;
        for (int output = 0; output < colors.length; output++) {
            String resource = this.plan.resources().get(run.attachments().get(colors[output]).access().resource()).id();
            AvelGraphBlend blend = raster.blendFor(resource);
            if (!blend.equals(raster.blend())) state.blend(output, blend(blend));
        }
        return state;
    }

    /** Linked variant of a {@code Fullscreen} or {@code Compute} step with everything the recorder needs to run it. */
    final class PassVariant {
        final AvelProgramVariant.Linked variant;
        final AvelSlotTable slots;
        final int[] colorAttachments;
        final int depthAttachment;
        /** Fullscreen state with blends, depth and cull set; the recorder writes viewport and scissor before each draw. */
        final @Nullable ChaosGpuRenderState renderState;

        PassVariant(AvelPlanStep.Run run, AvelProgramVariant.Linked variant, AvelSlotTable slots) {
            this.variant = variant;
            this.slots = slots;
            if (run.node().work() instanceof AvelGraphWork.Fullscreen fullscreen) {
                this.colorAttachments = colorAttachments(run, variant);
                this.depthAttachment = depthAttachment(run);
                this.renderState = renderState(run, fullscreen.raster(), this.colorAttachments, this.depthAttachment).cullMode(ChaosGpuRenderState.CullMode.NONE);
            } else {
                this.colorAttachments = new int[0];
                this.depthAttachment = NONE;
                this.renderState = null;
            }
        }
    }

    /** Scene table entry: the program of the member drawing one key's class, with a prepared variant per element set. */
    private final class Entry implements AvelDrawBinding {
        private final int step;
        private final AvelDrawKey key;
        private final @Nullable AvelGraphProgram program;
        private final AvelGraphRaster raster;
        private final boolean isShadow;
        /** What the program answered last; another answer comes when it links, fails or the family injections switch. */
        private @Nullable AvelProgramVariant[] answers = new AvelProgramVariant[1];
        private AvelProgramVariant.@Nullable Linked[] variants = new AvelProgramVariant.Linked[1];
        private @Nullable AvelSlotTable[] slots = new AvelSlotTable[1];
        private int[][] colors = new int[1][];
        private int[] depths = new int[1];
        private @Nullable ChaosGpuRenderState[] states = new ChaosGpuRenderState[1];
        private int set;

        Entry(int step, AvelDrawKey key, @Nullable AvelGraphProgram program, AvelGraphRaster raster, boolean isShadow) {
            this.step = step;
            this.key = key;
            this.program = program;
            this.raster = raster;
            this.isShadow = isShadow;
        }

        /**
         * Returns this entry once the variant of the set is linked and prepared, or null while compiling or failed. The
         * variant drawn last stays while the one of newly switched injections compiles.
         */
        @Nullable Entry ready(int elementSet) {
            if (this.program == null) return null;
            if (this.variants.length <= elementSet) grow(elementSet + 1);
            AvelProgramVariant answer = this.program.draw(this.key, elementSet, this.isShadow);
            if (answer != null && answer != this.answers[elementSet]) {
                this.answers[elementSet] = answer;
                this.variants[elementSet] = prepare(answer, elementSet);
            }
            if (this.variants[elementSet] == null) return null;
            this.set = elementSet;
            return this;
        }

        /** Builds the slots and state of a linked variant; null, reported, for one that failed or does not fit the node. */
        private AvelProgramVariant.@Nullable Linked prepare(AvelProgramVariant answer, int elementSet) {
            if (answer instanceof AvelProgramVariant.Failed failed) {
                report("Program " + failed.program() + " for " + this.key.geometry() + " failed: " + failed.reason());
                return null;
            }
            AvelProgramVariant.Linked linked = (AvelProgramVariant.Linked) answer;
            AvelPlanStep.Run run = AvelPlanBinding.this.runs[this.step];
            for (String output : linked.colorOutputs()) {
                if (AvelPlanBinding.attachmentOf(run, output) != NONE) continue;
                report("Program for " + this.key.geometry() + " draws to " + output + ", which " + run.node().id() + " does not attach");
                return null;
            }
            this.slots[elementSet] = table(run, linked.slots(), this.key.layout().callerTextureUnits(), this.key);
            this.colors[elementSet] = AvelPlanBinding.colorAttachments(run, linked);
            this.depths[elementSet] = AvelPlanBinding.depthAttachment(run);
            this.states[elementSet] = AvelPlanBinding.this.renderState(run, this.raster, this.colors[elementSet], this.depths[elementSet]);
            return linked;
        }

        private void grow(int size) {
            this.answers = Arrays.copyOf(this.answers, size);
            this.variants = Arrays.copyOf(this.variants, size);
            this.slots = Arrays.copyOf(this.slots, size);
            this.colors = Arrays.copyOf(this.colors, size);
            this.depths = Arrays.copyOf(this.depths, size);
            this.states = Arrays.copyOf(this.states, size);
        }

        @Override
        public AvelGraphGeometry geometry() {
            return this.key.geometry();
        }

        @Override
        public int step() {
            return this.step;
        }

        @Override
        public ChaosGpuPipeline pipeline() {
            return this.variants[this.set].pipeline();
        }

        @Override
        public AvelSlotTable slots() {
            return this.slots[this.set];
        }

        @Override
        public AvelGraphRaster raster() {
            return this.raster;
        }

        @Override
        public ChaosGpuRenderState renderState() {
            return this.states[this.set];
        }

        @Override
        public int[] colorAttachments() {
            return this.colors[this.set];
        }

        @Override
        public int depthAttachment() {
            return this.depths[this.set];
        }
    }
}
