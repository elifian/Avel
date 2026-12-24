package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.shader.check.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.check.AvelShaderMaterials;
import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Assign;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Break;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinCall;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Case;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Conditional;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Continue;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.CoreShader;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dimension;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Discard;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.DoWhile;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Evaluate;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Field;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.For;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.If;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Index;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Pass;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Return;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Swizzle;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Switch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.While;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Parameter;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Links one entry of checked modules into an {@link AvelLinkedShader}.
 *
 * <p>Folding and reachability are one walk: starting at the entry's {@code main}, each function body is rewritten with
 * folded options and constants, branches whose condition folded away are dropped unvisited, and only calls in the surviving
 * code instantiate further functions. A function or option that only a dead branch mentions is therefore not part of the
 * result or of the variant key.
 */
public final class AvelShaderLinker {
    /** Swizzle letters in groups of four: component index is the position modulo 4. */
    private static final String SWIZZLE_COMPONENTS = "xyzwrgbastpq";
    /** Interpolant of the fragment guard; the reserved prefix keeps it apart from what a pack declares. */
    private static final String GUARD_OFFSET = AvelShaderNames.GENERATED_PREFIX + "cameraOffset";
    /** Slots of declared locals count up from 0. */
    private static final int GUARD_OFFSET_SLOT = -1;
    /** Slot of the forwarded value of vertex input {@code i} is this minus {@code i}, below the guard's. */
    private static final int FORWARDED_SLOT = -2;
    /** The uniform fragments read in place of the per-vertex entity colour of formats without an overlay. */
    private static final SymbolId ENTITY_COLOR = new SymbolId(AvelHostPrelude.PATH, "entityColor");
    private static final SymbolId ALBEDO_TEXTURE = new SymbolId(AvelHostPrelude.PATH, "gtexture");
    private static final Set<String> ALBEDO_LOOKUPS = Set.of("texture", "textureLod", "textureGrad");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private final Map<String, AvelShaderModule> modules = new HashMap<>();
    private final Map<SymbolId, Function> functions = new HashMap<>();
    private final Map<SymbolId, Interface> interfaces = new HashMap<>();
    private final Map<SymbolId, Constant> constants = new HashMap<>();
    private final Map<SymbolId, Option> options = new HashMap<>();
    private final Map<SymbolId, Resource> resources = new HashMap<>();
    private final Map<SymbolId, Dimension> dimensions = new HashMap<>();
    /** Ids of the materials of every given module; they depend on the whole module list, so each read one enters the variant key. */
    private final Map<SymbolId, Integer> materialIds;
    private final Map<SymbolId, Integer> readMaterials = new TreeMap<>(Comparator.comparing(SymbolId::toString));
    private final AvelShaderSpecialization specialization;
    /** The linked entry and the block declaring it; both null when folding an expression outside any entry. */
    private final String entryName;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Map<String, String> entryModules = new HashMap<>();
    private final AvelShaderStageBuiltins.Block block;
    private final boolean isFullscreen;
    /* Menu layers redraw while the player edits options, so every option they read stays a uniform. */
    private final boolean readsOptionsLive;
    /**
     * Stage built-ins of the entry. The front end checks the stage rules through ordinary calls; code reached through an
     * interface requirement is only known after monomorphization, so the linker checks it against this table.
     */
    private Map<String, AvelShaderStageBuiltins.Builtin> stageBuiltins;
    /** Targets that dispatched code writes, which the front end could not add to the entry's outputs. */
    private final Map<SymbolId, AvelShaderType> dispatchedTargets = new LinkedHashMap<>();
    /** Targets the surviving entry code names as values; an output only a folded branch writes is left unattached. */
    private final Set<SymbolId> namedTargets = new HashSet<>();
    private final List<AvelShaderProblem> problems = new ArrayList<>();
    /** Set once the surviving code reads a dimension, which puts the dimension into the variant key. */
    private boolean readsDimension;
    /** Vertex inputs the surviving code reads, decoded or folded to their default; each is part of the variant key. */
    private final Set<String> readVertexInputs = new TreeSet<>();
    private boolean readsAlphaTest;
    /** Raw attributes the decodes of the read inputs take, by name. */
    private final Map<String, AvelShaderVertexFormat.Attribute> readAttributes = new HashMap<>();
    /* Modules only the vertex format brought; the decode entry of the variant key identifies them instead. */
    private final Set<String> formatModules = new HashSet<>();
    /** Set by {@link #foldLive}: live options fold to their specialization values like constant ones. */
    private boolean foldsLiveOptions;
    /** Set for the fragment stage of a vertex and fragment program, which reads values the vertex stage forwards. */
    private boolean forwards;
    /** Vertex inputs the fragment stage reads, each through a flat interpolant the vertex stage writes. */
    private final Map<AvelShaderVertexInput, Local> forwarded = new TreeMap<>();

    private final Map<SymbolId, Function> linkedFunctions = new LinkedHashMap<>();
    private final Map<SymbolId, String> preferredNames = new HashMap<>();
    /** Plain names ({@code module:name}) several functions of one module declare. */
    private final Set<String> overloadedNames = new HashSet<>();
    private final Set<SymbolId> activeFunctions = new LinkedHashSet<>();
    private final Set<SymbolId> activeConstants = new HashSet<>();
    private final Map<SymbolId, Expression> constantValues = new HashMap<>();
    private final Map<SymbolId, Constant> linkedConstants = new LinkedHashMap<>();
    private final Map<SymbolId, AvelOptionMode> reachedOptions = new LinkedHashMap<>();
    private final Map<SymbolId, Resource> linkedResources = new LinkedHashMap<>();
    private final Map<SymbolId, Resource> linkedShared = new LinkedHashMap<>();
    private final Map<String, Struct> reachedStructs = new LinkedHashMap<>();
    private final Set<String> contributingModules = new TreeSet<>();
    private final List<AvelLinkedShader.LinkedOption> linkedOptions = new ArrayList<>();
    private AvelShaderHostCode hostCode = AvelShaderHostCode.NONE;
    /** Every identifier of the host code; user globals avoid them so the host text sees its own. */
    private Set<String> hostWords = Set.of();
    private Entry linkedEntry;
    private List<Struct> structs;

    private AvelShaderLinker(List<AvelShaderModule> modules, String entryName, AvelShaderSpecialization specialization) {
        this.specialization = specialization;
        this.materialIds = AvelShaderMaterials.ids(modules);
        this.entryName = entryName;
        AvelShaderStageBuiltins.Block declaring = null;
        boolean declaredFullscreen = false;
        for (AvelShaderModule module : modules) {
            if (this.modules.containsKey(module.name())) throw new IllegalArgumentException("Module " + module.name() + " is given twice");
            this.declare(module);
            if (entryName == null) continue;
            for (Pass pass : module.passes()) {
                if (!pass.entries().contains(entryName)) continue;
                declaring = AvelShaderStageBuiltins.Block.PASS;
                declaredFullscreen = pass.kind() == PassKind.FULLSCREEN;
            }
            for (Layer layer : module.layers()) {
                if (!layer.entries().contains(entryName)) continue;
                declaring = AvelShaderStageBuiltins.Block.LAYER;
                declaredFullscreen = true;
            }
            for (CoreShader shader : module.shaders()) {
                if (shader.entries().contains(entryName)) declaring = AvelShaderStageBuiltins.Block.SHADER;
            }
        }
        for (AvelShaderModule module : specialization.vertexFormat().modules()) {
            if (this.modules.containsKey(module.name())) continue;
            this.declare(module);
            this.formatModules.add(module.name());
        }
        for (AvelShaderModule module : specialization.vertexFormat().scene().modules()) {
            if (this.modules.containsKey(module.name())) continue;
            this.declare(module);
            this.formatModules.add(module.name());
        }
        for (AvelShaderModule module : specialization.vertexFormat().fragmentGuard()) {
            if (!this.modules.containsKey(module.name())) this.declare(module);
        }
        if (entryName != null && !this.entries.containsKey(entryName)) throw new IllegalArgumentException("No entry " + entryName);
        if (entryName != null && declaring == null) throw new IllegalArgumentException("No pass, layer or core shader declares entry " + entryName);
        this.block = declaring;
        this.isFullscreen = declaredFullscreen;
        this.readsOptionsLive = declaring == AvelShaderStageBuiltins.Block.LAYER;
    }

    private void declare(AvelShaderModule module) {
        this.modules.put(module.name(), module);
        Set<String> plainNames = new HashSet<>();
        for (Function function : module.functions()) {
            if (this.functions.put(function.id(), function) != null) throw new IllegalArgumentException("Function " + function.id() + " is declared twice");
            if (!plainNames.add(function.name())) this.overloadedNames.add(module.name() + ":" + function.name());
        }
        for (Interface declared : module.interfaces()) this.interfaces.put(declared.id(), declared);
        for (Constant constant : module.constants()) this.constants.put(constant.id(), constant);
        for (Option option : module.options()) this.options.put(option.id(), option);
        for (Dimension dimension : module.dimensions()) this.dimensions.put(dimension.id(), dimension);
        for (Resource resource : module.resources()) this.resources.put(resource.id(), resource);
        for (Entry entry : module.entries()) {
            if (this.entries.put(entry.name(), entry) != null) throw new IllegalArgumentException("Entry " + entry.name() + " is declared twice");
            this.entryModules.put(entry.name(), module.name());
        }
    }

    /**
     * Folds {@code expression} of {@code modules}, such as a pass condition or a conditional size, with the same rules as
     * entry code: options and constants fold to their values under {@code specialization} and decided branches disappear.
     * Returns a {@link Literal} when everything the expression reads folds, otherwise the residual expression, which still
     * reads live options or specialization constants.
     *
     * @throws IllegalArgumentException as {@link #link(List, String, AvelShaderSpecialization)}
     * @throws AvelShaderLinkException if the expression reaches an unknown declaration
     */
    public static Expression fold(List<AvelShaderModule> modules, Expression expression, AvelShaderSpecialization specialization) {
        AvelShaderLinker linker = new AvelShaderLinker(modules, null, specialization);
        return linker.foldExpression(expression);
    }

    /**
     * Folds {@code expression} as {@link #fold} does, except that live options fold to their {@code specialization} values
     * too, for decisions that hold until the next reload, such as the geometry a scene pass draws.
     *
     * @throws IllegalArgumentException as {@link #link(List, String, AvelShaderSpecialization)}
     * @throws AvelShaderLinkException if the expression reaches an unknown declaration
     */
    public static LiveFold foldLive(List<AvelShaderModule> modules, Expression expression, AvelShaderSpecialization specialization) {
        AvelShaderLinker linker = new AvelShaderLinker(modules, null, specialization);
        linker.foldsLiveOptions = true;
        Expression folded = linker.foldExpression(expression);
        Set<SymbolId> liveOptions = new LinkedHashSet<>();
        for (SymbolId id : linker.reachedOptions.keySet()) {
            if (linker.options.get(id).isLive()) liveOptions.add(id);
        }
        return new LiveFold(folded, liveOptions);
    }

    private Expression foldExpression(Expression expression) {
        this.validateSpecialization();
        Expression folded = this.new Rewriter(Map.of(), false).expression(expression);
        if (!this.problems.isEmpty()) throw new AvelShaderLinkException(expression.location().toString(), this.problems);
        return folded;
    }

    /** What {@link #foldLive} gives: the folded expression and the live options it read; a change to any of them needs a new fold. */
    public record LiveFold(Expression folded, Set<SymbolId> liveOptions) {
        public LiveFold {
            liveOptions = Set.copyOf(liveOptions);
        }
    }

    /**
     * Links {@code entryName} (such as {@code pass/composite.grade/fragment}) of {@code modules}, which must hold every module
     * the entry's module imports, transitively; the same as linking a program of that one entry.
     *
     * @throws IllegalArgumentException if no module or several declare the entry, a module is given twice, or
     *         {@code specialization} names an unknown option, a live option, or a value the option does not allow
     * @throws AvelShaderLinkException if a reached call has no function or implementation, or functions recurse
     */
    public static AvelLinkedShader link(List<AvelShaderModule> modules, String entryName, AvelShaderSpecialization specialization) {
        return link(modules, List.of(entryName), specialization).get(0);
    }

    /**
     * Links the entries of one program, such as a vertex and a fragment entry drawn together, in the given order. Resources,
     * options and structs get one GLSL name across all of them, because stages share uniforms, blocks and their struct types
     * by name; constants and functions are named per entry.
     *
     * @throws IllegalArgumentException as {@link #link(List, String, AvelShaderSpecialization)}
     * @throws AvelShaderLinkException for the first entry that fails to link
     */
    public static List<AvelLinkedShader> link(List<AvelShaderModule> modules, List<String> entryNames, AvelShaderSpecialization specialization) {
        List<AvelShaderLinker> stages = new ArrayList<>(entryNames.size());
        for (String entryName : entryNames) stages.add(new AvelShaderLinker(modules, entryName, specialization));
        if (entryNames.size() == 2 && stages.get(0).isVertexAndFragment(entryNames)) {
            /* The fragment stage goes first: the vertex stage forwards what it read. */
            boolean isGuarded = !specialization.vertexFormat().fragmentGuard().isEmpty();
            AvelShaderLinker vertex = stages.get(0);
            AvelShaderLinker fragment = stages.get(1);
            fragment.forwards = true;
            fragment.reach(isGuarded);
            vertex.forwarded.putAll(fragment.forwarded);
            vertex.reach(isGuarded);
        } else {
            for (AvelShaderLinker stage : stages) stage.reach(false);
        }
        AvelShaderNames names = new AvelShaderNames();
        Map<SymbolId, String> interfaceNames = new HashMap<>();
        Map<String, String> structNames = new HashMap<>();
        for (AvelFrameLayout.Member member : AvelFrameLayout.members()) names.reserve(member.name());
        for (AvelShaderLinker stage : stages) stage.reserveHostNames(names, interfaceNames);
        for (AvelShaderLinker stage : stages) {
            for (String word : stage.hostWords) names.reserve(word);
        }
        for (AvelShaderLinker stage : stages) {
            for (SymbolId id : stage.linkedResources.keySet()) interfaceNames.computeIfAbsent(id, key -> names.allocate(key.name()));
            for (AvelLinkedShader.LinkedOption option : stage.linkedOptions) interfaceNames.computeIfAbsent(option.option().id(), key -> names.allocate(key.name()));
            for (Struct struct : stage.structs) structNames.computeIfAbsent(struct.qualifiedName(), key -> names.allocate(struct.name()));
        }
        List<AvelLinkedShader> linked = new ArrayList<>(stages.size());
        for (AvelShaderLinker stage : stages) linked.add(stage.build(names.copy(), interfaceNames, structNames));
        return linked;
    }

    private boolean isVertexAndFragment(List<String> entryNames) {
        return this.entries.get(entryNames.get(0)).stage() == Stage.VERTEX && this.entries.get(entryNames.get(1)).stage() == Stage.FRAGMENT;
    }

    private void reach(boolean isGuarded) {
        this.validateSpecialization();
        Entry declared = this.entries.get(this.entryName);
        Entry entry = isGuarded ? this.guarded(declared) : declared;
        if (entry.stage() == Stage.VERTEX && !this.forwarded.isEmpty()) entry = this.forwarding(entry);
        this.contributingModules.add(this.entryModules.get(this.entryName));
        this.stageBuiltins = AvelShaderStageBuiltins.table(entry.stage(), this.block, this.isFullscreen);
        Function main = new Rewriter(Map.of(), false).function(entry.main(), entry.main().id());
        List<Interpolant> inputs = entry.inputs();
        if (entry.stage() == Stage.FRAGMENT && !this.forwarded.isEmpty()) {
            inputs = new ArrayList<>(inputs);
            for (Local value : this.forwarded.values()) inputs.add(new Interpolant(value, Interpolation.FLAT, false));
        }
        this.linkedEntry = new Entry(entry.name(), entry.stage(), inputs, entry.outputs(), this.targets(entry), entry.localSize(), main, entry.layout());
        this.reachHostCode();
        if (!this.problems.isEmpty()) throw new AvelShaderLinkException(this.entryName, this.problems);
        this.structs = this.orderStructs();
        this.reachedOptions.forEach((id, mode) -> {
            if (mode != AvelOptionMode.CONSTANT) this.linkedOptions.add(new AvelLinkedShader.LinkedOption(this.options.get(id), mode));
        });
    }

    /** The entry with the fragment guard in front: a vertex stage passes the camera offset on, a fragment stage tests it. */
    private Entry guarded(Entry entry) {
        AvelShaderLocation location = entry.main().location();
        Numeric offsetType = Numeric.vector(Scalar.FLOAT, 3);
        Local offset = new Local(GUARD_OFFSET_SLOT, GUARD_OFFSET, offsetType, Qualifier.NONE);
        List<Interpolant> inputs = new ArrayList<>(entry.inputs());
        List<Interpolant> outputs = new ArrayList<>(entry.outputs());
        List<Statement> statements = new ArrayList<>();
        if (entry.stage() == Stage.VERTEX) {
            outputs.add(new Interpolant(offset, Interpolation.SMOOTH, false));
            Expression position = new BuiltinRef(AvelShaderVertexInput.POSITION.builtin, Numeric.vector(Scalar.FLOAT, 4), location);
            statements.add(new Declare(offset, new Swizzle(position, "xyz", offsetType, location), location));
        } else {
            inputs.add(new Interpolant(offset, Interpolation.SMOOTH, false));
            Function guard = this.specialization.vertexFormat().fragmentGuard().get(0).functions().stream().filter(function -> function.name().equals(AvelShaderVertexFormat.GUARD_FUNCTION)).findFirst().orElseThrow();
            Expression isHidden = new Call(guard.id(), List.of(), List.of(new LocalRef(offset, location)), AvelShaderType.BOOL, location);
            statements.add(new If(isHidden, new Discard(location), null, location));
        }
        return prepended(entry, statements, inputs, outputs);
    }

    /** The vertex entry writing the flat interpolant of each input the fragment stage reads, read before its own code runs. */
    private Entry forwarding(Entry entry) {
        AvelShaderLocation location = entry.main().location();
        List<Interpolant> outputs = new ArrayList<>(entry.outputs());
        List<Statement> statements = new ArrayList<>();
        this.forwarded.forEach((input, value) -> {
            outputs.add(new Interpolant(value, Interpolation.FLAT, false));
            statements.add(new Declare(value, new BuiltinRef(input.builtin, value.type(), location), location));
        });
        return prepended(entry, statements, entry.inputs(), outputs);
    }

    private static Entry prepended(Entry entry, List<Statement> statements, List<Interpolant> inputs, List<Interpolant> outputs) {
        Function main = entry.main();
        List<Statement> body = new ArrayList<>(statements);
        body.addAll(main.body().statements());
        Function prependedMain = new Function(main.id(), main.name(), main.typeParameters(), main.parameters(), main.returnType(), new Block(body, main.body().location()), main.location());
        return new Entry(entry.name(), entry.stage(), inputs, outputs, entry.targets(), entry.localSize(), prependedMain, entry.layout());
    }

    /**
     * The local of the flat interpolant that brings {@code input} of AvelSL type {@code type} from the vertex stage, which
     * then forwards it. The fragment stage depends on the input's decode, so the input enters its variant key.
     */
    private Local forwarded(AvelShaderVertexInput input, AvelShaderType type) {
        this.readVertexInputs.add(input.builtin);
        return this.forwarded.computeIfAbsent(input, read -> new Local(FORWARDED_SLOT - read.ordinal(), AvelShaderNames.GENERATED_PREFIX + read.builtin.substring("vertex.".length()), type, Qualifier.NONE));
    }

    /**
     * Takes the host code of the vertex format for a vertex stage, the fragment host code for a fragment stage, when a
     * reached function is extern or the host code has a finish, followed by the scene definitions of the reached externs.
     * Every extern must be defined by its text, and the prelude resources the text names are reached so the stage declares
     * them. Stages between the two read no vertex input, so they take no host text.
     */
    private void reachHostCode() {
        AvelShaderVertexFormat format = this.specialization.vertexFormat();
        AvelShaderHostCode stageHost = switch (this.stage()) {
            case VERTEX -> format.hostCode();
            case FRAGMENT -> format.fragmentHostCode();
            default -> AvelShaderHostCode.NONE;
        };
        List<Function> externs = this.linkedFunctions.values().stream().filter(function -> function.body() == null).toList();
        if (externs.isEmpty() && stageHost.finish() == null) return;
        StringBuilder definitions = new StringBuilder();
        for (Function extern : externs) {
            String definition = format.scene().definitions().get(extern.name());
            if (definition != null) definitions.append(definition);
        }
        this.hostCode = definitions.isEmpty() ? stageHost : stageHost.followedBy(definitions.toString());
        this.hostWords = identifiers(this.hostCode.glsl() + "\n" + (this.hostCode.vulkan() == null ? "" : this.hostCode.vulkan()));
        for (Function extern : externs) {
            if (!this.hostWords.contains(extern.name())) this.problems.add(new AvelShaderProblem(extern.location(), "extern function " + extern.name() + " has no definition in the host code of this vertex layout"));
        }
        for (Resource resource : this.modules.get(AvelHostPrelude.PATH).resources()) {
            if (this.isNamedByHostText(resource)) this.reachResource(resource.id());
        }
    }

    /* Host text declares the samplers it reads itself; a word such as lightmap in avel_surface.lightmap names no texture. */
    private boolean isNamedByHostText(Resource resource) {
        return resource.id().module().equals(AvelHostPrelude.PATH) && !(resource.type() instanceof Opaque) && this.hostWords.contains(resource.id().name());
    }

    private static Set<String> identifiers(String text) {
        Set<String> words = new HashSet<>();
        Matcher matcher = IDENTIFIER.matcher(text);
        while (matcher.find()) words.add(matcher.group());
        return words;
    }

    /*
     * Externs and the prelude resources host text names keep their names in GLSL, because the host's text and binding use
     * them. Frame uniforms keep theirs too: they are members of a block without an instance name, whose other members are
     * reserved so that no declaration of the pack collides with them.
     */
    private void reserveHostNames(AvelShaderNames names, Map<SymbolId, String> interfaceNames) {
        for (Resource resource : this.linkedResources.values()) {
            boolean isNamedByHost = resource.id().module().equals(AvelHostPrelude.PATH) && AvelFrameLayout.contains(resource.id().name()) || this.isNamedByHostText(resource);
            if (!resource.isExtern() && !isNamedByHost) continue;
            names.reserve(resource.id().name());
            interfaceNames.put(resource.id(), resource.id().name());
        }
        for (Function function : this.linkedFunctions.values()) {
            if (function.body() == null) names.reserve(function.name());
        }
    }

    private AvelLinkedShader build(AvelShaderNames names, Map<SymbolId, String> interfaceNames, Map<String, String> structNames) {
        Map<SymbolId, String> symbolNames = new HashMap<>();
        Map<String, String> entryStructNames = new HashMap<>();
        for (SymbolId id : this.linkedResources.keySet()) symbolNames.put(id, interfaceNames.get(id));
        for (AvelLinkedShader.LinkedOption option : this.linkedOptions) symbolNames.put(option.option().id(), interfaceNames.get(option.option().id()));
        for (Struct struct : this.structs) entryStructNames.put(struct.qualifiedName(), structNames.get(struct.qualifiedName()));
        for (SymbolId id : this.linkedConstants.keySet()) symbolNames.put(id, names.allocate(id.name()));
        for (SymbolId id : this.linkedShared.keySet()) symbolNames.put(id, names.allocate(id.name()));
        this.linkedFunctions.forEach((id, function) -> symbolNames.put(id, function.body() == null ? function.name() : names.allocate(this.preferredNames.get(id))));
        List<Constant> constantList = new ArrayList<>(this.linkedConstants.values());
        List<Resource> resourceList = new ArrayList<>(this.linkedResources.values());
        List<Function> functionList = new ArrayList<>(this.linkedFunctions.values());
        List<AvelShaderVertexFormat.Attribute> vertexInputs = new ArrayList<>(this.readAttributes.values());
        vertexInputs.sort(Comparator.comparingInt(AvelShaderVertexFormat.Attribute::location));
        return new AvelLinkedShader(this.linkedEntry, this.structs, constantList, this.linkedOptions, resourceList, List.copyOf(this.linkedShared.values()), functionList, symbolNames, entryStructNames, vertexInputs, this.hostCode, this.readsAlphaTest, this.variantKey());
    }

    private void validateSpecialization() {
        this.specialization.values().forEach((id, value) -> {
            Option option = this.option(id);
            if (!option.type().equals(value.type())) throw new IllegalArgumentException("Option " + id + " is " + option.type() + ", not " + value.type());
            if (!option.values().isEmpty() && option.values().stream().noneMatch(allowed -> allowed.value() == value.value())) {
                throw new IllegalArgumentException("Option " + id + " does not allow " + literalText(value));
            }
        });
        for (SymbolId id : this.specialization.specializationConstants()) {
            if (this.option(id).isLive()) throw new IllegalArgumentException("Option " + id + " is live and cannot be a specialization constant");
        }
    }

    private Option option(SymbolId id) {
        Option option = this.options.get(id);
        if (option == null) throw new IllegalArgumentException("No option " + id);
        return option;
    }

    /** The entry's outputs its surviving code names, with the targets dispatched code writes appended in first write order. */
    private List<Output> targets(Entry entry) {
        List<Output> targets = new ArrayList<>();
        for (Output output : entry.targets()) {
            if (this.namedTargets.contains(output.target())) targets.add(output);
        }
        int nextLocation = 0;
        for (Output output : targets) nextLocation = Math.max(nextLocation, output.location() + 1);
        for (Map.Entry<SymbolId, AvelShaderType> written : this.dispatchedTargets.entrySet()) {
            if (targets.stream().noneMatch(output -> output.target().equals(written.getKey()))) targets.add(new Output(written.getKey(), written.getValue(), nextLocation++));
        }
        return targets;
    }

    private Stage stage() {
        return this.entries.get(this.entryName).stage();
    }

    /**
     * Links the instance of a function for its type arguments and the images its calls pass by argument index: GLSL wants
     * an image argument to match the memory and format qualifiers of its parameter, so such an instance reads the image
     * itself instead of taking it as a parameter.
     */
    private SymbolId instantiate(SymbolId id, List<AvelShaderType> typeArguments, Map<Integer, GlobalRef> images, boolean isDispatched, AvelShaderLocation location) {
        Function function = this.functions.get(id);
        StringBuilder key = new StringBuilder(id.name());
        if (!typeArguments.isEmpty()) key.append('<').append(String.join(",", typeArguments.stream().map(AvelShaderType::toString).toList())).append('>');
        images.forEach((index, image) -> key.append('[').append(index).append('=').append(image.id()).append(']'));
        SymbolId instance = new SymbolId(id.module(), key.toString());
        if (this.linkedFunctions.containsKey(instance)) return instance;
        if (this.activeFunctions.contains(instance)) {
            this.problems.add(new AvelShaderProblem(location, "Recursion is not supported by GLSL: " + this.cycle(instance)));
            return instance;
        }
        if (function.typeParameters().size() != typeArguments.size()) {
            this.problems.add(new AvelShaderProblem(location, id + " takes " + function.typeParameters().size() + " type arguments, not " + typeArguments.size()));
            return instance;
        }
        this.activeFunctions.add(instance);
        Map<Integer, GlobalRef> boundSlots = new HashMap<>();
        images.forEach((index, image) -> boundSlots.put(function.parameters().get(index).slot(), image));
        Function linked = new Rewriter(substitution(function, typeArguments), isDispatched, boundSlots).function(function, instance);
        this.activeFunctions.remove(instance);
        this.linkedFunctions.put(instance, linked);
        this.preferredNames.put(instance, this.preferredName(linked, typeArguments, images.values()));
        this.contributingModules.add(id.module());
        return instance;
    }

    private static Map<String, AvelShaderType> substitution(Function function, List<AvelShaderType> typeArguments) {
        Map<String, AvelShaderType> substitution = new HashMap<>();
        for (int i = 0; i < typeArguments.size(); i++) substitution.put(function.typeParameters().get(i).name(), typeArguments.get(i));
        return substitution;
    }

    private String cycle(SymbolId repeated) {
        List<String> path = new ArrayList<>();
        boolean inCycle = false;
        for (SymbolId id : this.activeFunctions) {
            if (id.equals(repeated)) inCycle = true;
            if (inCycle) path.add(id.toString());
        }
        path.add(repeated.toString());
        return String.join(" -> ", path);
    }

    /** Returns the function a call reaches: the instance of a generic function, or the implementation of an interface requirement. */
    private SymbolId resolve(Call call, List<AvelShaderType> typeArguments, Map<Integer, GlobalRef> images, boolean isDispatched) {
        SymbolId id = call.function();
        if (this.functions.containsKey(id)) return this.instantiate(id, typeArguments, images, isDispatched, call.location());
        int dot = id.name().lastIndexOf('.', id.name().indexOf('('));
        Interface required = dot < 0 ? null : this.interfaces.get(new SymbolId(id.module(), id.name().substring(0, dot)));
        if (required == null) {
            this.problems.add(new AvelShaderProblem(call.location(), "No function " + id));
            return id;
        }
        if (typeArguments.size() != 1 || !(typeArguments.get(0) instanceof Struct receiver)) {
            this.problems.add(new AvelShaderProblem(call.location(), "Interface call " + id + " needs one struct type argument, got " + typeArguments));
            return id;
        }
        SymbolId implementation = new SymbolId(receiver.module(), receiver.name() + id.name().substring(dot));
        if (!this.functions.containsKey(implementation)) {
            this.problems.add(new AvelShaderProblem(call.location(), receiver.qualifiedName() + " does not implement " + id));
            return id;
        }
        return this.instantiate(implementation, List.of(), images, true, call.location());
    }

    private void reachResource(SymbolId id) {
        Resource resource = this.resources.get(id);
        if (resource == null || this.linkedResources.containsKey(id) || this.linkedShared.containsKey(id)) return;
        if (resource.kind() == ResourceKind.SHARED) this.linkedShared.put(id, resource);
        else this.linkedResources.put(id, resource);
        this.contributingModules.add(id.module());
        if (resource.kind() == ResourceKind.UNIFORM_BLOCK || resource.kind() == ResourceKind.STORAGE_BUFFER) {
            for (AvelShaderType.Field field : ((Struct) resource.type()).fields()) this.reachType(field.type());
        } else {
            this.reachType(resource.type());
        }
    }

    private void reachType(AvelShaderType type) {
        if (type instanceof Array array) this.reachType(array.element());
        if (!(type instanceof Struct struct) || this.reachedStructs.containsKey(struct.qualifiedName())) return;
        List<AvelShaderType.Field> fields = new ArrayList<>(struct.fields().size());
        for (AvelShaderType.Field field : struct.fields()) fields.add(new AvelShaderType.Field(field.name(), this.sized(field.type())));
        this.reachedStructs.put(struct.qualifiedName(), new Struct(struct.module(), struct.name(), fields, struct.interfaces()));
        this.contributingModules.add(struct.module());
        for (AvelShaderType.Field field : fields) this.reachType(field.type());
    }

    /** Replaces every array whose length comes from options by an array of the folded length. */
    private AvelShaderType sized(AvelShaderType type) {
        if (!(type instanceof Array array)) return type;
        AvelShaderType element = this.sized(array.element());
        if (array.lengthOf() == null) return element == array.element() ? array : new Array(element, array.length());
        return new Array(element, this.foldLength(array.lengthOf()));
    }

    /* GLSL needs an array length while compiling, so the options behind it must fold; they enter the variant key as folded values. */
    private int foldLength(String lengthOf) {
        int colon = lengthOf.lastIndexOf(':');
        SymbolId id = new SymbolId(lengthOf.substring(0, colon), lengthOf.substring(colon + 1));
        Expression folded = new Rewriter(Map.of(), false).expression(new GlobalRef(id, AvelShaderType.INT, 0, null));
        if (folded instanceof Literal literal) return (int) literal.integerValue();
        throw new IllegalArgumentException("Array length " + id + " reads a live option or a specialization constant and cannot size an array");
    }

    private AvelOptionMode mode(Option option) {
        if (this.foldsLiveOptions && option.isLive()) return AvelOptionMode.CONSTANT;
        if (this.readsOptionsLive || option.isLive()) return AvelOptionMode.LIVE;
        if (this.specialization.specializationConstants().contains(option.id())) return AvelOptionMode.SPECIALIZATION;
        return AvelOptionMode.CONSTANT;
    }

    private List<Struct> orderStructs() {
        List<Struct> ordered = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (Struct struct : this.reachedStructs.values()) this.orderStruct(struct, visited, ordered);
        return ordered;
    }

    private void orderStruct(AvelShaderType type, Set<String> visited, List<Struct> ordered) {
        if (type instanceof Array array) {
            this.orderStruct(array.element(), visited, ordered);
            return;
        }
        if (!(type instanceof Struct struct) || !visited.add(struct.qualifiedName())) return;
        for (AvelShaderType.Field field : struct.fields()) this.orderStruct(field.type(), visited, ordered);
        ordered.add(struct);
        this.contributingModules.add(struct.module());
    }

    private AvelShaderVariantKey variantKey() {
        List<String> moduleKeys = new ArrayList<>();
        for (String module : this.contributingModules) {
            if (!this.formatModules.contains(module)) moduleKeys.add(module + "@" + this.modules.get(module).hash());
        }
        Set<String> optionKeys = new TreeSet<>();
        this.reachedOptions.forEach((id, mode) -> {
            if (mode != AvelOptionMode.LIVE) optionKeys.add(AvelShaderVariantKey.optionEntry(this.options.get(id), this.specialization));
        });
        if (this.readsDimension) optionKeys.add(AvelShaderVariantKey.dimensionEntry(this.specialization));
        this.readMaterials.forEach((id, value) -> optionKeys.add(AvelShaderVariantKey.materialEntry(id, value)));
        for (String input : this.readVertexInputs) optionKeys.add(AvelShaderVariantKey.vertexInputEntry(input, this.specialization));
        return new AvelShaderVariantKey(this.entryName, moduleKeys, new ArrayList<>(optionKeys));
    }

    /* A "*" dimension holds in every dimension no other declaration names, including an unknown one. */
    private boolean isIn(Dimension dimension) {
        String current = this.specialization.dimension();
        if (current == null) return dimension.ids().contains("*");
        if (dimension.ids().contains(current)) return true;
        if (!dimension.ids().contains("*")) return false;
        for (Dimension other : this.dimensions.values()) {
            if (other.ids().contains(current)) return false;
        }
        return true;
    }

    private Literal optionValue(Option option) {
        return this.specialization.values().getOrDefault(option.id(), option.defaultValue());
    }

    static String literalText(Literal literal) {
        Scalar scalar = literal.type().scalar();
        if (scalar == Scalar.BOOL) return Boolean.toString(literal.booleanValue());
        if (scalar == Scalar.FLOAT) return Float.toString((float) literal.value());
        return Long.toString(literal.integerValue());
    }

    /** An overload carries its parameter types and a generic instance its type arguments, so emitted names say which one runs. */
    private String preferredName(Function linked, List<AvelShaderType> typeArguments, Collection<GlobalRef> images) {
        StringBuilder name = new StringBuilder(linked.name());
        for (AvelShaderType argument : typeArguments) name.append('_').append(typeName(argument));
        for (GlobalRef image : images) name.append('_').append(image.id().name());
        if (!typeArguments.isEmpty() || !images.isEmpty() || !this.overloadedNames.contains(linked.id().module() + ":" + linked.name())) return name.toString();
        for (Local parameter : linked.parameters()) {
            if (!parameter.name().equals("this")) name.append('_').append(typeName(parameter.type()));
        }
        return name.toString();
    }

    private static String typeName(AvelShaderType type) {
        if (type instanceof Struct struct) return struct.name();
        if (type instanceof Array array) return typeName(array.element()) + "Array" + array.length();
        if (type instanceof Opaque opaque) return opaque.name();
        return type.toString();
    }

    /** A vector constructed from one scalar literal per component. */
    private static boolean isLiteralVector(Construct construct) {
        if (!(construct.type() instanceof Numeric numeric) || !numeric.isVector() || construct.arguments().size() != numeric.componentCount()) return false;
        return construct.arguments().stream().allMatch(argument -> argument instanceof Literal);
    }

    private static boolean ends(Statement statement) {
        return statement instanceof Return || statement instanceof Discard || statement instanceof Break || statement instanceof Continue;
    }

    /**
     * Rewrites one function body: substitutes type parameters, folds constant options and constants, removes dead code and
     * replaces calls with their linked instances. Returns null from a statement visit when the statement disappears.
     */
    private final class Rewriter implements Expression.Visitor<Expression>, Statement.Visitor<Statement> {
        private final Map<String, AvelShaderType> substitution;
        /** Set for code reached through an interface requirement, whose stage rules the linker checks. */
        private final boolean isDispatched;
        private final Map<Integer, Local> locals = new HashMap<>();
        /** Image parameters by slot that this instance reads as the image its calls pass. */
        private final Map<Integer, GlobalRef> boundImages;
        /** Set once the rewritten code reads a live option, which keeps a constant out of {@code const} declarations. */
        private boolean readsLiveOption;

        private Rewriter(Map<String, AvelShaderType> substitution, boolean isDispatched) {
            this(substitution, isDispatched, Map.of());
        }

        private Rewriter(Map<String, AvelShaderType> substitution, boolean isDispatched, Map<Integer, GlobalRef> boundImages) {
            this.substitution = substitution;
            this.isDispatched = isDispatched;
            this.boundImages = boundImages;
        }

        private void violation(AvelShaderLocation location, String message) {
            AvelShaderLinker.this.problems.add(new AvelShaderProblem(location, message + ", which " + AvelShaderLinker.this.entryName + " cannot use"));
        }

        /** Checks a write to an lvalue whose root is a stage built-in or a target. */
        private void checkWrite(Expression target) {
            Expression root = target;
            while (true) {
                if (root instanceof Field field) root = field.base();
                else if (root instanceof Index index) root = index.base();
                else if (root instanceof Swizzle swizzle) root = swizzle.base();
                else break;
            }
            if (!(root instanceof BuiltinRef builtin)) return;
            AvelShaderStageBuiltins.Builtin here = AvelShaderLinker.this.stageBuiltins.get(builtin.name());
            if (here == null || !here.isWritable()) this.violation(target.location(), "writing " + builtin.name());
        }

        private Function function(Function function, SymbolId id) {
            List<Local> parameters = new ArrayList<>();
            for (Local parameter : function.parameters()) {
                if (!this.boundImages.containsKey(parameter.slot())) parameters.add(this.local(parameter));
            }
            AvelShaderType returnType = this.type(function.returnType());
            Block body = function.body() == null ? null : (Block) this.visitBlock(function.body());
            return new Function(id, function.name(), List.of(), parameters, returnType, body, function.location());
        }

        private AvelShaderType type(AvelShaderType type) {
            AvelShaderType substituted = this.substitute(type);
            AvelShaderLinker.this.reachType(substituted);
            return substituted;
        }

        private AvelShaderType substitute(AvelShaderType type) {
            if (type instanceof Parameter parameter) {
                AvelShaderType argument = this.substitution.get(parameter.name());
                if (argument == null) throw new IllegalStateException("Type parameter " + parameter.name() + " has no argument");
                return argument;
            }
            if (type instanceof Array array) {
                AvelShaderType element = this.substitute(array.element());
                if (array.lengthOf() != null) return new Array(element, AvelShaderLinker.this.foldLength(array.lengthOf()));
                return element == array.element() ? array : new Array(element, array.length());
            }
            return type;
        }

        private Local local(Local local) {
            return this.locals.computeIfAbsent(local.slot(), slot -> new Local(slot, local.name(), this.type(local.type()), local.qualifier()));
        }

        private Expression expression(Expression expression) {
            return expression == null ? null : expression.accept(this);
        }

        private List<Expression> expressions(List<Expression> expressions) {
            List<Expression> rewritten = new ArrayList<>(expressions.size());
            for (Expression expression : expressions) rewritten.add(expression.accept(this));
            return rewritten;
        }

        private Statement statement(Statement statement) {
            return statement == null ? null : statement.accept(this);
        }

        private List<Statement> statements(List<Statement> statements) {
            List<Statement> rewritten = new ArrayList<>(statements.size());
            for (Statement statement : statements) {
                Statement result = statement.accept(this);
                if (result == null) continue;
                rewritten.add(result);
                if (ends(result)) break;
            }
            return rewritten;
        }

        @Override
        public Expression visitLiteral(Literal expression) {
            return expression;
        }

        @Override
        public Expression visitLocalRef(LocalRef expression) {
            GlobalRef image = this.boundImages.get(expression.local().slot());
            if (image != null) return image;
            return new LocalRef(this.local(expression.local()), expression.location());
        }

        @Override
        public Expression visitGlobalRef(GlobalRef expression) {
            SymbolId id = expression.id();
            if (id.equals(ENTITY_COLOR) && AvelShaderLinker.this.specialization.vertexFormat().forwardsEntityColor()) {
                if (AvelShaderLinker.this.stage() == Stage.VERTEX) return this.vertexInput(AvelShaderVertexInput.ENTITY_COLOR, expression.type(), expression.location());
                if (AvelShaderLinker.this.forwards) return new LocalRef(AvelShaderLinker.this.forwarded(AvelShaderVertexInput.ENTITY_COLOR, expression.type()), expression.location());
            }
            Option option = AvelShaderLinker.this.options.get(id);
            if (option != null) return this.option(option, expression);
            Constant constant = AvelShaderLinker.this.constants.get(id);
            if (constant != null) return this.constant(constant, expression);
            Dimension dimension = AvelShaderLinker.this.dimensions.get(id);
            if (dimension != null) return this.dimension(dimension, expression);
            Integer material = AvelShaderLinker.this.materialIds.get(id);
            if (material != null) {
                AvelShaderLinker.this.readMaterials.put(id, material);
                return new Literal(AvelShaderType.INT, material, expression.location());
            }
            Resource resource = AvelShaderLinker.this.resources.get(id);
            if (resource == null) {
                AvelShaderLinker.this.problems.add(new AvelShaderProblem(expression.location(), "No declaration " + id));
                return expression;
            }
            AvelShaderLinker.this.reachResource(id);
            if (resource.kind() == ResourceKind.SHARED && AvelShaderLinker.this.stage() != Stage.COMPUTE) this.violation(expression.location(), "shared " + id.name());
            boolean isOutput = resource.kind() == ResourceKind.TARGET && !(expression.type() instanceof Opaque);
            if (isOutput && this.isDispatched) this.writeTarget(resource, expression);
            else if (isOutput) AvelShaderLinker.this.namedTargets.add(id);
            return expression;
        }

        private Expression dimension(Dimension dimension, GlobalRef reference) {
            AvelShaderLinker.this.readsDimension = true;
            AvelShaderLinker.this.contributingModules.add(dimension.id().module());
            return new Literal(AvelShaderType.BOOL, AvelShaderLinker.this.isIn(dimension) ? 1 : 0, reference.location());
        }

        private void writeTarget(Resource target, GlobalRef reference) {
            boolean canWrite = AvelShaderLinker.this.block == AvelShaderStageBuiltins.Block.PASS && AvelShaderLinker.this.stage() == Stage.FRAGMENT;
            if (canWrite) AvelShaderLinker.this.dispatchedTargets.putIfAbsent(target.id(), reference.type());
            else this.violation(reference.location(), "writing target " + target.id().name());
        }

        private Expression option(Option option, GlobalRef reference) {
            AvelOptionMode mode = AvelShaderLinker.this.mode(option);
            AvelShaderLinker.this.reachedOptions.putIfAbsent(option.id(), mode);
            AvelShaderLinker.this.contributingModules.add(option.id().module());
            if (mode == AvelOptionMode.LIVE) this.readsLiveOption = true;
            if (mode != AvelOptionMode.CONSTANT) return reference;
            Literal value = AvelShaderLinker.this.optionValue(option);
            return new Literal(value.type(), value.value(), reference.location());
        }

        /* A constant that folds to a literal is inlined; one reading a live option is inlined as an expression, because a
           GLSL const initializer cannot read a uniform; any other becomes a const declaration. */
        private Expression constant(Constant constant, GlobalRef reference) {
            SymbolId id = constant.id();
            Expression value = AvelShaderLinker.this.constantValues.get(id);
            if (value == null) {
                if (!AvelShaderLinker.this.activeConstants.add(id)) {
                    AvelShaderLinker.this.problems.add(new AvelShaderProblem(constant.location(), "Constant " + id + " depends on itself"));
                    return reference;
                }
                Rewriter rewriter = new Rewriter(Map.of(), false);
                Expression folded = rewriter.expression(constant.value());
                AvelShaderLinker.this.activeConstants.remove(id);
                this.readsLiveOption |= rewriter.readsLiveOption;
                if (folded instanceof Literal || rewriter.readsLiveOption) {
                    value = folded;
                } else {
                    AvelShaderLinker.this.linkedConstants.put(id, new Constant(id, constant.type(), folded, constant.location()));
                    AvelShaderLinker.this.reachType(constant.type());
                    value = new GlobalRef(id, constant.type(), 0, constant.location());
                }
                AvelShaderLinker.this.constantValues.put(id, value);
                AvelShaderLinker.this.contributingModules.add(id.module());
            }
            if (value instanceof Literal literal) return new Literal(literal.type(), literal.value(), reference.location());
            if (value instanceof GlobalRef) return new GlobalRef(id, reference.type(), 0, reference.location());
            return value;
        }

        @Override
        public Expression visitBuiltinRef(BuiltinRef expression) {
            if (this.isDispatched) {
                boolean exists = expression.name().startsWith("hover.") ? AvelShaderLinker.this.block == AvelShaderStageBuiltins.Block.LAYER : AvelShaderLinker.this.stageBuiltins.containsKey(expression.name());
                if (!exists) this.violation(expression.location(), expression.name());
            }
            if (expression.name().equals(AvelShaderStageBuiltins.ALPHA_TESTED)) AvelShaderLinker.this.readsAlphaTest = true;
            AvelShaderVertexInput input = AvelShaderVertexInput.of(expression.name());
            if (input == null) return expression;
            return this.vertexInput(input, expression.type(), expression.location());
        }

        /** A read of {@code input}: decoded, then passed through the format's scene function of it when there is one. */
        private Expression vertexInput(AvelShaderVertexInput input, AvelShaderType type, AvelShaderLocation location) {
            Function scene = AvelShaderLinker.this.specialization.vertexFormat().scene().function(input);
            if (scene == null) return this.decoded(input, type, location);
            if (!scene.returnType().equals(type)) throw new IllegalArgumentException(scene.id() + " returns " + scene.returnType() + ", not the " + type + " of " + input.builtin);
            AvelShaderLinker.this.readVertexInputs.add(input.builtin);
            List<Expression> arguments = new ArrayList<>(scene.parameters().size());
            for (Local parameter : scene.parameters()) arguments.add(this.decoded(AvelShaderVertexInput.member(parameter.name()), parameter.type(), location));
            SymbolId function = AvelShaderLinker.this.instantiate(scene.id(), List.of(), Map.of(), this.isDispatched, location);
            return new Call(function, List.of(), arguments, type, location);
        }

        private Expression decoded(AvelShaderVertexInput input, AvelShaderType type, AvelShaderLocation location) {
            AvelShaderLinker.this.readVertexInputs.add(input.builtin);
            AvelShaderVertexFormat.Decode decode = AvelShaderLinker.this.specialization.vertexFormat().decode(input);
            if (decode == null) return input.defaultValue((Numeric) type, location);
            if (!decode.function().returnType().equals(type)) throw new IllegalArgumentException(decode.function().id() + " returns " + decode.function().returnType() + ", not the " + type + " of " + input.builtin);
            List<Expression> arguments = new ArrayList<>(decode.arguments().size());
            for (AvelShaderVertexFormat.Attribute attribute : decode.arguments()) {
                AvelShaderLinker.this.readAttributes.put(attribute.name(), attribute);
                arguments.add(new BuiltinRef(AvelShaderVertexFormat.ATTRIBUTE_PREFIX + attribute.name(), attribute.type(), location));
            }
            SymbolId function = AvelShaderLinker.this.instantiate(decode.function().id(), List.of(), Map.of(), this.isDispatched, location);
            return new Call(function, List.of(), arguments, type, location);
        }

        @Override
        public Expression visitUnary(Unary expression) {
            UnaryOperator operator = expression.operator();
            boolean writes = operator == UnaryOperator.PRE_INCREMENT || operator == UnaryOperator.PRE_DECREMENT || operator == UnaryOperator.POST_INCREMENT || operator == UnaryOperator.POST_DECREMENT;
            if (this.isDispatched && writes) this.checkWrite(expression.operand());
            Expression operand = this.expression(expression.operand());
            if (operand instanceof Literal literal) {
                Literal folded = AvelShaderFolding.unary(expression.operator(), literal, expression.location());
                if (folded != null) return folded;
            }
            return new Unary(expression.operator(), operand, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitBinary(Binary expression) {
            Expression left = this.expression(expression.left());
            BinaryOperator operator = expression.operator();
            boolean shortCircuits = operator == BinaryOperator.AND || operator == BinaryOperator.OR;
            if (shortCircuits && left instanceof Literal literal) {
                boolean decides = literal.booleanValue() == (operator == BinaryOperator.OR);
                if (decides) return new Literal(AvelShaderType.BOOL, literal.value(), expression.location());
                return this.expression(expression.right());
            }
            Expression right = this.expression(expression.right());
            if (left instanceof Literal leftLiteral && right instanceof Literal rightLiteral) {
                Literal folded = AvelShaderFolding.binary(operator, leftLiteral, rightLiteral, expression.type(), expression.location());
                if (folded != null) return folded;
            }
            return new Binary(operator, left, right, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitAssign(Assign expression) {
            if (this.isDispatched) this.checkWrite(expression.target());
            Expression target = this.expression(expression.target());
            Expression value = this.expression(expression.value());
            return new Assign(expression.operator(), target, value, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitConditional(Conditional expression) {
            Expression condition = this.expression(expression.condition());
            if (condition instanceof Literal literal) return this.expression(literal.booleanValue() ? expression.whenTrue() : expression.whenFalse());
            Expression whenTrue = this.expression(expression.whenTrue());
            Expression whenFalse = this.expression(expression.whenFalse());
            return new Conditional(condition, whenTrue, whenFalse, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitCall(Call expression) {
            List<AvelShaderType> typeArguments = new ArrayList<>();
            for (AvelShaderType argument : expression.typeArguments()) typeArguments.add(this.type(argument));
            Map<Integer, GlobalRef> images = new LinkedHashMap<>();
            List<Expression> arguments = new ArrayList<>();
            List<Expression> rewritten = this.expressions(expression.arguments());
            for (int i = 0; i < rewritten.size(); i++) {
                if (rewritten.get(i) instanceof GlobalRef image && image.type() instanceof Opaque opaque && opaque.kind() == AvelShaderType.Kind.IMAGE) images.put(i, image);
                else arguments.add(rewritten.get(i));
            }
            SymbolId function = AvelShaderLinker.this.resolve(expression, typeArguments, images, this.isDispatched);
            return new Call(function, List.of(), arguments, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitBuiltinCall(BuiltinCall expression) {
            if (this.isDispatched) {
                AvelShaderBuiltins.Signature signature = AvelShaderBuiltins.overloads(expression.name()).get(0);
                if (signature.isRestricted() && !signature.stages().contains(AvelShaderLinker.this.stage())) this.violation(expression.location(), expression.name());
            }
            if (this.isAlbedoLookup(expression)) {
                AvelShaderVertexFormat format = AvelShaderLinker.this.specialization.vertexFormat();
                Set<String> hostValues = format.fragmentHostCode().values();
                if (hostValues.contains(AvelShaderHostCode.ALBEDO)) return new BuiltinRef(AvelShaderHostCode.ALBEDO, expression.type(), expression.location());
                if (hostValues.contains(AvelShaderHostCode.ALBEDO_LOD_BIAS)) return this.biased(expression, new BuiltinRef(AvelShaderHostCode.ALBEDO_LOD_BIAS, AvelShaderType.FLOAT, expression.location()));
                if (AvelShaderLinker.this.forwards && format.decode(AvelShaderVertexInput.ALBEDO_LOD_BIAS) != null) return this.biased(expression, new LocalRef(AvelShaderLinker.this.forwarded(AvelShaderVertexInput.ALBEDO_LOD_BIAS, AvelShaderType.FLOAT), expression.location()));
            }
            return new BuiltinCall(expression.name(), this.expressions(expression.arguments()), this.type(expression.type()), expression.location());
        }

        private boolean isAlbedoLookup(BuiltinCall call) {
            boolean isLookup = AvelShaderLinker.this.stage() == Stage.FRAGMENT && ALBEDO_LOOKUPS.contains(call.name());
            return isLookup && call.arguments().get(0) instanceof GlobalRef sampler && sampler.id().equals(ALBEDO_TEXTURE);
        }

        /* The lookup with the albedo LOD bias of the vertex added, as fragment_albedo_mipmap_lookups.glsl does on the GLSL path. */
        private Expression biased(BuiltinCall lookup, Expression bias) {
            AvelShaderLocation location = lookup.location();
            List<Expression> arguments = new ArrayList<>(this.expressions(lookup.arguments()));
            if (lookup.name().equals("textureGrad")) {
                Expression scale = new BuiltinCall("exp2", List.of(bias), AvelShaderType.FLOAT, location);
                for (int i = 2; i <= 3; i++) arguments.set(i, new Binary(BinaryOperator.MULTIPLY, arguments.get(i), scale, arguments.get(i).type(), location));
            } else if (arguments.size() == 2) {
                arguments.add(bias);
            } else {
                arguments.set(2, new Binary(BinaryOperator.ADD, arguments.get(2), bias, AvelShaderType.FLOAT, location));
            }
            return new BuiltinCall(lookup.name(), arguments, this.type(lookup.type()), location);
        }

        @Override
        public Expression visitConstruct(Construct expression) {
            AvelShaderType type = this.type(expression.type());
            List<Expression> arguments = this.expressions(expression.arguments());
            if (type instanceof Numeric numeric && arguments.size() == 1 && arguments.get(0) instanceof Literal literal) {
                Literal folded = AvelShaderFolding.convert(numeric, literal, expression.location());
                if (folded != null) return folded;
            }
            return new Construct(type, arguments, expression.location());
        }

        @Override
        public Expression visitConvert(Convert expression) {
            AvelShaderType type = this.type(expression.type());
            Expression value = this.expression(expression.value());
            if (type instanceof Numeric numeric && value instanceof Literal literal) {
                Literal folded = AvelShaderFolding.convert(numeric, literal, expression.location());
                if (folded != null) return folded;
            }
            return new Convert(type, value, expression.location());
        }

        @Override
        public Expression visitIndex(Index expression) {
            Expression base = this.expression(expression.base());
            Expression index = this.expression(expression.index());
            return new Index(base, index, this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitField(Field expression) {
            return new Field(this.expression(expression.base()), expression.name(), this.type(expression.type()), expression.location());
        }

        @Override
        public Expression visitSwizzle(Swizzle expression) {
            Expression base = this.expression(expression.base());
            if (base instanceof Construct construct && isLiteralVector(construct)) return this.pick(construct, expression);
            return new Swizzle(base, expression.components(), this.type(expression.type()), expression.location());
        }

        /* Selects components of a vector built from scalar literals, such as a folded vertex input default. */
        private Expression pick(Construct vector, Swizzle swizzle) {
            List<Expression> components = new ArrayList<>(swizzle.components().length());
            for (char component : swizzle.components().toCharArray()) {
                Literal literal = (Literal) vector.arguments().get(SWIZZLE_COMPONENTS.indexOf(component) % 4);
                components.add(new Literal(literal.type(), literal.value(), swizzle.location()));
            }
            if (components.size() == 1) return components.get(0);
            return new Construct(this.type(swizzle.type()), components, swizzle.location());
        }

        @Override
        public Statement visitBlock(Block statement) {
            return new Block(this.statements(statement.statements()), statement.location());
        }

        @Override
        public Statement visitDeclare(Declare statement) {
            Local local = this.local(statement.local());
            return new Declare(local, this.expression(statement.initializer()), statement.location());
        }

        @Override
        public Statement visitEvaluate(Evaluate statement) {
            return new Evaluate(this.expression(statement.expression()), statement.location());
        }

        @Override
        public Statement visitIf(If statement) {
            Expression condition = this.expression(statement.condition());
            if (condition instanceof Literal literal) return this.statement(literal.booleanValue() ? statement.then() : statement.otherwise());
            Statement then = this.statement(statement.then());
            Statement otherwise = this.statement(statement.otherwise());
            if (then == null) then = new Block(List.of(), statement.then().location());
            return new If(condition, then, otherwise, statement.location());
        }

        @Override
        public Statement visitFor(For statement) {
            List<Statement> init = this.statements(statement.init());
            Expression condition = this.expression(statement.condition());
            if (condition instanceof Literal literal && !literal.booleanValue()) return init.isEmpty() ? null : new Block(init, statement.location());
            Expression update = this.expression(statement.update());
            Statement body = this.statement(statement.body());
            if (body == null) body = new Block(List.of(), statement.body().location());
            return new For(init, condition, update, body, statement.location());
        }

        @Override
        public Statement visitWhile(While statement) {
            Expression condition = this.expression(statement.condition());
            if (condition instanceof Literal literal && !literal.booleanValue()) return null;
            Statement body = this.statement(statement.body());
            if (body == null) body = new Block(List.of(), statement.body().location());
            return new While(condition, body, statement.location());
        }

        @Override
        public Statement visitDoWhile(DoWhile statement) {
            Statement body = this.statement(statement.body());
            if (body == null) body = new Block(List.of(), statement.body().location());
            return new DoWhile(body, this.expression(statement.condition()), statement.location());
        }

        @Override
        public Statement visitSwitch(Switch statement) {
            Expression selector = this.expression(statement.selector());
            List<Case> cases = new ArrayList<>(statement.cases().size());
            for (Case group : statement.cases()) cases.add(new Case(group.labels(), group.isDefault(), this.statements(group.statements())));
            return new Switch(selector, cases, statement.location());
        }

        @Override
        public Statement visitReturn(Return statement) {
            return new Return(this.expression(statement.value()), statement.location());
        }

        @Override
        public Statement visitDiscard(Discard statement) {
            if (this.isDispatched && AvelShaderLinker.this.stage() != Stage.FRAGMENT) this.violation(statement.location(), "discard");
            return statement;
        }

        @Override
        public Statement visitBreak(Break statement) {
            return statement;
        }

        @Override
        public Statement visitContinue(Continue statement) {
            return statement;
        }
    }
}
