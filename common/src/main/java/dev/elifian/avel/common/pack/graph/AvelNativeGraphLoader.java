package dev.elifian.avel.common.pack.graph;

import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.CAMERA;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_FORMAT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_WITHOUT_HAND;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.DEPTH_WITHOUT_TRANSLUCENTS;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.MAIN_DEPTH;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.OUTPUT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.OUTPUT_FORMAT;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SETUP_FRAME;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_DEPTH;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_DEPTH_WITHOUT_TRANSLUCENTS;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_FRAME;
import static dev.elifian.avel.common.pack.graph.AvelHostGraphIds.SHADOW_REDRAW;

import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphAccess;
import dev.elifian.avel.common.graph.AvelGraphAnchor;
import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphCompiler;
import dev.elifian.avel.common.graph.AvelGraphCondition;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphDispatch;
import dev.elifian.avel.common.graph.AvelGraphDrawFilter;
import dev.elifian.avel.common.graph.AvelGraphException;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphNode;
import dev.elifian.avel.common.graph.AvelGraphParameter;
import dev.elifian.avel.common.graph.AvelGraphPin;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import dev.elifian.avel.common.graph.AvelGraphProblem;
import dev.elifian.avel.common.graph.AvelGraphRaster;
import dev.elifian.avel.common.graph.AvelGraphResource;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphUsage;
import dev.elifian.avel.common.graph.AvelGraphView;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dispatch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Size;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinkException;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.FragmentOutput;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.ResourceUse;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Usage;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds the frame graph of a checked native AvelSL pack for one dimension and links the programs of its nodes.
 *
 * <p>Order in the pack is order in the frame: passes become nodes in declaration order, with imports placed where they
 * are imported. Camera scene draws must come in host segment order, and a node that a draw depends on must be able to run
 * between host segments; a pack that breaks either fails with both passes named, never reordered. A camera pass drawing
 * classes of several segments becomes one node per segment: the first stays where the pass is declared, each later one
 * runs where the host draws its segment, right after the last camera draw of the same or an earlier segment, so a node
 * declared after the pass sees only its first segment drawn. A {@code draws(default)} pass draws every class of its view
 * that no other pass draws, all its segments placed that way. A node's reads and writes are those the reflection of its
 * linked program reports.
 *
 * <p>The loader keeps the programs of its last run and relinks only those whose variant key no longer matches the modules,
 * option values and dimension, so a reload after an option change is incremental. One loader serves one pack and target,
 * on the thread that reloads it.
 */
public final class AvelNativeGraphLoader {
    /** Joins the name of a pass that draws in several segments with the segment of each part's node; no pass name holds it. */
    private static final char SEGMENT_SEPARATOR = '@';
    private static final String SCREEN_COLOR = "screen.color";
    private static final AvelGraphCondition ON_SHADOW_FRAMES = new AvelGraphCondition.Flag(SHADOW_FRAME);
    private static final AvelGraphCondition ON_SETUP_FRAMES = new AvelGraphCondition.Flag(SETUP_FRAME);
    private static final AvelGraphCondition ON_SHADOW_REDRAWS = new AvelGraphCondition.Flag(SHADOW_REDRAW);
    private static final AvelGraphSize SHADOW_MAP = new AvelGraphSize.ShadowMap(SHADOW);
    /** Host samplers of graph resources; the comparison samplers read the same depth through a binding of their own. */
    private static final Map<String, String> HOST_TEXTURES = Map.of("depthtex0", MAIN_DEPTH, "depthtex1", DEPTH_WITHOUT_TRANSLUCENTS, "depthtex2", DEPTH_WITHOUT_HAND, "shadowtex0", SHADOW_DEPTH, "shadowtex1", SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, "shadowtex0HW", SHADOW_DEPTH, "shadowtex1HW", SHADOW_DEPTH_WITHOUT_TRANSLUCENTS);
    /** Classes the host draws into the shadow map, those a {@code draws(default)} pass of the shadow view takes. */
    private static final Set<AvelGraphGeometry> SHADOW_CASTERS = EnumSet.of(AvelGraphGeometry.TERRAIN_SOLID, AvelGraphGeometry.TERRAIN_CUTOUT_MIPPED, AvelGraphGeometry.TERRAIN_CUTOUT, AvelGraphGeometry.ENTITIES, AvelGraphGeometry.BLOCK_ENTITIES, AvelGraphGeometry.TERRAIN_TRANSLUCENT, AvelGraphGeometry.TRIPWIRE, AvelGraphGeometry.TRANSLUCENT_ENTITIES, AvelGraphGeometry.LIGHTNING);

    private final AvelShaderTarget target;
    /** Features the target has but the device does not, such as stores outside compute on some Vulkan devices. */
    private final Set<AvelShaderFeature> deviceLacks;
    /** Guarded by this loader: a new dimension may start loading on a background thread before the last load ends. */
    private final Map<String, Program> programs = new HashMap<>();

    public AvelNativeGraphLoader(AvelShaderTarget target) {
        this(target, Set.of());
    }

    public AvelNativeGraphLoader(AvelShaderTarget target, Set<AvelShaderFeature> deviceLacks) {
        this.target = target;
        this.deviceLacks = deviceLacks;
    }

    /** Name of the pass a scene draw or free pass node came from. */
    static String passName(String node) {
        int separator = node.indexOf(SEGMENT_SEPARATOR);
        return separator < 0 ? node : node.substring(0, separator);
    }

    /**
     * Loads {@code checked} for {@code dimension}, a dimension id such as {@code minecraft:the_nether}; options missing from
     * {@code optionValues} take their default.
     *
     * @throws AvelNativeGraphException with every problem of the run when the pack has errors or can't form a frame
     * @throws IllegalArgumentException if {@code optionValues} names no option or holds a value its option does not allow
     */
    public synchronized AvelNativeGraph load(AvelShaderSession.Result checked, Map<SymbolId, Literal> optionValues, String dimension) {
        if (!checked.isClean()) throw new AvelNativeGraphException(checked.problems());
        Build build = new Build(checked, new AvelShaderSpecialization(optionValues, Set.of(), dimension));
        AvelNativeGraph graph = build.run();
        this.programs.keySet().retainAll(build.passes);
        return graph;
    }

    private Program reflect(Pass pass, List<AvelLinkedShader> linked) {
        List<AvelShaderReflection> reflections = AvelShaderReflector.reflect(linked, this.target);
        boolean writesScreen = false;
        Map<String, List<AvelShaderFeature>> missing = new LinkedHashMap<>();
        for (AvelShaderReflection stage : reflections) {
            for (FragmentOutput output : stage.fragmentOutputs()) writesScreen |= output.source().equals(SCREEN_COLOR);
            List<AvelShaderFeature> lacking = new ArrayList<>();
            for (AvelShaderFeature feature : AvelShaderFeature.values()) {
                if (stage.features().contains(feature) && (!this.target.supports(feature) || this.deviceLacks.contains(feature))) lacking.add(feature);
            }
            if (!lacking.isEmpty()) missing.put(stage.entry(), lacking);
        }
        List<String> keys = new ArrayList<>();
        for (AvelLinkedShader shader : linked) keys.add(shader.variantKey().toString());
        return new Program(List.copyOf(pass.entries()), List.copyOf(linked), new AvelGraphShader(pass.name(), String.join(" ", keys)), AvelShaderReflector.uses(reflections), writesScreen, missing);
    }

    private static AvelGraphCondition and(AvelGraphCondition first, AvelGraphCondition second) {
        if (first instanceof AvelGraphCondition.Always) return second;
        return new AvelGraphCondition.All(List.of(first, second));
    }

    private static AvelGraphUsage storage(AvelShaderReflection.Access access) {
        return switch (access) {
            case READ -> AvelGraphUsage.STORAGE_READ;
            case WRITE -> AvelGraphUsage.STORAGE_WRITE;
            case READ_WRITE -> AvelGraphUsage.STORAGE_READ_WRITE;
        };
    }

    private static AvelGraphParameter parameter(Option option, Literal value) {
        Literal fallback = option.defaultValue();
        if (fallback.type().equals(AvelShaderType.BOOL)) return AvelGraphParameter.toggle(option.id().name(), fallback.booleanValue(), true).withValue(value.value());
        double minimum = Double.NEGATIVE_INFINITY;
        double maximum = Double.POSITIVE_INFINITY;
        if (!option.values().isEmpty()) {
            minimum = Double.POSITIVE_INFINITY;
            maximum = Double.NEGATIVE_INFINITY;
            for (Literal allowed : option.values()) {
                minimum = Math.min(minimum, allowed.value());
                maximum = Math.max(maximum, allowed.value());
            }
        }
        AvelGraphParameter.Type type = fallback.type().equals(AvelShaderType.FLOAT) ? AvelGraphParameter.Type.FLOAT : AvelGraphParameter.Type.INT;
        return AvelGraphParameter.of(option.id().name(), type, minimum, maximum, fallback.value(), true).withValue(value.value());
    }

    private static boolean dependsOn(AvelGraphNode later, AvelGraphNode earlier) {
        for (AvelGraphAccess first : earlier.accesses()) {
            if (first.age() != 0) continue;
            for (AvelGraphAccess next : later.accesses()) {
                if (next.age() == 0 && next.resource().equals(first.resource()) && (first.usage().writes() || next.usage().writes())) return true;
            }
        }
        return false;
    }

    /** Targets, images and storage buffers: what the pack allocates and the graph orders. */
    private static boolean isPackResource(ResourceKind kind) {
        return kind == ResourceKind.TARGET || kind == ResourceKind.IMAGE || kind == ResourceKind.STORAGE_BUFFER;
    }

    /**
     * Graph resource id of a shader resource: the name of a pack target, image or storage buffer, or the host id of a host
     * depth texture ({@code depthtex0/1/2}, {@code shadowtex0/1} and their {@code HW} views). Null for every other resource:
     * uniforms, uniform buffers and the textures the host binds per draw, such as {@code gtexture} or {@code lightmap},
     * which are no graph resources.
     */
    public static String resourceId(SymbolId id, ResourceKind kind) {
        if (isPackResource(kind)) return id.name();
        return kind == ResourceKind.TEXTURE ? HOST_TEXTURES.get(id.name()) : null;
    }

    private static boolean isShadowDraw(Placed placed) {
        return placed.node().work() instanceof AvelGraphWork.SceneDraw draw && draw.view().equals(SHADOW);
    }

    private static boolean isTranslucentShadowDraw(Placed placed) {
        return isShadowDraw(placed) && ((AvelGraphWork.SceneDraw) placed.node().work()).filter().first().isTranslucent();
    }

    /**
     * Fullscreen passes the host runs after the hand, from the deferred slot on, repeat per region window of the frame;
     * those before the first camera draw or between opaque segments run once over the whole frame.
     */
    private static void markWindowed(List<Placed> ordered) {
        int firstDraw = -1;
        int lastOpaqueDraw = -1;
        for (int i = 0; i < ordered.size(); i++) {
            AvelGraphAnchor segment = ordered.get(i).segment();
            if (segment == null) continue;
            if (firstDraw < 0) firstDraw = i;
            if (segment.compareTo(AvelGraphAnchor.HAND) <= 0) lastOpaqueDraw = i;
        }
        if (firstDraw < 0) return;
        for (int i = Math.max(firstDraw, lastOpaqueDraw) + 1; i < ordered.size(); i++) {
            Placed placed = ordered.get(i);
            if (!(placed.node().work() instanceof AvelGraphWork.Fullscreen work)) continue;
            AvelGraphNode node = placed.node();
            AvelGraphWork.Fullscreen windowed = new AvelGraphWork.Fullscreen(work.shader(), work.raster(), work.viewport(), true);
            ordered.set(i, new Placed(new AvelGraphNode(node.id(), windowed, node.accesses(), node.condition(), node.pin(), node.isEnabled()), placed.source(), placed.location(), null));
        }
    }

    /** Index right after the last opaque shadow draw, where the translucent half of a shadow pass and the shadow depth without translucents go. */
    private static int afterOpaqueShadows(List<Placed> ordered) {
        int position = 0;
        for (int i = 0; i < ordered.size(); i++) {
            if (isShadowDraw(ordered.get(i)) && !isTranslucentShadowDraw(ordered.get(i))) position = i + 1;
        }
        return position;
    }

    /** Index right after the last camera draw of {@code anchor} or an earlier segment, before the first camera draw when none is, or {@code fallback} without camera draws. */
    private static int afterSegment(List<Placed> ordered, AvelGraphAnchor anchor, int fallback) {
        int first = -1;
        int last = -1;
        for (int i = 0; i < ordered.size(); i++) {
            AvelGraphAnchor segment = ordered.get(i).segment();
            if (segment == null) continue;
            if (first < 0) first = i;
            if (segment.compareTo(anchor) <= 0) last = i;
        }
        if (last >= 0) return last + 1;
        return first >= 0 ? first : fallback;
    }

    private static Placed copy(String source, String target, AvelGraphCondition condition, String description, AvelShaderLocation location) {
        AvelGraphNode node = new AvelGraphNode("copy:" + target, new AvelGraphWork.Copy(), List.of(AvelGraphAccess.of(source, AvelGraphUsage.COPY_SOURCE), AvelGraphAccess.of(target, AvelGraphUsage.COPY_TARGET)), condition, AvelGraphPin.FREE, true);
        return new Placed(node, description, location, null);
    }

    private static int groupCount(int texels, int localSize) {
        return (texels + localSize - 1) / localSize;
    }

    /**
     * A shadow map sized resource is cleared only on frames that draw the shadow map, and a target of the shadow scene
     * only on frames that redraw it whole; the others keep it.
     */
    private static AvelGraphClear clear(String id, AvelGraphClear declared, AvelGraphSize size, Set<String> sceneTargets) {
        if (declared instanceof AvelGraphClear.Keep) return declared;
        if (sceneTargets.contains(id)) return new AvelGraphClear.When(ON_SHADOW_REDRAWS, declared);
        return SHADOW_MAP.equals(size) ? new AvelGraphClear.When(ON_SHADOW_FRAMES, declared) : declared;
    }

    private static boolean writesFrameResult(AvelFramePlan plan) {
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run)) continue;
            for (AvelGraphAccess access : run.node().accesses()) {
                if (access.resource().equals(OUTPUT) && access.usage().writes()) return true;
            }
        }
        return false;
    }

    private static String describe(Placed placed) {
        return placed.source() + " (" + placed.location() + ")";
    }

    /**
     * Linked stages of one pass with what the graph needs of them; {@code missing} holds, per entry, the features the target lacks.
     */
    private record Program(List<String> entries, List<AvelLinkedShader> linked, AvelGraphShader shader, List<ResourceUse> uses, boolean writesScreen, Map<String, List<AvelShaderFeature>> missing) {
        boolean isCurrent(List<String> entries, Map<String, AvelShaderModule> modules, AvelShaderSpecialization specialization) {
            if (!this.entries.equals(entries)) return false;
            for (AvelLinkedShader shader : this.linked) {
                if (!shader.variantKey().isCurrent(modules, specialization)) return false;
            }
            return true;
        }
    }

    private record Active(Pass pass, AvelGraphCondition condition) {
    }

    /**
     * A node with the declaration it came from; {@code segment} is the host segment of a camera scene draw and null for
     * every other node.
     */
    private record Placed(AvelGraphNode node, String source, AvelShaderLocation location, AvelGraphAnchor segment) {
    }

    /** One run of the loader. */
    private final class Build {
        private final AvelShaderSession.Result checked;
        private final List<AvelShaderModule> modules;
        private final AvelShaderSpecialization specialization;
        /** The root module comes last, after its imports. */
        private final AvelShaderLocation root;
        private final Map<String, Resource> resources = new LinkedHashMap<>();
        private final Map<SymbolId, Resource> declarations = new HashMap<>();
        private final Map<SymbolId, Option> options = new LinkedHashMap<>();
        private final Map<String, AvelGraphSize> sizes = new HashMap<>();
        private final Set<String> history = new HashSet<>();
        private final Set<String> hostReads = new HashSet<>();
        private final Set<String> passes = new HashSet<>();
        private final Set<SymbolId> reloadOptions = new LinkedHashSet<>();
        private final Map<AvelGraphShader, List<AvelLinkedShader>> linked = new HashMap<>();
        private final List<AvelShaderProblem> errors = new ArrayList<>();
        private final List<AvelShaderProblem> warnings = new ArrayList<>();

        Build(AvelShaderSession.Result checked, AvelShaderSpecialization specialization) {
            this.checked = checked;
            this.modules = List.copyOf(checked.modules().values());
            this.specialization = specialization;
            this.root = new AvelShaderLocation(this.modules.get(this.modules.size() - 1).name(), 1);
            for (AvelShaderModule module : this.modules) {
                for (Resource resource : module.resources()) {
                    this.declarations.put(resource.id(), resource);
                    this.resources.put(resource.id().name(), resource);
                }
                for (Option option : module.options()) this.options.put(option.id(), option);
            }
            this.sizes.put(SHADOW_DEPTH, SHADOW_MAP);
            this.sizes.put(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, SHADOW_MAP);
        }

        AvelNativeGraph run() {
            for (Resource resource : this.resources.values()) {
                if (isPackResource(resource.kind())) this.resolveSize(resource);
            }
            List<Placed> ordered = this.passNodes();
            this.checkHostOrder(ordered);
            this.addFrameResult(ordered);
            this.addDepthCopies(ordered);
            markWindowed(ordered);
            AvelNativeSettingsReader settings = new AvelNativeSettingsReader(this.modules, this.specialization, this.errors);
            AvelNativeShadowSettings shadow = settings.shadow();
            AvelNativeWorldSettings world = settings.world();
            settings.reportUnknown();
            this.reloadOptions.addAll(settings.liveOptions());
            if (!this.errors.isEmpty()) throw new AvelNativeGraphException(this.errors);
            List<AvelGraphNode> nodes = new ArrayList<>();
            for (Placed placed : ordered) nodes.add(placed.node());
            AvelGraphPipeline pipeline = new AvelGraphPipeline(List.of(new AvelGraphView.Camera(CAMERA), new AvelGraphView.Shadow(SHADOW, 1)), this.graphResources(nodes), nodes, this.parameters());
            AvelFramePlan plan = this.compile(pipeline, ordered);
            return new AvelNativeGraph(pipeline, plan, this.linked, this.modules, this.specialization, shadow, world, this.reloadOptions, this.warnings, AvelNativeMaterials.of(this.modules));
        }

        /** The first size whose condition holds; a condition on a live option is an error, since sizes change only on reload. */
        private void resolveSize(Resource resource) {
            for (Size size : resource.sizes()) {
                if (size.condition() == null) {
                    this.sizes.put(resource.id().name(), size.size());
                    return;
                }
                Expression folded = this.fold(size.condition());
                if (!(folded instanceof Literal literal)) {
                    this.errors.add(new AvelShaderProblem(size.condition().location(), "the size of " + resource.id().name() + " depends on a live option; sizes change only when the pack reloads"));
                    return;
                }
                if (literal.booleanValue()) {
                    this.sizes.put(resource.id().name(), size.size());
                    return;
                }
            }
        }

        private Expression fold(Expression expression) {
            return AvelShaderLinker.fold(this.modules, expression, this.specialization);
        }

        private List<Placed> passNodes() {
            List<Active> active = new ArrayList<>();
            Map<String, Map<AvelGraphGeometry, Pass>> claimed = new HashMap<>();
            for (AvelShaderSession.PlacedPass placed : this.checked.pipeline()) {
                Pass pass = placed.pass();
                AvelGraphCondition condition;
                if (pass.condition() == null) condition = AvelGraphCondition.ALWAYS;
                else if (pass.kind() == PassKind.SCENE) condition = this.sceneCondition(pass.condition());
                else condition = this.condition(pass, pass.condition());
                if (condition == null || condition instanceof AvelGraphCondition.Never) continue;
                active.add(new Active(pass, condition));
                if (pass.kind() == PassKind.SCENE) this.claim(pass, claimed.computeIfAbsent(pass.view(), view -> new EnumMap<>(AvelGraphGeometry.class)));
            }
            List<Placed> ordered = new ArrayList<>();
            List<Placed> byHost = new ArrayList<>();
            List<Placed> translucentShadows = new ArrayList<>();
            int defaultsAt = 0;
            for (Active entry : active) {
                Pass pass = entry.pass();
                Program program = this.program(pass);
                if (program == null) continue;
                boolean isEnabled = this.isSupported(pass, program);
                List<AvelGraphAccess> accesses = this.accesses(program);
                for (SymbolId target : pass.mipmaps()) {
                    AvelGraphNode mipmaps = new AvelGraphNode(pass.name() + "/mipmaps/" + target.name(), new AvelGraphWork.Mipmaps(), List.of(AvelGraphAccess.of(target.name(), AvelGraphUsage.MIPMAP)), entry.condition(), AvelGraphPin.FREE, isEnabled);
                    ordered.add(this.place(pass, mipmaps, null));
                }
                List<Placed> nodes = switch (pass.kind()) {
                    case SCENE -> this.sceneDraws(pass, program, pass.isDefaultGeometry() ? this.unclaimed(pass.view(), claimed) : pass.geometry(), accesses, entry.condition(), isEnabled);
                    case FULLSCREEN -> this.fullscreen(pass, program, accesses, entry.condition(), isEnabled);
                    case COMPUTE -> this.compute(pass, program, accesses, entry.condition(), isEnabled);
                };
                if (isEnabled && !nodes.isEmpty()) this.linked.put(program.shader(), program.linked());
                boolean isCameraDraw = pass.kind() == PassKind.SCENE && pass.view().equals(Pass.MAIN_VIEW);
                if (isCameraDraw && pass.isDefaultGeometry()) {
                    byHost.addAll(nodes);
                    defaultsAt = ordered.size();
                } else if (isCameraDraw && nodes.size() > 1) {
                    ordered.add(nodes.get(0));
                    byHost.addAll(nodes.subList(1, nodes.size()));
                } else if (pass.kind() == PassKind.SCENE && nodes.size() > 1) {
                    ordered.add(nodes.get(0));
                    translucentShadows.add(nodes.get(1));
                } else {
                    ordered.addAll(nodes);
                }
            }
            for (Placed draw : translucentShadows) ordered.add(afterOpaqueShadows(ordered), draw);
            for (Placed draw : byHost) ordered.add(afterSegment(ordered, draw.segment(), defaultsAt), draw);
            return ordered;
        }

        /** After folding, one pass draws each class of a view; a second one is reported at the later pass. */
        private void claim(Pass pass, Map<AvelGraphGeometry, Pass> claimers) {
            for (AvelGraphGeometry geometry : pass.geometry()) {
                Pass first = claimers.putIfAbsent(geometry, pass);
                if (first == null) continue;
                String drawn = geometry.name().toLowerCase(Locale.ROOT);
                this.errors.add(new AvelShaderProblem(pass.location(), "passes " + first.name() + " and " + pass.name() + " both draw " + drawn + " in view " + pass.view() + "; give one of them a when(...) that excludes the other"));
            }
        }

        private Set<AvelGraphGeometry> unclaimed(String view, Map<String, Map<AvelGraphGeometry, Pass>> claimed) {
            Set<AvelGraphGeometry> geometry = view.equals(Pass.MAIN_VIEW) ? EnumSet.allOf(AvelGraphGeometry.class) : EnumSet.copyOf(SHADOW_CASTERS);
            geometry.removeIf(AvelGraphGeometry::isFar);
            geometry.removeAll(claimed.get(view).keySet());
            return geometry;
        }

        /**
         * A scene pass's {@code when} holds until the next load, live options folded to their values, so a pass switched
         * off leaves its geometry to {@code draws(default)} instead of leaving it undrawn.
         */
        private AvelGraphCondition sceneCondition(Expression expression) {
            AvelShaderLinker.LiveFold fold = AvelShaderLinker.foldLive(this.modules, expression, this.specialization);
            this.reloadOptions.addAll(fold.liveOptions());
            return ((Literal) fold.folded()).booleanValue() ? AvelGraphCondition.ALWAYS : AvelGraphCondition.NEVER;
        }

        /** Folds a {@code when}; returns null after reporting a condition that no graph condition can express. */
        private AvelGraphCondition condition(Pass pass, Expression expression) {
            Expression folded = this.fold(expression);
            if (folded instanceof Literal literal) return literal.booleanValue() ? AvelGraphCondition.ALWAYS : AvelGraphCondition.NEVER;
            return this.liveCondition(pass, folded);
        }

        private AvelGraphCondition liveCondition(Pass pass, Expression expression) {
            if (expression instanceof GlobalRef reference) {
                Option option = this.options.get(reference.id());
                if (option != null && option.isLive() && option.type().equals(AvelShaderType.BOOL)) return new AvelGraphCondition.Parameter(reference.id().name());
            } else if (expression instanceof Unary unary && unary.operator() == UnaryOperator.NOT) {
                AvelGraphCondition operand = this.liveCondition(pass, unary.operand());
                return operand == null ? null : new AvelGraphCondition.Not(operand);
            } else if (expression instanceof Binary binary && (binary.operator() == BinaryOperator.AND || binary.operator() == BinaryOperator.OR)) {
                AvelGraphCondition left = this.liveCondition(pass, binary.left());
                AvelGraphCondition right = this.liveCondition(pass, binary.right());
                if (left == null || right == null) return null;
                return binary.operator() == BinaryOperator.AND ? new AvelGraphCondition.All(List.of(left, right)) : new AvelGraphCondition.Any(List.of(left, right));
            }
            this.errors.add(new AvelShaderProblem(expression.location(), "when(...) of pass " + pass.name() + " still depends on a live option here; a pass switches at runtime only through &&, || and ! over live bool options"));
            return null;
        }

        /** The cached program when its variant keys still hold, else a fresh link; null after reporting link problems. */
        private Program program(Pass pass) {
            this.passes.add(pass.name());
            Program cached = AvelNativeGraphLoader.this.programs.get(pass.name());
            if (cached != null && cached.isCurrent(pass.entries(), this.checked.modules(), this.specialization)) return cached;
            List<AvelLinkedShader> stages;
            try {
                stages = AvelShaderLinker.link(this.modules, pass.entries(), this.specialization);
            } catch (AvelShaderLinkException exception) {
                this.errors.addAll(exception.problems());
                return null;
            }
            Program program = AvelNativeGraphLoader.this.reflect(pass, stages);
            AvelNativeGraphLoader.this.programs.put(pass.name(), program);
            return program;
        }

        private boolean isSupported(Pass pass, Program program) {
            for (Map.Entry<String, List<AvelShaderFeature>> entry : program.missing().entrySet()) {
                List<String> features = new ArrayList<>();
                for (AvelShaderFeature feature : entry.getValue()) features.add(feature.description);
                String lacker = entry.getValue().stream().allMatch(AvelNativeGraphLoader.this.target::supports) ? "this GPU" : AvelNativeGraphLoader.this.target.toString();
                this.warnings.add(new AvelShaderProblem(pass.location(), "pass " + pass.name() + ": " + entry.getKey() + " needs " + String.join(", ", features) + ", which " + lacker + " lacks"));
            }
            return program.missing().isEmpty();
        }

        private List<AvelGraphAccess> accesses(Program program) {
            Set<AvelGraphAccess> accesses = new LinkedHashSet<>();
            for (ResourceUse use : program.uses()) {
                String id = this.graphId(this.declarations.get(use.id()));
                if (id == null) continue;
                if (use.age() > 0) this.history.add(id);
                if (use.usage() == Usage.SAMPLED) accesses.add(new AvelGraphAccess(id, AvelGraphUsage.SAMPLED, use.age()));
                else if (use.usage() == Usage.COLOR_OUTPUT) accesses.add(AvelGraphAccess.color(id));
                else if (use.usage() == Usage.IMAGE || use.usage() == Usage.STORAGE) accesses.add(AvelGraphAccess.of(id, storage(use.access())));
            }
            if (program.writesScreen()) accesses.add(AvelGraphAccess.color(OUTPUT));
            return new ArrayList<>(accesses);
        }

        /** Graph resource of a declaration, or null for what the graph doesn't order: uniforms, files and per-draw host textures. */
        private String graphId(Resource resource) {
            String id = resourceId(resource.id(), resource.kind());
            if (id != null && !isPackResource(resource.kind())) this.hostReads.add(id);
            return id;
        }

        private List<Placed> sceneDraws(Pass pass, Program program, Set<AvelGraphGeometry> geometry, List<AvelGraphAccess> shaderAccesses, AvelGraphCondition condition, boolean isEnabled) {
            if (geometry.isEmpty()) return List.of();
            boolean isShadow = !pass.view().equals(Pass.MAIN_VIEW);
            String depth = isShadow ? SHADOW_DEPTH : MAIN_DEPTH;
            List<AvelGraphAccess> accesses = new ArrayList<>(shaderAccesses);
            AvelGraphDepthTest depthTest = pass.depthTest();
            // Far classes draw into their source's own depth (AvelGeometryImpl), so a pass of only those may sample the scene depth.
            boolean usesSceneDepth = isShadow || !geometry.stream().allMatch(AvelGraphGeometry::isFar);
            if (usesSceneDepth && (depthTest.isHost() || depthTest.writes())) accesses.add(AvelGraphAccess.depth(depth));
            else if (usesSceneDepth && !depthTest.equals(AvelGraphDepthTest.OFF)) accesses.add(AvelGraphAccess.of(depth, AvelGraphUsage.DEPTH_READ));
            AvelGraphRaster raster = new AvelGraphRaster(pass.blend(), this.targetBlends(pass, accesses), depthTest);
            if (isShadow) {
                Set<AvelGraphGeometry> opaque = EnumSet.noneOf(AvelGraphGeometry.class);
                Set<AvelGraphGeometry> translucent = EnumSet.noneOf(AvelGraphGeometry.class);
                for (AvelGraphGeometry drawn : geometry) (drawn.isTranslucent() ? translucent : opaque).add(drawn);
                boolean isSplit = !opaque.isEmpty() && !translucent.isEmpty();
                List<Placed> draws = new ArrayList<>();
                if (!opaque.isEmpty()) draws.add(this.shadowDraw(pass, isSplit ? pass.name() + "@opaque" : pass.name(), opaque, program, raster, accesses, condition, isEnabled));
                if (!translucent.isEmpty()) draws.add(this.shadowDraw(pass, isSplit ? pass.name() + "@translucent" : pass.name(), translucent, program, raster, accesses, condition, isEnabled));
                return draws;
            }
            Map<AvelGraphAnchor, Set<AvelGraphGeometry>> segments = new EnumMap<>(AvelGraphAnchor.class);
            for (AvelGraphGeometry drawn : geometry) segments.computeIfAbsent(drawn.anchor(), anchor -> EnumSet.noneOf(AvelGraphGeometry.class)).add(drawn);
            List<Placed> draws = new ArrayList<>();
            for (Map.Entry<AvelGraphAnchor, Set<AvelGraphGeometry>> segment : segments.entrySet()) {
                String id = segments.size() == 1 ? pass.name() : pass.name() + SEGMENT_SEPARATOR + segment.getKey().name().toLowerCase(Locale.ROOT);
                AvelGraphWork.SceneDraw work = new AvelGraphWork.SceneDraw(CAMERA, new AvelGraphDrawFilter(segment.getValue(), AvelGraphDrawFilter.Casters.ALL), 0, Map.of(), program.shader(), raster, Map.of());
                draws.add(this.place(pass, new AvelGraphNode(id, work, accesses, condition, AvelGraphPin.FREE, isEnabled), segment.getKey()));
            }
            return draws;
        }

        private Placed shadowDraw(Pass pass, String id, Set<AvelGraphGeometry> geometry, Program program, AvelGraphRaster raster, List<AvelGraphAccess> accesses, AvelGraphCondition condition, boolean isEnabled) {
            AvelGraphWork.SceneDraw work = new AvelGraphWork.SceneDraw(SHADOW, new AvelGraphDrawFilter(geometry, AvelGraphDrawFilter.Casters.ALL), 0, Map.of(), program.shader(), raster, Map.of());
            return this.place(pass, new AvelGraphNode(id, work, accesses, condition, AvelGraphPin.FREE, isEnabled), null);
        }

        /** A fullscreen pass whose variant writes no target doesn't run. */
        private List<Placed> fullscreen(Pass pass, Program program, List<AvelGraphAccess> accesses, AvelGraphCondition condition, boolean isEnabled) {
            boolean drawsColor = false;
            for (AvelGraphAccess access : accesses) drawsColor |= access.usage() == AvelGraphUsage.COLOR_ATTACHMENT;
            if (!drawsColor) return List.of();
            AvelGraphRaster raster = new AvelGraphRaster(pass.blend(), this.targetBlends(pass, accesses), AvelGraphDepthTest.OFF);
            AvelGraphWork.Fullscreen work = new AvelGraphWork.Fullscreen(program.shader(), raster, pass.viewport(), false);
            return List.of(this.place(pass, new AvelGraphNode(pass.name(), work, accesses, condition, AvelGraphPin.FREE, isEnabled), null));
        }

        private List<Placed> compute(Pass pass, Program program, List<AvelGraphAccess> shaderAccesses, AvelGraphCondition condition, boolean isEnabled) {
            List<AvelGraphAccess> accesses = new ArrayList<>(shaderAccesses);
            AvelGraphWork.Compute work = new AvelGraphWork.Compute(program.shader(), this.dispatch(pass.dispatch(), accesses));
            if (pass.runsOnce()) this.requireKept(pass, accesses);
            AvelGraphCondition frames = pass.runsOnce() ? and(condition, ON_SETUP_FRAMES) : condition;
            return List.of(this.place(pass, new AvelGraphNode(pass.name(), work, accesses, frames, AvelGraphPin.FREE, isEnabled), null));
        }

        /**
         * A pass that runs once writes only kept resources of a size the window does not change, since a cleared or
         * reallocated one would leave the later frames reading nothing.
         */
        private void requireKept(Pass pass, List<AvelGraphAccess> accesses) {
            for (AvelGraphAccess access : accesses) {
                Resource written = access.usage().writes() ? this.resources.get(access.resource()) : null;
                if (written == null) continue;
                AvelGraphSize size = this.sizes.get(access.resource());
                if (!(written.clear() instanceof AvelGraphClear.Keep)) this.errors.add(new AvelShaderProblem(pass.location(), "pass " + pass.name() + " runs once but writes " + access.resource() + ", which is cleared every frame; declare it keep"));
                else if (!(size instanceof AvelGraphSize.Fixed || size instanceof AvelGraphSize.ShadowMap)) this.errors.add(new AvelShaderProblem(pass.location(), "pass " + pass.name() + " runs once but writes " + access.resource() + ", which follows the window size and is reallocated when it changes; give it a fixed size(...)"));
            }
        }

        /** Blends of the targets the variant draws; a declared blend of a target it no longer writes has nothing to blend. */
        private Map<String, AvelGraphBlend> targetBlends(Pass pass, List<AvelGraphAccess> accesses) {
            Map<String, AvelGraphBlend> blends = new LinkedHashMap<>();
            pass.targetBlends().forEach((target, blend) -> {
                if (accesses.contains(AvelGraphAccess.color(target.name()))) blends.put(target.name(), blend);
            });
            return blends;
        }

        private AvelGraphDispatch dispatch(Dispatch dispatch, List<AvelGraphAccess> accesses) {
            if (dispatch instanceof Dispatch.Groups groups) return new AvelGraphDispatch.Groups(groups.x(), groups.y(), groups.z());
            if (dispatch instanceof Dispatch.Indirect indirect) {
                accesses.add(AvelGraphAccess.of(indirect.buffer().name(), AvelGraphUsage.INDIRECT));
                return new AvelGraphDispatch.Indirect(indirect.buffer().name(), indirect.offset());
            }
            Dispatch.Texels texels = (Dispatch.Texels) dispatch;
            AvelGraphSize size = texels.size();
            if (size instanceof AvelGraphSize.Fixed fixed) return new AvelGraphDispatch.Groups(groupCount(fixed.width(), texels.localX()), groupCount(fixed.height(), texels.localY()), groupCount(fixed.depth(), texels.localZ()));
            if (size instanceof AvelGraphSize.Scaled scaled) return new AvelGraphDispatch.Scaled(scaled.x(), scaled.y());
            if (size instanceof AvelGraphSize.ShadowMap shadowMap) return new AvelGraphDispatch.ShadowScaled(shadowMap.view(), 1.0f, 1.0f);
            return new AvelGraphDispatch.Scaled(1.0f, 1.0f);
        }

        /** Shadow work runs on shadow frames only, so a node writing a shadow map sized resource gets their flag. */
        private Placed place(Pass pass, AvelGraphNode node, AvelGraphAnchor segment) {
            boolean writesShadowMap = false;
            for (AvelGraphAccess access : node.accesses()) writesShadowMap |= access.usage().writes() && SHADOW_MAP.equals(this.sizes.get(access.resource()));
            AvelGraphNode gated = writesShadowMap ? node.withCondition(and(node.condition(), ON_SHADOW_FRAMES)) : node;
            return new Placed(gated, "pass " + pass.name(), pass.location(), segment);
        }

        /**
         * Reports camera draws declared after a draw of a later host segment, draws that depend on a node which has to run
         * after a draw of the same or a later segment, since the host runs other nodes only between segments, and opaque
         * shadow draws declared after translucent ones, since the shadow depth without translucents is taken between them.
         */
        private void checkHostOrder(List<Placed> ordered) {
            int count = ordered.size();
            AvelGraphAnchor[] floors = new AvelGraphAnchor[count];
            Placed[] floorDraws = new Placed[count];
            Set<String> reported = new HashSet<>();
            Placed latest = null;
            Placed translucentShadow = null;
            for (int i = 0; i < count; i++) {
                Placed current = ordered.get(i);
                if (isTranslucentShadowDraw(current) && translucentShadow == null) translucentShadow = current;
                if (translucentShadow != null && isShadowDraw(current) && !isTranslucentShadowDraw(current) && reported.add(current.source())) {
                    this.errors.add(new AvelShaderProblem(current.location(), current.source() + " draws opaque shadow casters after the translucent ones of " + describe(translucentShadow) + ", but the shadow depth without translucents is taken between them; declare " + current.source() + " first"));
                }
                AvelGraphAnchor segment = current.segment();
                int between = -1;
                for (int j = 0; j < i; j++) {
                    Placed earlier = ordered.get(j);
                    AvelGraphAnchor floor = earlier.segment() != null ? earlier.segment() : floors[j];
                    if (floor == null || !dependsOn(current.node(), earlier.node())) continue;
                    if (floors[i] == null || floor.compareTo(floors[i]) > 0) {
                        floors[i] = floor;
                        floorDraws[i] = earlier.segment() != null ? earlier : floorDraws[j];
                    }
                    if (segment != null && earlier.segment() == null && floor.compareTo(segment) >= 0 && between < 0) between = j;
                }
                if (segment == null) continue;
                String drawn = ((AvelGraphWork.SceneDraw) current.node().work()).filter().first().name();
                if (between >= 0 && reported.add(current.source())) {
                    Placed node = ordered.get(between);
                    Placed draw = floorDraws[between];
                    this.errors.add(new AvelShaderProblem(current.location(), current.source() + " draws " + drawn + " in host segment " + segment + " but depends on " + describe(node) + ", which depends on " + describe(draw) + " drawing segment " + floors[between] + "; the host runs " + node.source() + " only between segments, so it can't come before " + drawn));
                } else if (latest != null && latest.segment().compareTo(segment) > 0 && !latest.source().equals(current.source()) && reported.add(current.source())) {
                    this.errors.add(new AvelShaderProblem(current.location(), current.source() + " draws " + drawn + " in host segment " + segment + ", which the host draws before segment " + latest.segment() + " of " + describe(latest) + " declared above it; declare " + current.source() + " first"));
                }
                if (latest == null || segment.compareTo(latest.segment()) >= 0) latest = current;
            }
        }

        /** Exactly one frame result: a target marked {@code output}, copied to the host output at the end, or a pass writing {@code screen.color}. */
        private void addFrameResult(List<Placed> ordered) {
            List<Placed> results = new ArrayList<>();
            for (Placed placed : ordered) {
                if (placed.node().accesses().contains(AvelGraphAccess.color(OUTPUT))) results.add(placed);
            }
            Placed outputCopy = null;
            for (Resource resource : this.resources.values()) {
                if (!resource.isOutput()) continue;
                outputCopy = copy(resource.id().name(), OUTPUT, AvelGraphCondition.ALWAYS, "target " + resource.id().name(), resource.location());
                results.add(outputCopy);
            }
            if (results.isEmpty()) {
                this.errors.add(new AvelShaderProblem(this.root, "nothing writes the frame result in " + this.specialization.dimension() + ": mark a target output or write screen.color in a pass"));
            } else if (results.size() > 1) {
                this.errors.add(new AvelShaderProblem(results.get(1).location(), results.get(1).source() + " writes the frame result in " + this.specialization.dimension() + ", as does " + describe(results.get(0)) + "; a frame has exactly one"));
            } else if (outputCopy != null) {
                ordered.add(outputCopy);
            }
        }

        /** Depth snapshots the host samplers name, taken where the host frame takes them: before translucents and before the hand. */
        private void addDepthCopies(List<Placed> ordered) {
            if (this.hostReads.contains(DEPTH_WITHOUT_HAND)) ordered.add(afterSegment(ordered, AvelGraphAnchor.OPAQUE_OBJECTS, 0), copy(MAIN_DEPTH, DEPTH_WITHOUT_HAND, AvelGraphCondition.ALWAYS, "the depth without hand", this.root));
            if (this.hostReads.contains(DEPTH_WITHOUT_TRANSLUCENTS)) ordered.add(afterSegment(ordered, AvelGraphAnchor.HAND, 0), copy(MAIN_DEPTH, DEPTH_WITHOUT_TRANSLUCENTS, AvelGraphCondition.ALWAYS, "the depth without translucents", this.root));
            if (this.hostReads.contains(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS)) ordered.add(afterOpaqueShadows(ordered), copy(SHADOW_DEPTH, SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, ON_SHADOW_FRAMES, "the shadow depth without translucents", this.root));
        }

        private List<AvelGraphResource> graphResources(List<AvelGraphNode> nodes) {
            Set<String> sceneTargets = AvelHostGraphIds.shadowSceneTargets(nodes);
            List<AvelGraphResource> graphResources = new ArrayList<>();
            graphResources.add(AvelGraphResource.Texture.of(OUTPUT, OUTPUT_FORMAT, AvelGraphSize.SCREEN).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP));
            graphResources.add(AvelGraphResource.Texture.of(MAIN_DEPTH, DEPTH_FORMAT, AvelGraphSize.RENDER).withOrigin(AvelGraphResource.Origin.HOST).withClear(AvelGraphClear.KEEP));
            for (String snapshot : List.of(DEPTH_WITHOUT_TRANSLUCENTS, DEPTH_WITHOUT_HAND)) {
                if (this.hostReads.contains(snapshot)) graphResources.add(AvelGraphResource.Texture.of(snapshot, DEPTH_FORMAT, AvelGraphSize.RENDER).withClear(AvelGraphClear.DONT_CARE));
            }
            graphResources.add(AvelGraphResource.Texture.of(SHADOW_DEPTH, DEPTH_FORMAT, SHADOW_MAP).withClear(clear(SHADOW_DEPTH, new AvelGraphClear.Depth(1.0f), SHADOW_MAP, sceneTargets)));
            if (this.hostReads.contains(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS)) graphResources.add(AvelGraphResource.Texture.of(SHADOW_DEPTH_WITHOUT_TRANSLUCENTS, DEPTH_FORMAT, SHADOW_MAP).withClear(AvelGraphClear.KEEP));
            for (Resource resource : this.resources.values()) {
                String id = resource.id().name();
                AvelGraphSize size = this.sizes.get(id);
                if (!isPackResource(resource.kind()) || size == null) continue;
                if (resource.kind() == ResourceKind.STORAGE_BUFFER) {
                    graphResources.add(AvelGraphResource.Buffer.of(id, resource.stride(), size).withClear(clear(id, resource.clear(), size, sceneTargets)));
                    continue;
                }
                AvelGraphResource.Texture texture = AvelGraphResource.Texture.of(id, resource.format(), size).withClear(clear(id, resource.clear(), size, sceneTargets)).withMipLevels(resource.hasMipmaps() ? 0 : 1).withHistory(this.history.contains(id) ? 1 : 0);
                if (size instanceof AvelGraphSize.Fixed fixed && fixed.depth() > 1) texture = texture.withShape(AvelGraphResource.Shape.TEXTURE_3D, 1);
                graphResources.add(texture);
            }
            return graphResources;
        }

        private List<AvelGraphParameter> parameters() {
            List<AvelGraphParameter> parameters = new ArrayList<>();
            for (Option option : this.options.values()) {
                if (option.isLive()) parameters.add(parameter(option, this.specialization.values().getOrDefault(option.id(), option.defaultValue())));
            }
            return parameters;
        }

        /**
         * Compiles the plan of the dimension. A pass turned off for a missing feature leaves the frame valid only when the
         * plan compiles and still writes the frame result; otherwise its problem fails the load.
         */
        private AvelFramePlan compile(AvelGraphPipeline pipeline, List<Placed> ordered) {
            AvelFramePlan plan;
            try {
                plan = AvelGraphCompiler.compile(pipeline, this.specialization.dimension());
            } catch (AvelGraphException exception) {
                Map<String, Placed> byNode = new HashMap<>();
                for (Placed placed : ordered) byNode.put(placed.node().id(), placed);
                List<AvelShaderProblem> problems = new ArrayList<>(this.warnings);
                for (AvelGraphProblem problem : exception.problems()) problems.add(new AvelShaderProblem(this.locate(problem, byNode), problem.toString()));
                throw new AvelNativeGraphException(problems);
            }
            if (!this.warnings.isEmpty() && !writesFrameResult(plan)) throw new AvelNativeGraphException(this.warnings);
            return plan;
        }

        private AvelShaderLocation locate(AvelGraphProblem problem, Map<String, Placed> byNode) {
            Placed placed = problem.node() == null ? null : byNode.get(problem.node());
            if (placed != null) return placed.location();
            Resource resource = problem.resource() == null ? null : this.resources.get(problem.resource());
            return resource != null ? resource.location() : this.root;
        }
    }
}
