package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.convert.AvelSourcePreprocessor.DrawBuffers;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Arm;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Assign;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Block;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.BlockItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Case;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Choice;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ChoiceItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declaration;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declarator;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.DefineItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.DoWhile;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Empty;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ExprStmt;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.For;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.FunctionItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.If;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Index;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Item;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Jump;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.LayoutItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Macro;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Member;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Note;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Parameter;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Postfix;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Sequence;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Stmt;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.StructItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Switch;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Ternary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Type;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Unary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.VariableItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.While;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import dev.elifian.avel.common.shader.check.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.check.AvelShaderTypes;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the parsed stages of one Iris program into an AvelSL pass body and the module-level items it needs. Pack globals
 * become stage locals handed to the functions that use them, Iris built-ins become AvelSL ones, and fragment outputs
 * become writes to the targets the program draws into.
 */
final class AvelProgramTranslator {
    /** A compute program comes in as the fragment stage of its {@link Input}, without a vertex one. */
    enum Shape { FULLSCREEN, SCENE, COMPUTE }

    enum StageKind { VERTEX, FRAGMENT, COMPUTE }

    /**
     * Names the whole pack provides, shared by every program.
     *
     * @param bufferSizes size attributes of the shaders.properties {@code bufferObject.N} entries by binding
     * @param buffers storage blocks the programs declare, by block name; translation adds to it
     */
    record Context(Map<String, AvelShaderType> host, Set<String> hostConstants, Map<String, AvelShaderType> packGlobals, Map<String, String> renames, Set<String> constants, Predicate<Expr> holdsByDefault, Map<Integer, String> bufferSizes, Map<String, PackBuffer> buffers) {
    }

    /** An AvelSL buffer made of a storage block; the block's members are read by their own names. */
    record PackBuffer(String declaration, List<String> members) {
    }

    record Stage(String file, List<Item> items, List<DrawBuffers> drawBuffers) {
    }

    /**
     * @param targetPrefix the name fragment output {@code i} writes is this prefix and the buffer number; null for the
     *     final pass, which writes the screen
     * @param targetCount the outputs a program without a DRAWBUFFERS comment writes
     * @param alphaTest the test Iris adds to the fragment shader, null where it adds none
     */
    record Input(String name, Shape shape, Stage vertex, Stage fragment, String targetPrefix, int targetCount, AlphaTest alphaTest) {
    }

    /**
     * Iris's fixed-function alpha test of output 0 in a compatibility profile scene program: the host's test of each
     * draw, or the pack's {@code alphaTest.<program>} directive for every draw when {@code directive} is not null.
     */
    record AlphaTest(AvelAlphaTest directive) {
        static final AlphaTest HOST = new AlphaTest(null);
    }

    /** The target an output writes when {@code condition} holds, null for always; a null {@code name} writes nowhere. */
    private record Target(Expr condition, String name) {
    }

    /** A module-level item; {@code key} tells overloads apart and {@code references} names everything it uses. */
    record Helper(String file, int line, String key, String name, String text, Set<String> references) {
    }

    record Output(List<Helper> helpers, String body, Set<String> references, Set<String> written, Set<String> unprovided, List<String> notes, List<String> problems) {
    }

    private static final Map<String, AvelShaderType> STAGE_VALUES = Map.ofEntries(Map.entry("vertex.position", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("vertex.color", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("vertex.uv0", AvelShaderTypes.vector(Scalar.FLOAT, 2)), Map.entry("vertex.uv2", AvelShaderTypes.vector(Scalar.FLOAT, 2)), Map.entry("vertex.normal", AvelShaderTypes.vector(Scalar.FLOAT, 3)), Map.entry("vertex.entity", AvelShaderTypes.vector(Scalar.INT, 2)), Map.entry("vertex.midTex", AvelShaderTypes.vector(Scalar.FLOAT, 2)), Map.entry("vertex.midBlock", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("vertex.tangent", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("vertex.id", AvelShaderType.INT), Map.entry("vertex.instance", AvelShaderType.INT), Map.entry("vertex.dhMaterial", AvelShaderType.INT), Map.entry("position", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("fragment.coord", AvelShaderTypes.vector(Scalar.FLOAT, 4)), Map.entry("compute.id", AvelShaderTypes.vector(Scalar.UINT, 3)), Map.entry("compute.local", AvelShaderTypes.vector(Scalar.UINT, 3)), Map.entry("compute.group", AvelShaderTypes.vector(Scalar.UINT, 3)), Map.entry("compute.index", AvelShaderType.UINT), Map.entry("compute.groups", AvelShaderTypes.vector(Scalar.UINT, 3)), Map.entry("fragment.depth", AvelShaderType.FLOAT), Map.entry("fragment.front", AvelShaderType.BOOL), Map.entry("screen.uv", AvelShaderTypes.vector(Scalar.FLOAT, 2)), Map.entry("screen.color", AvelShaderTypes.vector(Scalar.FLOAT, 4)));
    private static final Map<String, String> TEXTURE_FUNCTIONS = Map.ofEntries(Map.entry("texture2D", "texture"), Map.entry("texture3D", "texture"), Map.entry("textureCube", "texture"), Map.entry("texture1D", "texture"), Map.entry("texture2DRect", "texture"), Map.entry("texture2DLod", "textureLod"), Map.entry("texture3DLod", "textureLod"), Map.entry("textureCubeLod", "textureLod"), Map.entry("texture1DLod", "textureLod"), Map.entry("texture2DLodEXT", "textureLod"), Map.entry("texture2DLodARB", "textureLod"), Map.entry("texture2DProj", "textureProj"), Map.entry("texture3DProj", "textureProj"), Map.entry("texture2DProjLod", "textureProjLod"), Map.entry("texture1DProj", "textureProj"), Map.entry("texture2DRectProj", "textureProj"), Map.entry("texture1DProjLod", "textureProjLod"), Map.entry("texture3DProjLod", "textureProjLod"), Map.entry("texelFetch1D", "texelFetch"), Map.entry("texelFetch2D", "texelFetch"), Map.entry("texelFetch3D", "texelFetch"), Map.entry("texelFetch2DRect", "texelFetch"), Map.entry("textureSize1D", "textureSize"), Map.entry("textureSize2D", "textureSize"), Map.entry("textureSize3D", "textureSize"), Map.entry("textureSizeCube", "textureSize"), Map.entry("textureSize2DRect", "textureSize"), Map.entry("texture2DGrad", "textureGrad"), Map.entry("texture2DGradARB", "textureGrad"), Map.entry("texture2DGradEXT", "textureGrad"), Map.entry("texture3DGrad", "textureGrad"), Map.entry("textureCubeGrad", "textureGrad"));
    private static final Set<String> SHADOW_FUNCTIONS = Set.of("shadow2D", "shadow2DLod", "shadow2DProj", "shadow2DProjLod", "shadow2DGrad");
    private static final Pattern TEXTURE_TYPE = Pattern.compile("[iu]?(sampler|image)\\w+");
    private static final Pattern TEXTURE_FUNCTION = Pattern.compile("(texture|texel|image)\\w*");
    private static final Pattern LOCATION = Pattern.compile("location\\s*=\\s*(\\d+)");
    private static final Pattern LOCAL_SIZE = Pattern.compile("local_size_([xyz])\\s*=\\s*(\\d+)");
    private static final Pattern BINDING = Pattern.compile("binding\\s*=\\s*(\\d+)");
    private static final Set<String> SWIZZLE_FIRST = Set.of("x", "r", "s");
    private static final Set<String> INTEGER_TYPES = Set.of("int", "uint", "ivec2", "ivec3", "ivec4", "uvec2", "uvec3", "uvec4");
    private static final Set<String> UNSUPPORTED_INPUTS = Set.of("at_velocity", "vaUV1", "mc_chunkFade");
    private static final Expr LIGHTMAP_MATRIX = AvelSourceParser.expression(AvelSourceLexer.tokenize("mat4(vec4(0.00390625, 0.0, 0.0, 0.0), vec4(0.0, 0.00390625, 0.0, 0.0), vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0))", ""));
    private static final Expr LIGHTMAP_COORD = parse("vec4(vertex.uv2 * 256.0 - 8.0, 0.0, 1.0)");
    private static final Expr FULLSCREEN_VERTEX = parse("vec4(screen.uv * 2.0 - 1.0, 0.0, 1.0)");

    private final Context context;
    private final Input input;
    private final List<String> notes = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    /** Textures the pack declares but Avel lacks, by name; a problem only when code that survives reads them. */
    private final Map<String, String> missingTextures = new LinkedHashMap<>();
    /** Conjuncts of the option conditions around the statement being rewritten, for picking the DRAWBUFFERS in force. */
    private final List<Expr> optionPath = new ArrayList<>();
    /** Conjuncts of the option condition a function is declared under, by its key; its body is read under them. */
    private final Map<String, List<Expr>> declaredUnder = new HashMap<>();
    /** Names read so far that resolve to nothing, so a branch can tell whether its own code reads one. */
    private int undeclaredReads;
    private String lastUndeclared;
    /** The target {@code gl_FragData} of one index stands for while one branch of a split write is rewritten. */
    private final Map<Integer, String> splitTargets = new HashMap<>();
    /** Uniforms read as 0 because Avel does not provide them; the report lists them once per pack. */
    private final Set<String> unprovided = new LinkedHashSet<>();

    private AvelProgramTranslator(Context context, Input input) {
        this.context = context;
        this.input = input;
    }

    static Output translate(Context context, Input input) {
        return new AvelProgramTranslator(context, input).run();
    }

    private static Expr parse(String text) {
        return AvelSourceParser.expression(AvelSourceLexer.tokenize(text, ""));
    }

    /** One possible definition of a macro under an option condition, as the translator settled it. */
    private enum MacroKind { CONSTANT, FUNCTION, EXPAND }

    private record MacroUse(Expr condition, Macro macro, Expr body, MacroKind kind) {
    }

    /** A declared fragment output: it writes what {@code gl_FragData[location]} would, through {@code swizzle} when not null. */
    private record FragmentOutput(String name, int location, String swizzle) {
    }

    /** A pack global that lives in the stage block and is handed to the functions that use it. */
    private record Local(String name, Type type, List<Expr> sizes, Expr initializer, String file, int line, Note note) {
        Local withInitializer(Expr initializer) {
            return new Local(this.name, this.type, this.sizes, initializer, this.file, this.line, this.note);
        }
    }

    /** Everything one stage declares after macros and option conditionals are settled into plain items. */
    private final class Unit {
        final StageKind kind;
        final String file;
        final AvelSourceTypes types = new AvelSourceTypes();
        final Map<String, AvelShaderType> globals = new LinkedHashMap<>();
        final Map<String, List<MacroUse>> macros = new HashMap<>();
        final Map<String, String> renames = new HashMap<>();
        final List<Item> items = new ArrayList<>();
        final List<FunctionItem> functions = new ArrayList<>();
        final List<VariableItem> constants = new ArrayList<>();
        final List<StructItem> structs = new ArrayList<>();
        final List<Local> locals = new ArrayList<>();
        /** Work group memory of a compute stage, which AvelSL declares at module level. */
        final List<VariableItem> shared = new ArrayList<>();
        /** The work group size of a compute stage, from its {@code layout(local_size_x = ...) in;}. */
        final int[] localSize = {1, 1, 1};
        final Map<String, Type> inputs = new LinkedHashMap<>();
        final Map<String, Type> outputs = new LinkedHashMap<>();
        final Map<String, FragmentOutput> fragmentOutputs = new HashMap<>();
        /** Provided uniforms the pack declares with another type, such as Iris's int hideGUI, read through a conversion. */
        final Map<String, Expr> conversions = new HashMap<>();
        /** Uniforms Avel does not provide, by name, with the zero GL gives them. */
        final Map<String, Expr> zeros = new HashMap<>();
        /** Samplers and images neither the host nor the pack backs, by name, with their GLSL type; GL reads 0 from such a unit. */
        final Map<String, String> absentTextures = new HashMap<>();
        final Set<String> generated = new LinkedHashSet<>();
        final Set<String> written = new LinkedHashSet<>();
        /** Instance names of storage blocks, whose members AvelSL reads without the instance. */
        final Set<String> bufferInstances = new HashSet<>();
        /**
         * Storage blocks shaders.properties gives no bufferObject under the default options, by instance name, with the
         * type of each member; GL reads 0 from an unbound binding and drops stores to it.
         */
        final Map<String, Map<String, Type>> absentBuffers = new HashMap<>();
        FunctionItem main;

        Unit(StageKind kind, String file) {
            this.kind = kind;
            this.file = file;
        }

        AvelShaderType global(String name) {
            AvelShaderType type = this.globals.get(name);
            if (type != null) return type;
            type = STAGE_VALUES.get(name);
            if (type != null) return type;
            type = AvelProgramTranslator.this.context.packGlobals().get(name);
            return type != null ? type : AvelProgramTranslator.this.context.host().get(name);
        }
    }

    private final class Scope {
        final Unit unit;
        final Deque<Map<String, AvelShaderType>> frames = new ArrayDeque<>();

        Scope(Unit unit) {
            this.unit = unit;
            this.frames.push(new HashMap<>());
        }

        AvelShaderType lookup(String name) {
            for (Map<String, AvelShaderType> frame : this.frames) {
                AvelShaderType type = frame.get(name);
                if (type != null) return type;
            }
            return this.unit.global(name);
        }

        boolean isLocal(String name) {
            for (Map<String, AvelShaderType> frame : this.frames) {
                if (frame.containsKey(name)) return true;
            }
            return false;
        }

        void declare(String name, AvelShaderType type) {
            this.frames.peek().put(name, type == null ? AvelShaderType.VOID : type);
        }
    }

    private Output run() {
        Unit vertex = this.input.vertex() == null ? null : this.prepare(this.input.vertex(), StageKind.VERTEX);
        Unit fragment = this.prepare(this.input.fragment(), this.input.shape() == Shape.COMPUTE ? StageKind.COMPUTE : StageKind.FRAGMENT);
        if (this.input.shape() == Shape.SCENE && vertex == null) this.problems.add(this.input.name() + " has no vertex shader");
        if (vertex != null) this.rewrite(vertex);
        this.rewrite(fragment);
        if (vertex != null) fold(vertex);
        fold(fragment);
        if (vertex != null) this.thread(vertex, Set.of());
        this.thread(fragment, vertex == null ? Set.of() : vertex.outputs.keySet());
        return this.assemble(vertex, fragment);
    }

    /** Folds what the zeros of unprovided uniforms settle, before threading decides which stage values each function needs. */
    private static void fold(Unit unit) {
        AvelSourceFolder folder = new AvelSourceFolder();
        List<FunctionItem> functions = folder.functions(unit.functions);
        unit.functions.clear();
        unit.functions.addAll(functions);
        if (unit.main != null) unit.main = folder.function(unit.main);
        unit.constants.replaceAll(constant -> {
            Declarator declarator = constant.declarators().get(0);
            return new VariableItem(constant.qualifiers(), constant.layout(), constant.type(), List.of(new Declarator(declarator.name(), declarator.arraySizes(), folder.expression(declarator.initializer()))), constant.file(), constant.line(), constant.note());
        });
        unit.locals.replaceAll(local -> local.withInitializer(folder.expression(local.initializer())));
    }

    /** The value GL gives a uniform nobody sets, spelled so the folder reads scalars as literals. */
    private static Expr zero(String type) {
        return switch (type) {
            case "float", "double" -> new Literal("0.0");
            case "int" -> new Literal("0");
            case "bool" -> new Name("false");
            default -> new Call(new Name(type), List.of(new Literal("0")));
        };
    }

    private String where(String file, int line) {
        return AvelIncludePaths.displayName(file) + ":" + line + ": ";
    }

    /* Settling macros and conditionals. */

    private record Conditioned(Expr condition, Item item) {
    }

    private Unit prepare(Stage stage, StageKind kind) {
        Unit unit = new Unit(kind, stage.file());
        List<Conditioned> flattened = new ArrayList<>();
        flatten(stage.items(), AvelSourcePreprocessor.TRUE, flattened);
        List<Conditioned> flat = namedArraySizes(flattened);
        for (Conditioned entry : flat) {
            if (entry.item() instanceof StructItem struct) this.declareStruct(unit, struct);
        }
        flat.removeIf(entry -> entry.item() instanceof FunctionItem function && isBuiltinCopy(unit, function));
        this.dropUncompilableOptionItems(unit, flat);
        for (Conditioned entry : flat) {
            if (entry.item() instanceof FunctionItem function) this.declareFunction(unit, function);
            else if (entry.item() instanceof VariableItem variable) this.declareGlobal(unit, variable);
            else if (entry.item() instanceof BlockItem block && block.qualifiers().contains("buffer")) this.declareBuffer(unit, block);
        }
        for (Conditioned entry : flat) {
            if (entry.item() instanceof DefineItem define) this.settleMacro(unit, entry.condition(), define, flat);
        }
        this.unifyMacroKinds(unit);
        List<Conditioned> settled = new ArrayList<>();
        for (Conditioned entry : flat) {
            if (entry.item() instanceof DefineItem define) {
                for (Item item : this.macroItems(unit, entry.condition(), define)) settled.add(new Conditioned(entry.condition(), item));
            } else {
                settled.add(entry);
            }
        }
        for (Item item : this.merge(settled)) this.classify(unit, item);
        if (!unit.absentTextures.isEmpty()) this.passAbsentTextures(unit);
        return unit;
    }

    /**
     * A function handed an absent texture gets a copy without that parameter that names the texture itself, so its reads
     * fold to 0 like direct ones.
     */
    private void passAbsentTextures(Unit unit) {
        Map<String, FunctionItem> copies = new LinkedHashMap<>();
        unit.functions.replaceAll(function -> this.withAbsentTexturesPassed(unit, function, copies));
        if (unit.main != null) unit.main = this.withAbsentTexturesPassed(unit, unit.main, copies);
        unit.functions.addAll(copies.values());
    }

    private FunctionItem withAbsentTexturesPassed(Unit unit, FunctionItem function, Map<String, FunctionItem> copies) {
        Block body = (Block) mapStatement(function.body(), expression -> AvelSourceSyntax.map(expression, node -> node instanceof Call call ? this.passAbsentTexture(unit, call, copies) : node));
        return new FunctionItem(function.returnType(), function.name(), function.parameters(), body, function.file(), function.line(), function.note());
    }

    private Expr passAbsentTexture(Unit unit, Call call, Map<String, FunctionItem> copies) {
        if (!(call.callee() instanceof Name callee)) return call;
        for (int i = 0; i < call.arguments().size(); i++) {
            if (!(call.arguments().get(i) instanceof Name texture) || !unit.absentTextures.containsKey(texture.name())) continue;
            FunctionItem function = textureTaker(unit, callee.name(), call.arguments().size(), i);
            if (function == null) continue;
            String copyName = callee.name() + "_" + texture.name();
            if (!copies.containsKey(copyName)) {
                String parameter = function.parameters().get(i).name();
                List<Parameter> parameters = new ArrayList<>(function.parameters());
                parameters.remove(i);
                Block body = (Block) mapStatement(function.body(), expression -> AvelSourceSyntax.map(expression, node -> node instanceof Name name && name.name().equals(parameter) ? texture : node));
                FunctionItem copy = this.withAbsentTexturesPassed(unit, new FunctionItem(function.returnType(), copyName, parameters, body, function.file(), function.line(), function.note()), copies);
                copies.put(copyName, copy);
                this.declareFunction(unit, copy);
            }
            List<Expr> arguments = new ArrayList<>(call.arguments());
            arguments.remove(i);
            return this.passAbsentTexture(unit, new Call(new Name(copyName), arguments), copies);
        }
        return call;
    }

    /** The function of {@code name} with {@code arity} parameters that takes a texture at {@code index}, or null. */
    private static FunctionItem textureTaker(Unit unit, String name, int arity, int index) {
        for (FunctionItem function : unit.functions) {
            if (function.name().equals(name) && function.parameters().size() == arity && TEXTURE_TYPE.matcher(function.parameters().get(index).type().name()).matches()) return function;
        }
        return null;
    }

    /**
     * The items with each global array size written as an expression, like {@code vec4[BINS / 4]}, moved into a constant
     * declared before it, since AvelSL takes an option-dependent size only by name.
     */
    private static List<Conditioned> namedArraySizes(List<Conditioned> flat) {
        List<Conditioned> named = new ArrayList<>();
        for (Conditioned entry : flat) {
            if (!(entry.item() instanceof VariableItem variable)) {
                named.add(entry);
                continue;
            }
            List<Expr> typeSizes = namedSizes(variable.type().arraySizes(), entry, named);
            List<Declarator> declarators = new ArrayList<>();
            for (Declarator declarator : variable.declarators()) declarators.add(new Declarator(declarator.name(), namedSizes(declarator.arraySizes(), entry, named), declarator.initializer()));
            named.add(new Conditioned(entry.condition(), new VariableItem(variable.qualifiers(), variable.layout(), new Type(variable.type().name(), typeSizes), declarators, variable.file(), variable.line(), variable.note())));
        }
        return named;
    }

    private static List<Expr> namedSizes(List<Expr> sizes, Conditioned entry, List<Conditioned> named) {
        List<Expr> renamed = new ArrayList<>();
        for (Expr size : sizes) {
            if (size == null || size instanceof Literal || size instanceof Name) {
                renamed.add(size);
                continue;
            }
            String name = "SIZE_" + AvelSourcePrinter.expression(size).replaceAll("\\W+", "_");
            named.add(new Conditioned(entry.condition(), new VariableItem(List.of("const"), null, Type.of("int"), List.of(new Declarator(name, List.of(), size)), entry.item().file(), entry.item().line(), Note.NONE)));
            renamed.add(new Name(name));
        }
        return renamed;
    }

    private static void flatten(List<Item> items, Expr condition, List<Conditioned> out) {
        for (Item item : items) {
            if (item instanceof ChoiceItem choice) {
                Expr otherwise = condition;
                for (Arm<Item> arm : choice.arms()) {
                    Expr armCondition = arm.condition() == null ? otherwise : AvelSourcePreprocessor.and(otherwise, arm.condition());
                    flatten(arm.body(), armCondition, out);
                    if (arm.condition() != null) otherwise = AvelSourcePreprocessor.and(otherwise, AvelSourcePreprocessor.not(arm.condition()));
                }
            } else if (item instanceof VariableItem variable && variable.declarators().size() > 1) {
                for (Declarator declarator : variable.declarators()) out.add(new Conditioned(condition, new VariableItem(variable.qualifiers(), variable.layout(), variable.type(), List.of(declarator), variable.file(), variable.line(), variable.note())));
            } else {
                out.add(new Conditioned(condition, item));
            }
        }
    }

    /**
     * Drops global variables and functions under an option condition the defaults do not take when they read a name no
     * item declares, then what reads those, as Iris never compiles them with the default options either.
     */
    private void dropUncompilableOptionItems(Unit unit, List<Conditioned> flat) {
        Set<String> declared = new HashSet<>();
        for (Conditioned entry : flat) declared.addAll(declaredNames(entry.item()));
        boolean isDropping = true;
        while (isDropping) {
            isDropping = false;
            for (Iterator<Conditioned> entries = flat.iterator(); entries.hasNext(); ) {
                Conditioned entry = entries.next();
                if (!(entry.item() instanceof VariableItem || entry.item() instanceof FunctionItem) || this.context.holdsByDefault().test(entry.condition())) continue;
                String undeclared = this.firstUndeclared(unit, entry.item(), declared);
                if (undeclared == null) continue;
                entries.remove();
                declared.removeAll(declaredNames(entry.item()));
                this.notes.add(this.where(itemFile(entry.item()), itemLine(entry.item())) + String.join(", ", declaredNames(entry.item())) + " reads " + undeclared + ", which nothing declares with the options of " + AvelSourcePrinter.expression(entry.condition()) + ", so the original fails to compile with them; left out");
                isDropping = true;
            }
        }
    }

    private static List<String> declaredNames(Item item) {
        if (item instanceof VariableItem variable) return variable.declarators().stream().map(Declarator::name).toList();
        if (item instanceof FunctionItem function) return List.of(function.name());
        if (item instanceof StructItem struct) return List.of(struct.name());
        if (item instanceof DefineItem define) return List.of(define.macro().name());
        if (item instanceof BlockItem block) {
            List<String> names = new ArrayList<>(block.fields().stream().flatMap(field -> field.declarators().stream()).map(Declarator::name).toList());
            if (block.instance() != null) names.add(block.instance());
            return names;
        }
        return List.of();
    }

    private static String itemFile(Item item) {
        return item instanceof VariableItem variable ? variable.file() : ((FunctionItem) item).file();
    }

    private static int itemLine(Item item) {
        return item instanceof VariableItem variable ? variable.line() : ((FunctionItem) item).line();
    }

    /**
     * The first name {@code item} reads that is neither declared by an item, its own parameters and locals, nor known to the
     * host; option branches inside a function are left to the statement rule, which drops only the branch.
     */
    private String firstUndeclared(Unit unit, Item item, Set<String> declared) {
        Set<String> own = new HashSet<>();
        List<Expr> expressions = new ArrayList<>();
        if (item instanceof VariableItem variable) {
            for (Declarator declarator : variable.declarators()) {
                if (declarator.initializer() != null) expressions.add(declarator.initializer());
            }
        } else {
            FunctionItem function = (FunctionItem) item;
            if (function.body() == null) return null;
            for (Parameter parameter : function.parameters()) {
                if (parameter.name() != null) own.add(parameter.name());
            }
            collectLocals(function.body(), own);
            AvelSourceSyntax.expressions(function.body(), expressions::add, false);
        }
        String[] undeclared = {null};
        for (Expr expression : expressions) {
            AvelSourceSyntax.walk(expression, node -> {
                if (undeclared[0] == null && node instanceof Name name && !own.contains(name.name()) && !declared.contains(name.name()) && !this.isKnownName(unit, name.name())) undeclared[0] = name.name();
            });
        }
        return undeclared[0];
    }

    private boolean isKnownName(Unit unit, String name) {
        return name.equals("true") || name.equals("false") || name.equals(AvelSourceParser.ZERO) || this.isGlobalName(unit, name) || this.context.host().containsKey(name) || this.context.packGlobals().containsKey(name) || this.context.hostConstants().contains(name) || this.context.constants().contains(name) || this.context.renames().containsKey(name);
    }

    private static void collectLocals(Stmt statement, Set<String> names) {
        if (statement instanceof Declaration declaration) {
            for (Declarator declarator : declaration.declarators()) names.add(declarator.name());
        } else if (statement instanceof Block block) {
            for (Stmt child : block.statements()) collectLocals(child, names);
        } else if (statement instanceof If branch) {
            collectLocals(branch.then(), names);
            if (branch.otherwise() != null) collectLocals(branch.otherwise(), names);
        } else if (statement instanceof For loop) {
            if (loop.initializer() != null) collectLocals(loop.initializer(), names);
            collectLocals(loop.body(), names);
        } else if (statement instanceof While loop) {
            collectLocals(loop.body(), names);
        } else if (statement instanceof DoWhile loop) {
            collectLocals(loop.body(), names);
        } else if (statement instanceof Switch choice) {
            for (Stmt child : choice.body()) collectLocals(child, names);
        } else if (statement instanceof Choice choice) {
            for (Arm<Stmt> arm : choice.arms()) {
                for (Stmt child : arm.body()) collectLocals(child, names);
            }
        }
    }

    private void declareStruct(Unit unit, StructItem struct) {
        List<AvelShaderType.Field> fields = new ArrayList<>();
        for (Declaration field : struct.fields()) {
            for (Declarator declarator : field.declarators()) fields.add(new AvelShaderType.Field(declarator.name(), unit.types.resolve(new Type(field.type().name(), concat(field.type().arraySizes(), declarator.arraySizes())))));
        }
        unit.types.addStruct(struct.name(), fields);
    }

    /** Whether {@code function} redeclares a built-in overload, like the {@code tanh} polyfills packs carry for old GLSL versions. */
    private static boolean isBuiltinCopy(Unit unit, FunctionItem function) {
        List<AvelShaderType> parameters = new ArrayList<>();
        for (Parameter parameter : function.parameters()) parameters.add(unit.types.resolve(new Type(parameter.type().name(), concat(parameter.type().arraySizes(), parameter.arraySizes()))));
        return AvelShaderBuiltins.overloads(function.name()).stream().anyMatch(signature -> signature.parameters().equals(parameters));
    }

    private void declareFunction(Unit unit, FunctionItem function) {
        List<AvelShaderType> parameters = new ArrayList<>();
        for (Parameter parameter : function.parameters()) parameters.add(unit.types.resolve(new Type(parameter.type().name(), concat(parameter.type().arraySizes(), parameter.arraySizes()))));
        unit.types.addFunction(function.name(), parameters, unit.types.resolve(function.returnType()));
    }

    private void declareGlobal(Unit unit, VariableItem variable) {
        Declarator declarator = variable.declarators().get(0);
        String name = this.renamed(unit, variable, declarator.name());
        unit.globals.putIfAbsent(name, unit.types.resolve(new Type(variable.type().name(), concat(variable.type().arraySizes(), declarator.arraySizes()))));
    }

    private void declareBuffer(Unit unit, BlockItem block) {
        if (block.instance() != null && this.bufferSize(block) == null) {
            Map<String, Type> members = new HashMap<>();
            for (Declaration field : block.fields()) {
                for (Declarator declarator : field.declarators()) members.put(declarator.name(), new Type(field.type().name(), concat(field.type().arraySizes(), declarator.arraySizes())));
            }
            unit.absentBuffers.put(block.instance(), members);
            return;
        }
        for (Declaration field : block.fields()) {
            for (Declarator declarator : field.declarators()) unit.globals.putIfAbsent(declarator.name(), unit.types.resolve(new Type(field.type().name(), concat(field.type().arraySizes(), declarator.arraySizes()))));
        }
        if (block.instance() != null) unit.bufferInstances.add(block.instance());
    }

    private String bufferSize(BlockItem block) {
        Matcher binding = BINDING.matcher(block.layout() == null ? "" : block.layout());
        return binding.find() ? this.context.bufferSizes().get(Integer.parseInt(binding.group(1))) : null;
    }

    private static <T> List<T> concat(List<T> first, List<T> second) {
        if (second.isEmpty()) return first;
        List<T> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }

    /** The Avel name of a pack uniform: Iris aliases such as {@code gcolor} and the hardware shadow samplers map to host names. */
    private String renamed(Unit unit, VariableItem variable, String name) {
        if (!variable.has("uniform")) return name;
        String renamed = unit.renames.get(name);
        if (renamed != null) return renamed;
        String type = variable.type().name();
        renamed = switch (name) {
            case "gcolor" -> "colortex0";
            case "gdepth" -> "colortex1";
            case "gnormal" -> "colortex2";
            case "composite" -> "colortex3";
            case "gaux1" -> "colortex4";
            case "gaux2" -> "colortex5";
            case "gaux3" -> "colortex6";
            case "gaux4" -> "colortex7";
            case "tex", "texture" -> type.startsWith("sampler") ? "gtexture" : name;
            case "shadowcolor" -> "shadowcolor0";
            case "shadow" -> this.hasWaterShadow(unit) ? (type.endsWith("Shadow") ? "shadowtex1HW" : "shadowtex1") : (type.endsWith("Shadow") ? "shadowtex0HW" : "shadowtex0");
            case "watershadow" -> type.endsWith("Shadow") ? "shadowtex0HW" : "shadowtex0";
            case "shadowtex0", "shadowtex1" -> type.endsWith("Shadow") ? name + "HW" : name;
            default -> this.context.renames().getOrDefault(name, name);
        };
        if (!renamed.equals(name)) unit.renames.put(name, renamed);
        return renamed;
    }

    private boolean hasWaterShadow(Unit unit) {
        return unit.renames.containsKey("watershadow") || this.declares(this.input.fragment(), "watershadow") || this.input.vertex() != null && this.declares(this.input.vertex(), "watershadow");
    }

    private boolean declares(Stage stage, String name) {
        List<Conditioned> flat = new ArrayList<>();
        flatten(stage.items(), AvelSourcePreprocessor.TRUE, flat);
        for (Conditioned entry : flat) {
            if (entry.item() instanceof VariableItem variable && variable.declarators().get(0).name().equals(name)) return true;
        }
        return false;
    }

    /** Decides whether a macro becomes a constant, a function or is expanded where it is used. */
    private void settleMacro(Unit unit, Expr condition, DefineItem define, List<Conditioned> flat) {
        Macro macro = define.macro();
        Expr body = AvelSourceParser.expression(macro.body());
        MacroKind kind = MacroKind.EXPAND;
        if (body != null && this.readsOnlyGlobals(unit, body, macro.isFunctionLike() ? Set.copyOf(macro.parameters()) : Set.of())) {
            if (!macro.isFunctionLike()) {
                AvelShaderType type = this.macroType(unit, body);
                boolean isValue = type != null && !(type instanceof Opaque) && !type.equals(AvelShaderType.VOID);
                if (isValue) kind = this.isConstant(unit, body) ? MacroKind.CONSTANT : MacroKind.FUNCTION;
            } else if (!writesParameter(body, macro.parameters())) {
                kind = MacroKind.FUNCTION;
            }
        }
        unit.macros.computeIfAbsent(macro.name(), key -> new ArrayList<>()).add(new MacroUse(condition, macro, body, kind));
        if (kind == MacroKind.CONSTANT) unit.globals.put(macro.name(), this.macroType(unit, body));
        if (kind == MacroKind.FUNCTION && !macro.isFunctionLike()) unit.types.addFunction(macro.name(), List.of(), this.macroType(unit, body));
        if (kind == MacroKind.FUNCTION && macro.isFunctionLike()) this.declareMacroOverloads(unit, macro, body, flat);
    }

    /**
     * Option alternatives of one object-like macro merge into one item, so a constant alternative becomes a function when
     * another alternative reads something only known at run time.
     */
    private void unifyMacroKinds(Unit unit) {
        for (Map.Entry<String, List<MacroUse>> entry : unit.macros.entrySet()) {
            List<MacroUse> uses = entry.getValue();
            boolean isFunction = uses.stream().anyMatch(use -> use.kind() == MacroKind.FUNCTION && !use.macro().isFunctionLike());
            if (!isFunction || uses.stream().noneMatch(use -> use.kind() == MacroKind.CONSTANT)) continue;
            // The global entry stays: macro bodies that name this macro are typed through it.
            uses.replaceAll(use -> use.kind() == MacroKind.CONSTANT ? new MacroUse(use.condition(), use.macro(), use.body(), MacroKind.FUNCTION) : use);
        }
    }

    private AvelShaderType macroType(Unit unit, Expr body) {
        return unit.types.typeOf(this.expandForTyping(unit, body, 0), unit::global);
    }

    /** Substitutes expanded macros so the typer sees what a use of {@code body} becomes. */
    private Expr expandForTyping(Unit unit, Expr body, int depth) {
        if (depth > 16) return body;
        return AvelSourceSyntax.map(body, node -> {
            if (node instanceof Name name) {
                MacroUse use = this.onlyMacro(unit, name.name());
                if (use != null && use.kind() == MacroKind.EXPAND && !use.macro().isFunctionLike() && use.body() != null) return new Paren(this.expandForTyping(unit, use.body(), depth + 1));
            }
            return node;
        });
    }

    private MacroUse onlyMacro(Unit unit, String name) {
        List<MacroUse> uses = unit.macros.get(name);
        return uses == null || uses.isEmpty() ? null : uses.get(uses.size() - 1);
    }

    private boolean readsOnlyGlobals(Unit unit, Expr body, Set<String> parameters) {
        boolean[] isGlobal = {true};
        AvelSourceSyntax.walk(body, node -> {
            if (node instanceof Call call && call.callee() instanceof Name callee) {
                String name = callee.name();
                boolean isKnown = unit.types.resolve(name) != null || unit.types.isFunction(name) || AvelShaderBuiltins.exists(name) || TEXTURE_FUNCTIONS.containsKey(name) || SHADOW_FUNCTIONS.contains(name) || unit.macros.containsKey(name) || name.equals("ftransform");
                if (!isKnown) isGlobal[0] = false;
            } else if (node instanceof Name name && !parameters.contains(name.name())) {
                if (!this.isGlobalName(unit, name.name())) isGlobal[0] = false;
            }
        });
        return isGlobal[0];
    }

    private boolean isGlobalName(Unit unit, String name) {
        if (unit.global(name) != null || unit.macros.containsKey(name) || unit.types.resolve(name) != null || unit.types.isFunction(name) || AvelShaderBuiltins.exists(name)) return true;
        return name.startsWith("gl_") || name.equals("ftransform") || TEXTURE_FUNCTIONS.containsKey(name) || SHADOW_FUNCTIONS.contains(name) || unit.renames.containsKey(name) || name.equals("mc_Entity") || name.equals("mc_midTexCoord") || name.equals("at_midBlock") || name.equals("at_tangent") || name.equals("dhMaterialId");
    }

    private boolean isConstant(Unit unit, Expr body) {
        boolean[] isConstant = {true};
        AvelSourceSyntax.walk(body, node -> {
            if (node instanceof Call call && call.callee() instanceof Name callee) {
                boolean isPure = unit.types.resolve(callee.name()) != null || AvelShaderBuiltins.exists(callee.name()) && !callee.name().startsWith("texture");
                if (!isPure) isConstant[0] = false;
            } else if (node instanceof Name name && !this.isConstantName(unit, name.name())) {
                boolean isCallee = unit.types.resolve(name.name()) != null || AvelShaderBuiltins.exists(name.name());
                if (!isCallee) isConstant[0] = false;
            }
        });
        return isConstant[0];
    }

    private boolean isConstantName(Unit unit, String name) {
        if (this.context.constants().contains(name) || this.context.hostConstants().contains(name)) return true;
        for (VariableItem constant : unit.constants) {
            if (constant.declarators().get(0).name().equals(name)) return true;
        }
        MacroUse use = this.onlyMacro(unit, name);
        return use != null && (use.kind() == MacroKind.CONSTANT || use.kind() == MacroKind.EXPAND && use.body() != null && !use.macro().isFunctionLike() && this.isConstant(unit, use.body()));
    }

    private static boolean writesParameter(Expr body, List<String> parameters) {
        boolean[] writes = {false};
        AvelSourceSyntax.walk(body, node -> {
            Expr target = node instanceof Assign assign ? assign.target() : node instanceof Postfix postfix ? postfix.operand() : node instanceof Unary unary && (unary.operator().equals("++") || unary.operator().equals("--")) ? unary.operand() : null;
            if (target != null && parameters.contains(rootName(target))) writes[0] = true;
        });
        return writes[0];
    }

    static String rootName(Expr expression) {
        if (expression instanceof Name name) return name.name();
        if (expression instanceof Member member) return rootName(member.target());
        if (expression instanceof Index index) return rootName(index.target());
        if (expression instanceof Paren paren) return rootName(paren.inner());
        return null;
    }

    /** One overload per combination of argument types the macro is called with, as AvelSL has no numeric generics. */
    private void declareMacroOverloads(Unit unit, Macro macro, Expr body, List<Conditioned> flat) {
        Set<List<AvelShaderType>> combinations = new LinkedHashSet<>();
        boolean[] isUnknown = {false};
        for (Conditioned entry : flat) {
            if (entry.item() instanceof VariableItem variable) {
                Scope scope = new Scope(unit);
                for (Declarator declarator : variable.declarators()) {
                    if (declarator.initializer() != null) this.collectMacroCalls(unit, macro, declarator.initializer(), scope, combinations, isUnknown);
                }
            }
            if (!(entry.item() instanceof FunctionItem function) || function.body() == null) continue;
            Scope scope = new Scope(unit);
            for (Parameter parameter : function.parameters()) {
                if (parameter.name() != null) scope.declare(parameter.name(), unit.types.resolve(new Type(parameter.type().name(), concat(parameter.type().arraySizes(), parameter.arraySizes()))));
            }
            this.visitScoped(function.body(), scope, (expression, current) -> this.collectMacroCalls(unit, macro, expression, current, combinations, isUnknown));
        }
        List<MacroUse> uses = unit.macros.get(macro.name());
        MacroUse use = uses.get(uses.size() - 1);
        List<Type> returns = new ArrayList<>();
        for (List<AvelShaderType> combination : combinations) {
            if (isUnknown[0] || combination.size() != macro.parameters().size()) break;
            Map<String, AvelShaderType> parameterTypes = new HashMap<>();
            for (int i = 0; i < combination.size(); i++) parameterTypes.put(macro.parameters().get(i), combination.get(i));
            Function<String, AvelShaderType> lookup = name -> parameterTypes.containsKey(name) ? parameterTypes.get(name) : unit.global(name);
            this.declareCalledMacros(unit, body, lookup, 0);
            AvelShaderType returnType = unit.types.typeOf(this.expandForTyping(unit, body, 0), lookup);
            if (returnType == null || returnType instanceof Opaque) break;
            returns.add(typeSyntax(returnType));
        }
        if (combinations.isEmpty() || returns.size() != combinations.size()) {
            uses.set(uses.size() - 1, new MacroUse(use.condition(), macro, body, MacroKind.EXPAND));
            return;
        }
        int index = 0;
        for (List<AvelShaderType> combination : combinations) unit.types.addFunction(macro.name(), combination, unit.types.resolve(returns.get(index++)));
    }

    /**
     * Declares the overloads that macro functions called in {@code body} need for the argument types {@code lookup} gives:
     * {@code #define fsign(x) clamp01(x * 1e35)} called with a float needs {@code clamp01(float)}, though no function calls
     * {@code clamp01} with a float itself.
     */
    private void declareCalledMacros(Unit unit, Expr body, Function<String, AvelShaderType> lookup, int depth) {
        if (depth > 8) return;
        AvelSourceSyntax.walk(body, node -> {
            if (!(node instanceof Call call) || !(call.callee() instanceof Name callee)) return;
            MacroUse use = this.onlyMacro(unit, callee.name());
            if (use == null || use.kind() != MacroKind.FUNCTION || !use.macro().isFunctionLike() || use.macro().parameters().size() != call.arguments().size()) return;
            List<AvelShaderType> types = new ArrayList<>();
            for (Expr argument : call.arguments()) {
                this.declareCalledMacros(unit, argument, lookup, depth);
                types.add(unit.types.typeOf(this.expandForTyping(unit, argument, 0), lookup));
            }
            if (types.contains(null) || unit.types.declared(callee.name()).stream().anyMatch(declared -> declared.parameters().equals(types))) return;
            Map<String, AvelShaderType> parameterTypes = new HashMap<>();
            for (int i = 0; i < types.size(); i++) parameterTypes.put(use.macro().parameters().get(i), types.get(i));
            Function<String, AvelShaderType> inner = name -> parameterTypes.containsKey(name) ? parameterTypes.get(name) : unit.global(name);
            this.declareCalledMacros(unit, use.body(), inner, depth + 1);
            AvelShaderType returnType = unit.types.typeOf(this.expandForTyping(unit, use.body(), 0), inner);
            if (returnType != null && !(returnType instanceof Opaque)) unit.types.addFunction(callee.name(), types, returnType);
        });
    }

    /** Adds the argument types of every call of {@code macro} in {@code expression}; {@code isUnknown} is set when one can't be typed. */
    private void collectMacroCalls(Unit unit, Macro macro, Expr expression, Scope scope, Set<List<AvelShaderType>> combinations, boolean[] isUnknown) {
        AvelSourceSyntax.walk(expression, node -> {
            if (!(node instanceof Call call) || !(call.callee() instanceof Name callee) || !callee.name().equals(macro.name())) return;
            List<AvelShaderType> types = new ArrayList<>();
            for (Expr argument : call.arguments()) {
                AvelShaderType type = unit.types.typeOf(this.expandForTyping(unit, argument, 0), scope::lookup);
                if (type == null) isUnknown[0] = true;
                types.add(type);
            }
            combinations.add(types);
        });
    }

    static Type typeSyntax(AvelShaderType type) {
        if (type instanceof AvelShaderType.Array array) {
            Type element = typeSyntax(array.element());
            return new Type(element.name(), concat(element.arraySizes(), List.of(new Literal(Integer.toString(array.length())))));
        }
        if (type instanceof AvelShaderType.Struct struct) return Type.of(struct.name());
        return Type.of(type.toString());
    }

    /** The items a settled macro turns into: a constant, a zero-argument function, or overloads; none when it is expanded. */
    private List<Item> macroItems(Unit unit, Expr condition, DefineItem define) {
        Macro macro = define.macro();
        MacroUse use = null;
        for (MacroUse candidate : unit.macros.getOrDefault(macro.name(), List.of())) {
            if (candidate.macro() == macro) use = candidate;
        }
        if (use == null || use.kind() == MacroKind.EXPAND) return List.of();
        Note note = define.note();
        if (!macro.isFunctionLike()) {
            Type type = typeSyntax(this.macroType(unit, use.body()));
            if (use.kind() == MacroKind.CONSTANT) return List.of(new VariableItem(List.of("const"), null, type, List.of(new Declarator(macro.name(), List.of(), use.body())), define.file(), define.line(), note));
            return List.of(new FunctionItem(type, macro.name(), List.of(), returning(use.body()), define.file(), define.line(), note));
        }
        List<Item> overloads = new ArrayList<>();
        for (AvelSourceTypes.Declared declared : unit.types.declared(macro.name())) {
            List<Parameter> parameters = new ArrayList<>();
            for (int i = 0; i < macro.parameters().size(); i++) parameters.add(new Parameter(List.of(), typeSyntax(declared.parameters().get(i)), macro.parameters().get(i), List.of()));
            overloads.add(new FunctionItem(typeSyntax(declared.returnType()), macro.name(), parameters, returning(use.body()), define.file(), define.line(), overloads.isEmpty() ? note : Note.NONE));
        }
        return overloads;
    }

    private static Block returning(Expr value) {
        return new Block(List.of(new Jump("return", value, Note.NONE)), Note.NONE);
    }

    /* Merging items declared under different option conditions. */

    private static String key(Item item) {
        if (item instanceof FunctionItem function) {
            StringBuilder key = new StringBuilder("f:").append(function.name()).append('(');
            for (Parameter parameter : function.parameters()) key.append(AvelSourcePrinter.type(parameter.type())).append(',');
            return key.append(')').toString();
        }
        if (item instanceof VariableItem variable) return "v:" + variable.declarators().get(0).name();
        if (item instanceof StructItem struct) return "s:" + struct.name();
        if (item instanceof BlockItem block) return "b:" + block.name();
        return "x:" + System.identityHashCode(item);
    }

    /**
     * Merges the option variants of every item into one. A merged variable takes the place of its first variant that
     * follows everything any variant's initializer reads, so readers placed after its first variant still see it; other
     * items take the place of their last variant.
     */
    private List<Item> merge(List<Conditioned> entries) {
        Map<String, List<Conditioned>> byKey = new HashMap<>();
        for (Conditioned entry : entries) byKey.computeIfAbsent(key(entry.item()), key -> new ArrayList<>()).add(entry);
        Map<Conditioned, Integer> indices = new IdentityHashMap<>();
        Map<String, List<List<Conditioned>>> byName = new HashMap<>();
        List<List<Conditioned>> groups = new ArrayList<>();
        for (Conditioned entry : entries) {
            indices.put(entry, indices.size());
            List<Conditioned> group = byKey.get(key(entry.item()));
            if (group.get(group.size() - 1) != entry) continue;
            groups.add(group);
            if (entry.item() instanceof FunctionItem function) byName.computeIfAbsent(function.name(), name -> new ArrayList<>()).add(group);
            else if (entry.item() instanceof VariableItem variable) byName.computeIfAbsent(variable.declarators().get(0).name(), name -> new ArrayList<>()).add(group);
        }
        Map<List<Conditioned>, Placement> placements = new IdentityHashMap<>();
        for (List<Conditioned> group : groups) placement(group, indices, byName, placements);
        groups.sort(Comparator.comparing((List<Conditioned> group) -> placements.get(group).index()).thenComparing(group -> placements.get(group).depth()));
        List<Item> merged = new ArrayList<>();
        for (List<Conditioned> group : groups) {
            Item first = group.get(0).item();
            boolean isSame = true;
            for (Conditioned entry : group) isSame &= printed(entry.item()).equals(printed(first));
            if (first instanceof FunctionItem function && (isSame || group.size() == 1)) {
                List<Expr> path = group.size() == 1 ? conjuncts(group.get(0).condition()) : List.of();
                this.declaredUnder.put(key(function), path);
                merged.add(function.body() == null ? function : function.withBody((Block) prune(function.body(), path)));
            } else if (isSame || group.size() == 1) {
                merged.add(first);
            } else if (first instanceof FunctionItem function) {
                merged.add(function.withBody((Block) prune(this.mergeFunction(function, group).body(), List.of())));
            } else if (first instanceof VariableItem variable) {
                merged.add(this.mergeVariable(variable, group));
            } else {
                this.notes.add(this.where(first.file(), first.line()) + key(first).substring(2) + " differs between option branches; kept the first one");
                merged.add(first);
            }
        }
        return merged;
    }

    /** Where a merged item goes: before entry {@code index} when {@code depth} is 0, else after it, deeper ones later. */
    private record Placement(int index, int depth) {
    }

    private static Placement placement(List<Conditioned> group, Map<Conditioned, Integer> indices, Map<String, List<List<Conditioned>>> byName, Map<List<Conditioned>, Placement> placements) {
        Placement known = placements.get(group);
        if (known != null) return known;
        Placement last = new Placement(indices.get(group.get(group.size() - 1)), 0);
        placements.put(group, last);
        if (!(group.get(0).item() instanceof VariableItem)) return last;
        Set<String> reads = new HashSet<>();
        for (Conditioned entry : group) {
            for (Declarator declarator : ((VariableItem) entry.item()).declarators()) {
                if (declarator.initializer() != null) AvelSourceSyntax.walk(declarator.initializer(), node -> {
                    if (node instanceof Name name) reads.add(name.name());
                });
            }
        }
        Placement placement = new Placement(indices.get(group.get(0)), 0);
        for (String read : reads) {
            for (List<Conditioned> dependency : byName.getOrDefault(read, List.of())) {
                if (dependency == group) continue;
                Placement after = placement(dependency, indices, byName, placements);
                if (after.index() >= placement.index()) placement = new Placement(after.index(), Math.max(placement.index() == after.index() ? placement.depth() : 0, after.depth() + 1));
            }
        }
        placements.put(group, placement);
        return placement;
    }

    private static String printed(Item item) {
        if (item instanceof FunctionItem function) return function.body() == null ? key(item) : AvelSourcePrinter.function(function.withNote(Note.NONE));
        if (item instanceof VariableItem variable) return AvelSourcePrinter.variable(new VariableItem(variable.qualifiers(), variable.layout(), variable.type(), variable.declarators(), "", 0, Note.NONE));
        if (item instanceof StructItem struct) return AvelSourcePrinter.struct(new StructItem(struct.name(), struct.fields(), "", 0, Note.NONE));
        return item.toString();
    }

    private FunctionItem mergeFunction(FunctionItem first, List<Conditioned> group) {
        List<Arm<Stmt>> arms = new ArrayList<>();
        for (int i = 0; i < group.size(); i++) {
            FunctionItem function = (FunctionItem) group.get(i).item();
            if (!AvelSourcePrinter.type(function.returnType()).equals(AvelSourcePrinter.type(first.returnType()))) {
                this.notes.add(this.where(function.file(), function.line()) + function.name() + " returns another type in another option branch; kept the first one");
                return first;
            }
            List<Stmt> body = new ArrayList<>(renameParameters(function, first).body().statements());
            arms.add(new Arm<>(i == group.size() - 1 ? null : group.get(i).condition(), body));
        }
        return first.withBody(new Block(List.of(new Choice(arms, Note.NONE)), first.body().note()));
    }

    /**
     * {@code statement} without the option arms that contradict {@code path}, the conditions known to hold around it. The
     * parser lifts a unit by repeating it in every branch, inner conditionals included, so a copy can hold an arm its own
     * branch rules out, reading names only the other branch declares.
     */
    private static Stmt prune(Stmt statement, List<Expr> path) {
        if (statement instanceof Block block) return new Block(prune(block.statements(), path), block.note());
        if (statement instanceof If branch) return new If(branch.condition(), prune(branch.then(), path), branch.otherwise() == null ? null : prune(branch.otherwise(), path), statement.note());
        if (statement instanceof For loop) return new For(loop.initializer(), loop.condition(), loop.step(), prune(loop.body(), path), statement.note());
        if (statement instanceof While loop) return new While(loop.condition(), prune(loop.body(), path), statement.note());
        if (statement instanceof DoWhile loop) return new DoWhile(prune(loop.body(), path), loop.condition(), statement.note());
        if (statement instanceof Switch choice) return new Switch(choice.value(), prune(choice.body(), path), statement.note());
        if (!(statement instanceof Choice choice)) return statement;
        List<Arm<Stmt>> arms = new ArrayList<>();
        List<Expr> otherwise = new ArrayList<>(path);
        for (Arm<Stmt> arm : choice.arms()) {
            List<Expr> armPath = new ArrayList<>(otherwise);
            if (arm.condition() != null) {
                List<Expr> condition = conjuncts(arm.condition());
                if (contradicts(condition, otherwise) || contradicts(condition, condition)) continue;
                armPath.addAll(condition);
                otherwise.add(AvelSourcePreprocessor.not(arm.condition()));
            }
            arms.add(new Arm<>(arm.condition(), prune(arm.body(), armPath)));
        }
        return new Choice(arms, statement.note());
    }

    private static List<Stmt> prune(List<Stmt> statements, List<Expr> path) {
        List<Stmt> pruned = new ArrayList<>();
        for (Stmt statement : statements) pruned.add(prune(statement, path));
        return pruned;
    }

    /** Renames the parameters of {@code function} to those of {@code reference}, so both bodies fit under one signature. */
    private static FunctionItem renameParameters(FunctionItem function, FunctionItem reference) {
        Map<String, String> names = new HashMap<>();
        for (int i = 0; i < function.parameters().size(); i++) {
            String from = function.parameters().get(i).name();
            String to = reference.parameters().get(i).name();
            if (from != null && to != null && !from.equals(to)) names.put(from, to);
        }
        if (names.isEmpty()) return function;
        return function.withBody((Block) mapStatement(function.body(), expression -> AvelSourceSyntax.map(expression, node -> node instanceof Name name && names.containsKey(name.name()) ? new Name(names.get(name.name())) : node)));
    }

    private Item mergeVariable(VariableItem first, List<Conditioned> group) {
        VariableItem output = outputOverPlainGlobals(group);
        if (output != null) return output;
        group = paddedArrays(group);
        first = (VariableItem) group.get(0).item();
        Expr value = null;
        for (int i = group.size() - 1; i >= 0; i--) {
            VariableItem variable = (VariableItem) group.get(i).item();
            Expr initializer = variable.declarators().get(0).initializer();
            if (initializer == null || !variable.type().equals(first.type())) {
                this.notes.add(this.where(variable.file(), variable.line()) + variable.declarators().get(0).name() + " differs between option branches in a way a condition can't pick; kept the first one");
                return first;
            }
            value = value == null ? initializer : new Ternary(group.get(i).condition(), parenthesized(initializer), value);
        }
        Declarator declarator = first.declarators().get(0);
        return new VariableItem(first.qualifiers(), first.layout(), first.type(), List.of(new Declarator(declarator.name(), declarator.arraySizes(), value)), first.file(), first.line(), first.note());
    }

    /**
     * The {@code out} declaration of a group whose other branches declare a plain global of the same type, all without
     * initializers: a stage output is a writable global, so it serves the branches that never read it downstream.
     */
    private static VariableItem outputOverPlainGlobals(List<Conditioned> group) {
        VariableItem output = null;
        for (Conditioned conditioned : group) {
            VariableItem variable = (VariableItem) conditioned.item();
            if (variable.declarators().get(0).initializer() != null) return null;
            if (variable.qualifiers().contains("out")) output = variable;
            else if (!variable.qualifiers().isEmpty()) return null;
        }
        if (output == null) return null;
        for (Conditioned conditioned : group) {
            if (!((VariableItem) conditioned.item()).type().equals(output.type())) return null;
        }
        return output;
    }

    /**
     * The group with array constants of different lengths, like sample tables sized by a quality option, grown to the
     * longest with zero elements, so one array type holds every branch; the code reads as many elements as its branch has.
     */
    private static List<Conditioned> paddedArrays(List<Conditioned> group) {
        int longest = 0;
        for (Conditioned conditioned : group) {
            int length = arrayLength((VariableItem) conditioned.item());
            if (length < 0) return group;
            longest = Math.max(longest, length);
        }
        List<Conditioned> padded = new ArrayList<>();
        for (Conditioned conditioned : group) {
            VariableItem variable = (VariableItem) conditioned.item();
            Declarator declarator = variable.declarators().get(0);
            Call constructor = (Call) declarator.initializer();
            Index arrayType = (Index) constructor.callee();
            Expr size = new Literal(Integer.toString(longest));
            List<Expr> elements = new ArrayList<>(constructor.arguments());
            while (elements.size() < longest) elements.add(new Call(arrayType.target(), List.of(new Literal("0.0"))));
            Declarator grown = new Declarator(declarator.name(), List.of(size), new Call(new Index(arrayType.target(), size), elements));
            padded.add(new Conditioned(conditioned.condition(), new VariableItem(variable.qualifiers(), variable.layout(), variable.type(), List.of(grown), variable.file(), variable.line(), variable.note())));
        }
        return padded;
    }

    /** The length of a one-declarator array declared {@code T name[N] = T[N](...)} with N elements, else -1. */
    private static int arrayLength(VariableItem variable) {
        if (variable.declarators().size() != 1 || !variable.type().arraySizes().isEmpty()) return -1;
        Declarator declarator = variable.declarators().get(0);
        if (declarator.arraySizes().size() != 1 || !(declarator.arraySizes().get(0) instanceof Literal size) || !(declarator.initializer() instanceof Call constructor)) return -1;
        if (!(constructor.callee() instanceof Index arrayType) || !(arrayType.target() instanceof Name element) || !element.name().equals(variable.type().name())) return -1;
        if (!size.text().matches("\\d+") || !(arrayType.index() instanceof Literal length) || !length.text().equals(size.text())) return -1;
        return constructor.arguments().size() == Integer.parseInt(size.text()) ? Integer.parseInt(size.text()) : -1;
    }

    private static Expr parenthesized(Expr expression) {
        return expression instanceof Ternary || expression instanceof Assign || expression instanceof Sequence ? new Paren(expression) : expression;
    }

    /* Sorting declarations. */

    private void classify(Unit unit, Item item) {
        if (item instanceof FunctionItem function) {
            if (function.body() == null) return;
            if (function.name().equals("main")) unit.main = function;
            else unit.functions.add(function);
        } else if (item instanceof StructItem struct) {
            unit.structs.add(struct);
        } else if (item instanceof VariableItem variable) {
            this.classifyVariable(unit, variable);
        } else if (item instanceof BlockItem block && block.qualifiers().contains("buffer")) {
            if (!unit.absentBuffers.containsKey(block.instance())) this.packBuffer(unit, block);
        } else if (item instanceof BlockItem block) {
            this.problems.add(this.where(block.file(), block.line()) + "interface block " + block.name() + " is not converted");
        } else if (item instanceof LayoutItem layout && layout.layout() != null) {
            Matcher size = LOCAL_SIZE.matcher(layout.layout());
            while (size.find()) unit.localSize[size.group(1).charAt(0) - 'x'] = Integer.parseInt(size.group(2));
        }
    }

    /**
     * A storage block becomes the pack buffer of its binding, sized by the matching {@code bufferObject.N}. The structs its
     * members use are declared with it, so they count as its members and stay out of the stage helpers.
     */
    private void packBuffer(Unit unit, BlockItem block) {
        String size = this.bufferSize(block);
        if (size == null) {
            this.problems.add(this.where(block.file(), block.line()) + "storage block " + block.name() + " has no bufferObject size in shaders.properties");
            return;
        }
        StringBuilder declaration = new StringBuilder();
        List<String> members = new ArrayList<>();
        for (Declaration field : block.fields()) declareStructs(unit, field.type().name(), declaration, members);
        declaration.append("buffer ").append(block.name()).append(' ').append(size).append(" {\n");
        for (Declaration field : block.fields()) {
            declaration.append(AvelSourcePrinter.INDENT).append(AvelSourcePrinter.type(field.type())).append(' ').append(AvelSourcePrinter.declarators(field.declarators())).append(";\n");
            for (Declarator declarator : field.declarators()) members.add(declarator.name());
        }
        this.context.buffers().putIfAbsent(block.name(), new PackBuffer(declaration.append("};").toString(), members));
    }

    /** Appends the struct {@code name} of the unit after the structs its fields use, each once. */
    private static void declareStructs(Unit unit, String name, StringBuilder declaration, List<String> declared) {
        if (declared.contains(name)) return;
        for (StructItem struct : unit.structs) {
            if (!struct.name().equals(name)) continue;
            declared.add(name);
            for (Declaration field : struct.fields()) declareStructs(unit, field.type().name(), declaration, declared);
            declaration.append(printed(struct));
            return;
        }
    }

    private void classifyVariable(Unit unit, VariableItem variable) {
        Declarator declarator = variable.declarators().get(0);
        String name = declarator.name();
        boolean isVertex = unit.kind == StageKind.VERTEX;
        if (variable.has("uniform")) {
            String renamed = this.renamed(unit, variable, name);
            AvelShaderType provided = this.context.packGlobals().containsKey(renamed) ? this.context.packGlobals().get(renamed) : this.context.host().get(renamed);
            if (provided != null) {
                AvelShaderType declared = unit.types.resolve(variable.type());
                boolean isConverted = declared instanceof Numeric pack && provided instanceof Numeric host && pack.scalar() != host.scalar() && pack.columns() == host.columns() && pack.rows() == host.rows();
                if (isConverted) unit.conversions.put(name, new Call(new Name(variable.type().name()), List.of(new Name(renamed))));
                return;
            }
            if (TEXTURE_TYPE.matcher(variable.type().name()).matches()) {
                unit.absentTextures.put(name, variable.type().name());
                this.missingTextures.putIfAbsent(name, this.where(variable.file(), variable.line()) + "texture " + name + " is neither a host texture nor declared in shaders.properties");
                return;
            }
            AvelShaderType type = unit.types.resolve(variable.type());
            if (type == null) return;
            if (type instanceof AvelShaderType.Struct || type instanceof AvelShaderType.Array || !declarator.arraySizes().isEmpty()) {
                this.problems.add(this.where(variable.file(), variable.line()) + "uniform " + name + " has no Avel counterpart");
                return;
            }
            unit.zeros.put(name, zero(variable.type().name()));
            this.unprovided.add(name);
            return;
        }
        Type interfaceType = new Type(variable.type().name(), concat(variable.type().arraySizes(), declarator.arraySizes()));
        if (variable.has("attribute") || isVertex && variable.has("in")) {
            if (UNSUPPORTED_INPUTS.contains(name)) this.problems.add(this.where(variable.file(), variable.line()) + "vertex input " + name + " has no AvelSL counterpart");
            unit.inputs.put(name, interfaceType);
            return;
        }
        if (variable.has("varying")) {
            if (isVertex) unit.outputs.put(name, interfaceType);
            else unit.inputs.put(name, interfaceType);
            return;
        }
        if (variable.has("in")) {
            unit.inputs.put(name, interfaceType);
            return;
        }
        if (variable.has("out")) {
            if (isVertex) unit.outputs.put(name, interfaceType);
            else this.fragmentOutput(unit, variable);
            return;
        }
        if (variable.has("const")) {
            if (this.context.constants().contains(name) && this.context.packGlobals().containsKey(name)) return;
            unit.constants.add(variable);
            return;
        }
        if (variable.has("shared")) {
            unit.shared.add(variable);
            return;
        }
        unit.locals.add(new Local(name, variable.type(), declarator.arraySizes(), declarator.initializer(), variable.file(), variable.line(), variable.note()));
    }

    /**
     * Records a declared fragment output; like {@code gl_FragData}, its target follows the DRAWBUFFERS comment in force, and
     * vec3 and float outputs write part of it.
     */
    private void fragmentOutput(Unit unit, VariableItem variable) {
        String name = variable.declarators().get(0).name();
        int location = unit.fragmentOutputs.size();
        if (variable.layout() != null) {
            Matcher matcher = LOCATION.matcher(variable.layout());
            if (matcher.find()) location = Integer.parseInt(matcher.group(1));
        }
        String swizzle = switch (variable.type().name()) {
            case "float" -> "r";
            case "vec2" -> "rg";
            case "vec3" -> "rgb";
            default -> null;
        };
        unit.fragmentOutputs.put(name, new FragmentOutput(name, location, swizzle));
    }

    /** The target a use of a declared output writes: the one of the split write being rewritten, else the default options' one. */
    private Expr outputTarget(FragmentOutput output, String file) {
        String targetName = this.fragDataTarget(output.location());
        if (targetName == null) {
            String problem = AvelIncludePaths.displayName(file) + ": output " + output.name() + " has no draw buffer at location " + output.location();
            if (!this.problems.contains(problem)) this.problems.add(problem);
            return new Name(output.name());
        }
        return output.swizzle() == null ? new Name(targetName) : new Member(new Name(targetName), output.swizzle());
    }

    /**
     * The targets output {@code index} may write where the current option path holds, latest DRAWBUFFERS comment first. A
     * comment the path rules out is skipped; the walk ends at one the path implies, or at the targets without a comment.
     */
    private List<Target> outputTargets(int index) {
        String prefix = this.input.targetPrefix();
        if (prefix == null) return List.of(new Target(null, index == 0 ? "screen.color" : null));
        List<Target> targets = new ArrayList<>();
        List<DrawBuffers> directives = this.input.fragment().drawBuffers();
        for (int i = directives.size() - 1; i >= 0; i--) {
            DrawBuffers directive = directives.get(i);
            List<Expr> condition = conjuncts(directive.condition());
            if (contradicts(condition, this.optionPath)) continue;
            String name = index < directive.buffers().length ? prefix + directive.buffers()[index] : null;
            boolean isImplied = this.optionPath.containsAll(condition);
            targets.add(new Target(isImplied ? null : directive.condition(), name));
            if (isImplied) return targets;
        }
        targets.add(new Target(null, index < this.input.targetCount() ? prefix + index : null));
        return targets;
    }

    /** The target output {@code slot} writes: the one of the split write being rewritten, else the default options' one. */
    private String fragDataTarget(int slot) {
        return this.splitTargets.containsKey(slot) ? this.splitTargets.get(slot) : this.defaultTarget(this.outputTargets(slot));
    }

    /** The target among {@code targets} that the default options pick. */
    private String defaultTarget(List<Target> targets) {
        for (Target target : targets) {
            if (target.condition() == null || this.context.holdsByDefault().test(target.condition())) return target.name();
        }
        throw new IllegalStateException("the last target has no condition");
    }

    private static List<Expr> conjuncts(Expr condition) {
        List<Expr> conjuncts = new ArrayList<>();
        Deque<Expr> pending = new ArrayDeque<>(List.of(condition));
        while (!pending.isEmpty()) {
            Expr next = pending.pop();
            if (next instanceof Paren paren) {
                pending.push(paren.inner());
            } else if (next instanceof Binary binary && binary.operator().equals("&&")) {
                pending.push(binary.right());
                pending.push(binary.left());
            } else if (!next.equals(AvelSourcePreprocessor.TRUE)) {
                conjuncts.add(next);
            }
        }
        return conjuncts;
    }

    /** Whether a conjunct of {@code condition} negates one of {@code path} or compares the same option with another value. */
    private static boolean contradicts(List<Expr> condition, List<Expr> path) {
        for (Expr conjunct : condition) {
            for (Expr known : path) {
                if (conjunct.equals(AvelSourcePreprocessor.not(known)) || known.equals(AvelSourcePreprocessor.not(conjunct))) return true;
                boolean isOtherValue = conjunct instanceof Binary left && known instanceof Binary right && left.operator().equals("==") && right.operator().equals("==") && left.left().equals(right.left()) && left.right() instanceof Literal && right.right() instanceof Literal && !left.right().equals(right.right());
                if (isOtherValue) return true;
            }
        }
        return false;
    }

    /**
     * Splits a statement writing {@code gl_FragData[i]} into one write per target when the DRAWBUFFERS comment in force
     * depends on options the path leaves open, or drops it when no comment gives that index a target, as GL does.
     */
    private Stmt splitFragDataWrite(ExprStmt statement, Scope scope, ScopedRewrite rewrite) {
        if (scope.unit.kind != StageKind.FRAGMENT || scope.isLocal("gl_FragData")) return null;
        int[] slot = {-1};
        AvelSourceSyntax.walk(statement.expression(), node -> {
            if (slot[0] >= 0) return;
            if (node instanceof Index index && index.target() instanceof Name name && name.name().equals("gl_FragData") && index.index() instanceof Literal literal && literal.text().matches("\\d+")) slot[0] = Integer.parseInt(literal.text());
            else if (node instanceof Name name && name.name().equals("gl_FragColor") && !scope.isLocal("gl_FragColor")) slot[0] = 0;
            else if (node instanceof Name name && scope.unit.fragmentOutputs.containsKey(name.name()) && !scope.isLocal(name.name())) slot[0] = scope.unit.fragmentOutputs.get(name.name()).location();
        });
        if (slot[0] < 0) return null;
        List<Target> targets = this.outputTargets(slot[0]);
        if (targets.stream().allMatch(target -> target.name() == null)) return new Empty(statement.note());
        if (targets.stream().map(Target::name).distinct().count() == 1) return null;
        Stmt chain = null;
        for (int i = targets.size() - 1; i >= 0; i--) {
            Target target = targets.get(i);
            Stmt write = new Block(List.of(), Note.NONE);
            if (target.name() != null) {
                this.splitTargets.put(slot[0], target.name());
                write = new Block(List.of(new ExprStmt(rewrite.apply(statement.expression()), Note.NONE)), Note.NONE);
                this.splitTargets.remove(slot[0]);
            }
            chain = chain == null ? write : new If(rewrite.apply(target.condition()), write, chain, Note.NONE);
        }
        return new If(((If) chain).condition(), ((If) chain).then(), ((If) chain).otherwise(), statement.note());
    }

    /* Rewriting built-ins. */

    private interface ScopedVisitor {
        void visit(Expr expression, Scope scope);
    }

    /** Visits every expression of {@code statement} with the scope it sees. */
    private void visitScoped(Stmt statement, Scope scope, ScopedVisitor visitor) {
        this.rewriteStatement(statement, scope, expression -> {
            visitor.visit(expression, scope);
            return expression;
        });
    }

    private interface ScopedRewrite {
        Expr apply(Expr expression);
    }

    private void rewrite(Unit unit) {
        List<FunctionItem> functions = new ArrayList<>();
        for (FunctionItem function : unit.functions) functions.add(this.rewriteFunction(unit, function));
        unit.functions.clear();
        unit.functions.addAll(functions);
        if (unit.main != null) unit.main = this.rewriteFunction(unit, unit.main);
        List<VariableItem> constants = new ArrayList<>();
        for (VariableItem constant : unit.constants) {
            Declarator declarator = constant.declarators().get(0);
            Scope scope = new Scope(unit);
            Expr initializer = declarator.initializer() == null ? null : this.rewriteExpression(unit, declarator.initializer(), scope);
            constants.add(new VariableItem(List.of("const"), null, constant.type(), List.of(new Declarator(declarator.name(), declarator.arraySizes(), initializer)), constant.file(), constant.line(), constant.note()));
        }
        unit.constants.clear();
        unit.constants.addAll(constants);
        List<Local> locals = new ArrayList<>();
        for (Local local : unit.locals) {
            Expr initializer = local.initializer() == null ? null : this.rewriteExpression(unit, local.initializer(), new Scope(unit));
            locals.add(local.withInitializer(initializer));
        }
        unit.locals.clear();
        unit.locals.addAll(locals);
    }

    private FunctionItem rewriteFunction(Unit unit, FunctionItem function) {
        Scope scope = new Scope(unit);
        for (Parameter parameter : function.parameters()) {
            if (parameter.name() != null) scope.declare(parameter.name(), unit.types.resolve(new Type(parameter.type().name(), concat(parameter.type().arraySizes(), parameter.arraySizes()))));
        }
        int outerPath = this.optionPath.size();
        this.optionPath.addAll(this.declaredUnder.getOrDefault(key(function), List.of()));
        Block body = (Block) this.rewriteStatement(function.body(), scope, expression -> this.rewriteExpression(unit, expression, scope));
        this.optionPath.subList(outerPath, this.optionPath.size()).clear();
        return new FunctionItem(function.returnType(), function.name(), function.parameters(), body, function.file(), function.line(), function.note());
    }

    /** Rebuilds {@code statement}, giving each of its expressions to {@code rewrite} while {@code scope} tracks the locals. */
    private Stmt rewriteStatement(Stmt statement, Scope scope, ScopedRewrite rewrite) {
        if (statement instanceof Block block) {
            scope.frames.push(new HashMap<>());
            List<Stmt> statements = this.rewriteStatements(block.statements(), scope, rewrite);
            scope.frames.pop();
            return new Block(statements, block.note());
        }
        if (statement instanceof ExprStmt expressionStatement) {
            if (isAbsentWrite(scope, expressionStatement.expression())) return new Empty(statement.note());
            Stmt split = this.splitFragDataWrite(expressionStatement, scope, rewrite);
            return split != null ? split : new ExprStmt(rewrite.apply(expressionStatement.expression()), statement.note());
        }
        if (statement instanceof Declaration declaration) {
            List<Declarator> declarators = new ArrayList<>();
            for (Declarator declarator : declaration.declarators()) {
                Expr initializer = declarator.initializer() == null ? null : rewrite.apply(declarator.initializer());
                AvelShaderType type = scope.unit.types.resolve(new Type(declaration.type().name(), concat(declaration.type().arraySizes(), declarator.arraySizes())));
                if (initializer != null) initializer = this.fitTo(type, initializer, scope);
                declarators.add(new Declarator(declarator.name(), declarator.arraySizes(), initializer));
                scope.declare(declarator.name(), type);
            }
            return new Declaration(declaration.qualifiers(), declaration.type(), declarators, statement.note());
        }
        if (statement instanceof If branch) {
            Expr condition = rewrite.apply(branch.condition());
            Stmt then = this.scoped(branch.then(), scope, rewrite);
            Stmt otherwise = branch.otherwise() == null ? null : this.scoped(branch.otherwise(), scope, rewrite);
            return new If(condition, then, otherwise, statement.note());
        }
        if (statement instanceof For loop) {
            scope.frames.push(new HashMap<>());
            Stmt initializer = loop.initializer() == null ? null : this.rewriteStatement(loop.initializer(), scope, rewrite);
            Expr condition = loop.condition() == null ? null : rewrite.apply(loop.condition());
            Expr step = loop.step() == null ? null : rewrite.apply(loop.step());
            Stmt body = this.scoped(loop.body(), scope, rewrite);
            scope.frames.pop();
            return new For(initializer, condition, step, body, statement.note());
        }
        if (statement instanceof While loop) return new While(rewrite.apply(loop.condition()), this.scoped(loop.body(), scope, rewrite), statement.note());
        if (statement instanceof DoWhile loop) {
            Stmt body = this.scoped(loop.body(), scope, rewrite);
            return new DoWhile(body, rewrite.apply(loop.condition()), statement.note());
        }
        if (statement instanceof Switch choice) {
            Expr value = rewrite.apply(choice.value());
            scope.frames.push(new HashMap<>());
            List<Stmt> body = this.rewriteStatements(choice.body(), scope, rewrite);
            scope.frames.pop();
            return new Switch(value, body, statement.note());
        }
        if (statement instanceof Case label) return label.value() == null ? label : new Case(rewrite.apply(label.value()), statement.note());
        if (statement instanceof Jump jump) return jump.value() == null ? jump : new Jump(jump.keyword(), rewrite.apply(jump.value()), statement.note());
        if (statement instanceof Choice choice) {
            List<Arm<Stmt>> arms = new ArrayList<>();
            int outerPath = this.optionPath.size();
            for (Arm<Stmt> arm : choice.arms()) {
                Expr condition = arm.condition() == null ? null : rewrite.apply(arm.condition());
                int armPath = this.optionPath.size();
                if (arm.condition() != null) this.optionPath.addAll(conjuncts(arm.condition()));
                int undeclaredReads = this.undeclaredReads;
                scope.frames.push(new HashMap<>());
                List<Stmt> body = this.rewriteStatements(arm.body(), scope, rewrite);
                scope.frames.pop();
                if (this.undeclaredReads > undeclaredReads && !this.optionPath.stream().allMatch(this.context.holdsByDefault())) {
                    // Iris compiles only the branches the chosen options take, so a pack can ship one that compiles with no option values.
                    this.notes.add(AvelIncludePaths.displayName(scope.unit.file) + ": the option branch " + AvelSourcePrinter.expression(arm.condition()) + " reads " + this.lastUndeclared + ", which nothing declares there, so the original fails to compile with it; left out");
                    this.undeclaredReads = undeclaredReads;
                    body = List.of();
                }
                this.optionPath.subList(armPath, this.optionPath.size()).clear();
                if (arm.condition() != null) this.optionPath.add(AvelSourcePreprocessor.not(arm.condition()));
                arms.add(new Arm<>(condition, body));
            }
            this.optionPath.subList(outerPath, this.optionPath.size()).clear();
            return new Choice(arms, statement.note());
        }
        return statement;
    }

    private Stmt scoped(Stmt statement, Scope scope, ScopedRewrite rewrite) {
        scope.frames.push(new HashMap<>());
        Stmt rewritten = this.rewriteStatement(statement, scope, rewrite);
        scope.frames.pop();
        return rewritten;
    }

    /**
     * Rewrites a statement list. A statement-level option conditional becomes an {@code if} chain; declarations in it that
     * the following statements use move in front of it.
     */
    private List<Stmt> rewriteStatements(List<Stmt> statements, Scope scope, ScopedRewrite rewrite) {
        List<Stmt> result = new ArrayList<>();
        Map<String, Type> declared = new HashMap<>();
        for (int i = 0; i < statements.size(); i++) {
            Stmt statement = statements.get(i);
            if (statement instanceof Choice choice) {
                Set<String> usedAfter = new HashSet<>();
                for (Stmt later : statements.subList(i + 1, statements.size())) collectNames(later, usedAfter);
                List<Stmt> hoisted = new ArrayList<>();
                Choice lifted = hoist(choice, usedAfter, hoisted, declared, (name, type) -> scope.isLocal(name) && scope.unit.types.resolve(type).equals(scope.lookup(name)));
                for (Stmt declaration : hoisted) result.add(this.rewriteStatement(declaration, scope, rewrite));
                result.add(toIf((Choice) this.rewriteStatement(lifted, scope, rewrite)));
                continue;
            }
            result.add(this.rewriteStatement(statement, scope, rewrite));
        }
        return result;
    }

    /**
     * Moves declarations of names used after {@code choice} in front of it, as its arms become blocks. A nested choice
     * hoists to the same place, since the parser may lift code after an inner {@code #endif} into its arms.
     * {@code declared} holds the names earlier choices of the same list hoisted, which are assigned instead. An arm that
     * declares the name with another type ({@code vec3 shadow} against {@code float shadow}) converts its value to the hoisted one.
     * A name an enclosing block already declares with the same type is assigned too: an arm that declares it there only
     * shadows it, and a declaration in front of the choice would hide the outer value from the arms that do not.
     */
    private static Choice hoist(Choice choice, Set<String> usedAfter, List<Stmt> hoisted, Map<String, Type> declared, BiPredicate<String, Type> isOuterLocal) {
        List<Arm<Stmt>> arms = new ArrayList<>();
        for (Arm<Stmt> arm : choice.arms()) {
            List<Stmt> body = new ArrayList<>();
            for (int i = 0; i < arm.body().size(); i++) {
                Stmt statement = arm.body().get(i);
                if (statement instanceof Choice inner) {
                    Set<String> usedAfterInner = new HashSet<>(usedAfter);
                    for (Stmt later : arm.body().subList(i + 1, arm.body().size())) collectNames(later, usedAfterInner);
                    body.add(hoist(inner, usedAfterInner, hoisted, declared, isOuterLocal));
                    continue;
                }
                if (!(statement instanceof Declaration declaration) || declaration.qualifiers().contains("const") && declaration.declarators().stream().noneMatch(declarator -> usedAfter.contains(declarator.name()))) {
                    body.add(statement);
                    continue;
                }
                List<Declarator> kept = new ArrayList<>();
                for (Declarator declarator : declaration.declarators()) {
                    if (!usedAfter.contains(declarator.name())) {
                        kept.add(declarator);
                        continue;
                    }
                    Type type = new Type(declaration.type().name(), concat(declaration.type().arraySizes(), declarator.arraySizes()));
                    if (isOuterLocal.test(declarator.name(), type)) {
                        if (declarator.initializer() != null) body.add(new ExprStmt(new Assign("=", new Name(declarator.name()), declarator.initializer()), Note.NONE));
                        continue;
                    }
                    Type hoistedType = declared.putIfAbsent(declarator.name(), type);
                    if (hoistedType == null) hoisted.add(new Declaration(List.of(), declaration.type(), List.of(new Declarator(declarator.name(), declarator.arraySizes(), null)), declaration.note()));
                    if (declarator.initializer() == null) continue;
                    boolean isConverted = hoistedType != null && !hoistedType.equals(type) && hoistedType.arraySizes().isEmpty() && type.arraySizes().isEmpty();
                    Expr value = isConverted ? new Call(new Name(hoistedType.name()), List.of(declarator.initializer())) : declarator.initializer();
                    body.add(new ExprStmt(new Assign("=", new Name(declarator.name()), value), Note.NONE));
                }
                if (!kept.isEmpty()) body.add(new Declaration(declaration.qualifiers(), declaration.type(), kept, declaration.note()));
            }
            arms.add(new Arm<>(arm.condition(), body));
        }
        return new Choice(arms, choice.note());
    }

    private static Stmt toIf(Choice choice) {
        Stmt otherwise = null;
        for (int i = choice.arms().size() - 1; i >= 0; i--) {
            Arm<Stmt> arm = choice.arms().get(i);
            Block body = new Block(arm.body(), Note.NONE);
            if (arm.condition() == null) otherwise = body;
            else otherwise = new If(arm.condition(), body, otherwise, i == 0 ? choice.note() : Note.NONE);
        }
        return otherwise == null ? new Empty(Note.NONE) : otherwise;
    }

    private static void collectNames(Stmt statement, Set<String> names) {
        AvelSourceSyntax.expressions(statement, expression -> AvelSourceSyntax.walk(expression, node -> {
            if (node instanceof Name name) names.add(name.name());
        }));
    }

    static Stmt mapStatement(Stmt statement, UnaryOperator<Expr> rewrite) {
        if (statement instanceof Block block) {
            List<Stmt> statements = new ArrayList<>();
            for (Stmt child : block.statements()) statements.add(mapStatement(child, rewrite));
            return new Block(statements, block.note());
        }
        if (statement instanceof ExprStmt expressionStatement) return new ExprStmt(rewrite.apply(expressionStatement.expression()), statement.note());
        if (statement instanceof Declaration declaration) {
            List<Declarator> declarators = new ArrayList<>();
            for (Declarator declarator : declaration.declarators()) declarators.add(new Declarator(declarator.name(), declarator.arraySizes(), declarator.initializer() == null ? null : rewrite.apply(declarator.initializer())));
            return new Declaration(declaration.qualifiers(), declaration.type(), declarators, statement.note());
        }
        if (statement instanceof If branch) return new If(rewrite.apply(branch.condition()), mapStatement(branch.then(), rewrite), branch.otherwise() == null ? null : mapStatement(branch.otherwise(), rewrite), statement.note());
        if (statement instanceof For loop) return new For(loop.initializer() == null ? null : mapStatement(loop.initializer(), rewrite), loop.condition() == null ? null : rewrite.apply(loop.condition()), loop.step() == null ? null : rewrite.apply(loop.step()), mapStatement(loop.body(), rewrite), statement.note());
        if (statement instanceof While loop) return new While(rewrite.apply(loop.condition()), mapStatement(loop.body(), rewrite), statement.note());
        if (statement instanceof DoWhile loop) return new DoWhile(mapStatement(loop.body(), rewrite), rewrite.apply(loop.condition()), statement.note());
        if (statement instanceof Switch choice) {
            List<Stmt> body = new ArrayList<>();
            for (Stmt child : choice.body()) body.add(mapStatement(child, rewrite));
            return new Switch(rewrite.apply(choice.value()), body, statement.note());
        }
        if (statement instanceof Case label) return label.value() == null ? label : new Case(rewrite.apply(label.value()), statement.note());
        if (statement instanceof Jump jump) return jump.value() == null ? jump : new Jump(jump.keyword(), rewrite.apply(jump.value()), statement.note());
        if (statement instanceof Choice choice) {
            List<Arm<Stmt>> arms = new ArrayList<>();
            for (Arm<Stmt> arm : choice.arms()) {
                List<Stmt> body = new ArrayList<>();
                for (Stmt child : arm.body()) body.add(mapStatement(child, rewrite));
                arms.add(new Arm<>(arm.condition() == null ? null : rewrite.apply(arm.condition()), body));
            }
            return new Choice(arms, statement.note());
        }
        return statement;
    }

    /** Rewrites one expression top-down: built-ins, renamed uniforms, outputs and expanded macros, then type fixes bottom-up. */
    private Expr rewriteExpression(Unit unit, Expr expression, Scope scope) {
        return this.rewriteNode(unit, expression, scope, 0);
    }

    private Expr rewriteNode(Unit unit, Expr expression, Scope scope, int depth) {
        if (depth > 32) return expression;
        Expr special = this.peephole(unit, expression, scope, depth);
        if (special != null) return special;
        if (expression instanceof Name name) return this.rewriteName(unit, name.name(), scope, depth);
        if (expression instanceof Member member && member.target() instanceof Name instance && unit.bufferInstances.contains(instance.name()) && !scope.isLocal(instance.name())) return new Name(member.name());
        String absent = absentBufferRead(scope, expression);
        if (absent != null) return zero(absent);
        if (expression instanceof Call call) return this.rewriteCall(unit, call, scope, depth);
        if (expression instanceof Index index && index.target() instanceof Name name && !scope.isLocal(name.name())) {
            Expr builtin = this.indexedBuiltin(unit, name.name(), index.index());
            if (builtin != null) return builtin;
        }
        Expr rebuilt = this.rebuild(unit, expression, scope, depth);
        return this.fix(rebuilt, scope);
    }

    /** Rebuilds a node from rewritten children without looking at the node itself. */
    private Expr rebuild(Unit unit, Expr expression, Scope scope, int depth) {
        if (expression instanceof Member member) return new Member(this.rewriteNode(unit, member.target(), scope, depth), member.name());
        if (expression instanceof Index index) return new Index(this.rewriteNode(unit, index.target(), scope, depth), index.index() == null ? null : this.rewriteNode(unit, index.index(), scope, depth));
        if (expression instanceof Unary unary) return new Unary(unary.operator(), this.rewriteNode(unit, unary.operand(), scope, depth));
        if (expression instanceof Postfix postfix) return new Postfix(postfix.operator(), this.rewriteNode(unit, postfix.operand(), scope, depth));
        if (expression instanceof Binary binary) return new Binary(binary.operator(), this.rewriteNode(unit, binary.left(), scope, depth), this.rewriteNode(unit, binary.right(), scope, depth));
        if (expression instanceof Assign assign) {
            Expr target = this.rewriteNode(unit, assign.target(), scope, depth);
            Expr value = this.rewriteNode(unit, assign.value(), scope, depth);
            String root = rootName(target);
            if (root != null) unit.written.add(root);
            return new Assign(assign.operator(), target, assign.operator().equals("=") ? this.fitTo(scope.unit.types.typeOf(target, scope::lookup), value, scope) : value);
        }
        if (expression instanceof Ternary ternary) {
            Expr then = this.rewriteNode(unit, ternary.then(), scope, depth);
            Expr otherwise = this.rewriteNode(unit, ternary.otherwise(), scope, depth);
            if (isZero(then)) then = this.zeroLike(otherwise, scope);
            if (isZero(otherwise)) otherwise = this.zeroLike(then, scope);
            return new Ternary(this.rewriteNode(unit, ternary.condition(), scope, depth), then, otherwise);
        }
        if (expression instanceof Paren paren) {
            Expr inner = this.rewriteNode(unit, paren.inner(), scope, depth);
            return inner instanceof Name || inner instanceof Literal || inner instanceof Paren || inner instanceof Call ? inner : new Paren(inner);
        }
        if (expression instanceof Sequence sequence) {
            List<Expr> items = new ArrayList<>();
            for (Expr item : sequence.items()) items.add(this.rewriteNode(unit, item, scope, depth));
            return new Sequence(items);
        }
        return expression;
    }

    private static boolean isZero(Expr expression) {
        return expression instanceof Name name && name.name().equals(AvelSourceParser.ZERO);
    }

    /** The zero of {@code value}'s type for a dropped optional operand; an untyped value keeps its shape times zero. */
    private Expr zeroLike(Expr value, Scope scope) {
        AvelShaderType type = scope.unit.types.typeOf(value, scope::lookup);
        return type == null ? new Binary("*", parenthesized(value), new Literal("0.0")) : zero(type.toString());
    }

    private Expr peephole(Unit unit, Expr expression, Scope scope, int depth) {
        if (!(expression instanceof Member member)) return null;
        boolean isFullscreen = this.input.shape() == Shape.FULLSCREEN;
        boolean isTwo = member.name().equals("xy") || member.name().equals("st");
        if (isTwo && member.target() instanceof Paren paren && paren.inner() instanceof Binary product && product.operator().equals("*") && product.left() instanceof Index matrix && matrix.target() instanceof Name matrixName && matrixName.name().equals("gl_TextureMatrix") && !scope.isLocal("gl_TextureMatrix") && product.right() instanceof Name coordinate) {
            String coordinateName = coordinate.name();
            if (isFullscreen && coordinateName.equals("gl_MultiTexCoord0")) return new Name("screen.uv");
            if (coordinateName.equals("gl_MultiTexCoord1") || coordinateName.equals("gl_MultiTexCoord2")) return new Name("vertex.uv2");
        }
        if (isTwo && member.target() instanceof Name name && !scope.isLocal(name.name())) {
            if (name.name().equals("gl_MultiTexCoord0")) return new Name(isFullscreen ? "screen.uv" : "vertex.uv0");
            if (name.name().equals("mc_midTexCoord")) return new Name("vertex.midTex");
        }
        if (member.target() instanceof Name name && name.name().equals("mc_Entity") && !scope.isLocal("mc_Entity")) {
            if (member.name().equals("x")) return new Call(new Name("float"), List.of(new Member(new Name("vertex.entity"), "x")));
            if (member.name().equals("y")) return new Call(new Name("float"), List.of(new Member(new Name("vertex.entity"), "y")));
            if (member.name().equals("xy")) return new Call(new Name("vec2"), List.of(new Name("vertex.entity")));
        }
        if (member.target() instanceof Name name && name.name().equals("gl_Fog") && !scope.isLocal("gl_Fog")) {
            return switch (member.name()) {
                case "color" -> new Call(new Name("vec4"), List.of(new Name("fogColor"), new Literal("1.0")));
                case "start" -> new Name("fogStart");
                case "end" -> new Name("fogEnd");
                case "density" -> new Name("fogDensity");
                case "scale" -> new Paren(new Binary("/", new Literal("1.0"), new Paren(new Binary("-", new Name("fogEnd"), new Name("fogStart")))));
                default -> null;
            };
        }
        if (member.target() instanceof Call call && call.callee() instanceof Name callee && SHADOW_FUNCTIONS.contains(callee.name()) && SWIZZLE_FIRST.contains(member.name())) {
            List<Expr> arguments = new ArrayList<>();
            for (Expr argument : call.arguments()) arguments.add(this.rewriteNode(unit, argument, scope, depth));
            return new Call(new Name(shadowFunction(callee.name())), arguments);
        }
        return null;
    }

    private static String shadowFunction(String name) {
        return switch (name) {
            case "shadow2DLod" -> "textureLod";
            case "shadow2DProj" -> "textureProj";
            case "shadow2DProjLod" -> "textureProjLod";
            case "shadow2DGrad" -> "textureGrad";
            default -> "texture";
        };
    }

    private Expr indexedBuiltin(Unit unit, String name, Expr index) {
        int slot = index instanceof Literal literal && literal.text().matches("\\d+") ? Integer.parseInt(literal.text()) : -1;
        switch (name) {
            case "gl_FragData" -> {
                if (unit.kind != StageKind.FRAGMENT) return null;
                String target = slot < 0 ? null : this.fragDataTarget(slot);
                if (target == null) {
                    this.problems.add(AvelIncludePaths.displayName(unit.file) + ": gl_FragData index " + AvelSourcePrinter.expression(index) + " has no draw buffer");
                    return new Name("gl_FragData");
                }
                return new Name(target);
            }
            case "gl_TextureMatrix" -> {
                if (slot == 0) return this.input.shape() == Shape.FULLSCREEN ? parse("mat4(1.0)") : new Name("textureMatrix");
                if (slot == 1 || slot == 2) return LIGHTMAP_MATRIX;
                return null;
            }
            case "gl_TexCoord" -> {
                if (slot < 0) return null;
                String generated = "texCoord" + slot;
                unit.generated.add(generated);
                return new Name(generated);
            }
            default -> {
                return null;
            }
        }
    }

    private Expr rewriteName(Unit unit, String name, Scope scope, int depth) {
        if (scope.isLocal(name)) return new Name(name);
        Expr conversion = unit.conversions.get(name);
        if (conversion != null) return conversion;
        String renamed = unit.renames.get(name);
        if (renamed != null) return new Name(renamed);
        FragmentOutput output = unit.fragmentOutputs.get(name);
        if (output != null) return this.outputTarget(output, unit.file);
        Expr zero = unit.zeros.get(name);
        if (zero != null) return zero;
        MacroUse macro = this.onlyMacro(unit, name);
        if (macro != null && !macro.macro().isFunctionLike()) {
            if (macro.kind() == MacroKind.FUNCTION) return new Call(new Name(name), List.of());
            if (macro.kind() == MacroKind.EXPAND) return this.expandObject(unit, name, scope, depth);
        }
        Expr builtin = this.builtin(unit, name);
        if (builtin != null) return builtin;
        if (!name.equals("true") && !name.equals("false") && !this.isGlobalName(unit, name) && !this.context.host().containsKey(name) && !this.context.packGlobals().containsKey(name) && !this.context.hostConstants().contains(name) && !this.context.constants().contains(name)) {
            this.undeclaredReads++;
            this.lastUndeclared = name;
        }
        return new Name(name);
    }

    private Expr expandObject(Unit unit, String name, Scope scope, int depth) {
        List<MacroUse> uses = unit.macros.get(name);
        Expr value = null;
        for (int i = uses.size() - 1; i >= 0; i--) {
            MacroUse use = uses.get(i);
            if (use.body() == null) continue;
            Expr expanded = this.rewriteNode(unit, use.body(), scope, depth + 1);
            value = value == null || use.condition().equals(AvelSourcePreprocessor.TRUE) ? expanded : new Ternary(use.condition(), parenthesized(expanded), value);
        }
        if (value == null) return new Name(name);
        return value instanceof Name || value instanceof Literal || value instanceof Call || value instanceof Member ? value : new Paren(value);
    }

    private Expr builtin(Unit unit, String name) {
        boolean isVertex = unit.kind == StageKind.VERTEX;
        boolean isFullscreen = this.input.shape() == Shape.FULLSCREEN;
        switch (name) {
            case "gl_FragCoord":
                return new Name("fragment.coord");
            case "gl_GlobalInvocationID":
                return new Name("compute.id");
            case "gl_LocalInvocationID":
                return new Name("compute.local");
            case "gl_WorkGroupID":
                return new Name("compute.group");
            case "gl_LocalInvocationIndex":
                return new Name("compute.index");
            case "gl_NumWorkGroups":
                return new Name("compute.groups");
            case "gl_WorkGroupSize":
                return parse("uvec3(" + unit.localSize[0] + "u, " + unit.localSize[1] + "u, " + unit.localSize[2] + "u)");
            case "gl_FragDepth":
                return new Name("fragment.depth");
            case "gl_FrontFacing":
                return new Name("fragment.front");
            case "gl_VertexID":
                return new Name("vertex.id");
            case "gl_InstanceID":
                return new Name("vertex.instance");
            case "gl_FragColor": {
                String target = this.fragDataTarget(0);
                if (target == null) this.problems.add(AvelIncludePaths.displayName(unit.file) + ": gl_FragColor has no draw buffer");
                return new Name(target == null ? name : target);
            }
            case "gl_Position":
                return new Name(isFullscreen ? "vertexPosition" : "position");
            case "gl_Vertex":
                return isFullscreen ? FULLSCREEN_VERTEX : new Name("vertex.position");
            case "gl_Normal":
                return isFullscreen ? parse("vec3(0.0, 0.0, 1.0)") : new Name("vertex.normal");
            case "gl_Color":
                if (isFullscreen) return parse("vec4(1.0)");
                if (isVertex) return new Name("vertex.color");
                unit.generated.add("frontColor");
                return new Name("frontColor");
            case "gl_FrontColor":
                unit.generated.add("frontColor");
                return new Name("frontColor");
            case "gl_FogFragCoord":
                unit.generated.add("fogFragCoord");
                return new Name("fogFragCoord");
            case "gl_MultiTexCoord0":
                return isFullscreen ? parse("vec4(screen.uv, 0.0, 1.0)") : parse("vec4(vertex.uv0, 0.0, 1.0)");
            case "gl_MultiTexCoord1", "gl_MultiTexCoord2":
                return LIGHTMAP_COORD;
            case "gl_MultiTexCoord3":
                return parse("vec4(vertex.midTex, 0.0, 1.0)");
            case "gl_ModelViewMatrix":
                return new Name("modelViewMatrix");
            case "gl_ProjectionMatrix":
                return new Name("projectionMatrix");
            case "gl_ModelViewMatrixInverse":
                return new Name("modelViewMatrixInverse");
            case "gl_ProjectionMatrixInverse":
                return new Name("projectionMatrixInverse");
            case "gl_ModelViewProjectionMatrix":
                return parse("(projectionMatrix * modelViewMatrix)");
            case "gl_NormalMatrix":
                return new Name("normalMatrix");
            case "dhMaterialId":
                return new Name("vertex.dhMaterial");
            case "mc_Entity":
                return parse("vec4(vec2(vertex.entity), 0.0, 0.0)");
            case "mc_midTexCoord":
                return unit.inputs.containsKey(name) && unit.inputs.get(name).name().equals("vec2") ? new Name("vertex.midTex") : parse("vec4(vertex.midTex, 0.0, 1.0)");
            case "at_midBlock":
                return unit.inputs.containsKey(name) && unit.inputs.get(name).name().equals("vec3") ? parse("vertex.midBlock.xyz") : new Name("vertex.midBlock");
            case "at_tangent":
                return unit.inputs.containsKey(name) && unit.inputs.get(name).name().equals("vec3") ? parse("vertex.tangent.xyz") : new Name("vertex.tangent");
            case "vaPosition":
                return parse("vertex.position.xyz");
            case "vaColor":
                return new Name("vertex.color");
            case "vaUV0":
                return new Name("vertex.uv0");
            case "vaUV2":
                return parse("ivec2(vertex.uv2 * 256.0 - 8.0)");
            case "vaNormal":
                return new Name("vertex.normal");
            default:
                return null;
        }
    }

    private Expr rewriteCall(Unit unit, Call call, Scope scope, int depth) {
        if (call.callee() instanceof Name callee && !scope.isLocal(callee.name())) {
            String name = callee.name();
            MacroUse macro = this.onlyMacro(unit, name);
            if (macro != null && macro.macro().isFunctionLike() && macro.kind() == MacroKind.EXPAND && macro.body() != null) return this.expandCall(unit, macro, call, scope, depth);
            Expr aliased = aliasedCall(unit, name, call);
            if (aliased != null && depth < 32) return this.rewriteNode(unit, aliased, scope, depth + 1);
            List<Expr> arguments = new ArrayList<>();
            for (Expr argument : call.arguments()) arguments.add(outputValue(unit, argument, this.rewriteNode(unit, argument, scope, depth), scope));
            if (name.equals("ftransform")) return this.input.shape() == Shape.FULLSCREEN ? FULLSCREEN_VERTEX : parse("(projectionMatrix * modelViewMatrix * vertex.position)");
            if (SHADOW_FUNCTIONS.contains(name)) return new Call(new Name("vec4"), List.of(this.textureCall(scope, shadowFunction(name), arguments)));
            String texture = TEXTURE_FUNCTIONS.getOrDefault(name, name);
            boolean isTextureBuiltin = !arguments.isEmpty() && !unit.types.isFunction(name) && TEXTURE_FUNCTION.matcher(texture).matches() && AvelShaderBuiltins.exists(texture);
            if (isTextureBuiltin) return this.textureCall(scope, texture, arguments);
            if (macro == null && !unit.renames.containsKey(name) && !this.isKnownName(unit, name) && !AvelShaderBuiltins.exists(texture)) {
                this.undeclaredReads++;
                this.lastUndeclared = name;
            }
            Call rebuilt = new Call(new Name(unit.renames.getOrDefault(name, name)), arguments);
            return this.fitArguments(unit, rebuilt, scope);
        }
        List<Expr> arguments = new ArrayList<>();
        for (Expr argument : call.arguments()) arguments.add(this.rewriteNode(unit, argument, scope, depth));
        Expr callee = call.callee() instanceof Index index && index.target() instanceof Name ? call.callee() : this.rewriteNode(unit, call.callee(), scope, depth);
        return new Call(callee, arguments);
    }

    /** A declared output handed to a function as a value; AvelSL reads a bare target name there as its sampler. */
    private static Expr outputValue(Unit unit, Expr argument, Expr rewritten, Scope scope) {
        if (unit.kind != StageKind.FRAGMENT || !(rewritten instanceof Name)) return rewritten;
        Expr root = argument instanceof Index index ? index.target() : argument;
        if (!(root instanceof Name name) || scope.isLocal(name.name())) return rewritten;
        boolean isOutput = unit.fragmentOutputs.containsKey(name.name()) || name.name().equals("gl_FragColor") || name.name().equals("gl_FragData");
        return isOutput ? new Member(rewritten, "rgba") : rewritten;
    }

    /** A call through object-like macros that name a function ({@code #define display_eotf srgb_eotf}), one per option alternative; null otherwise. */
    private static Expr aliasedCall(Unit unit, String name, Call call) {
        List<MacroUse> uses = unit.macros.get(name);
        if (uses == null) return null;
        Expr value = null;
        for (int i = uses.size() - 1; i >= 0; i--) {
            MacroUse use = uses.get(i);
            if (use.macro().isFunctionLike() || use.kind() != MacroKind.EXPAND || !(use.body() instanceof Name target) || target.name().equals(name)) return null;
            Expr aliased = new Call(target, call.arguments());
            value = value == null || use.condition().equals(AvelSourcePreprocessor.TRUE) ? aliased : new Ternary(use.condition(), aliased, value);
        }
        return value;
    }

    /**
     * A built-in texture call. GLSL has no texture values, so a call on a choice of textures, as an option macro leaves
     * it, becomes a choice of calls; a read of an absent texture is the 0 GL gives.
     */
    private Expr textureCall(Scope scope, String function, List<Expr> arguments) {
        Expr first = arguments.get(0) instanceof Paren paren ? paren.inner() : arguments.get(0);
        if (first instanceof Ternary choice) {
            List<Expr> then = new ArrayList<>(arguments);
            then.set(0, choice.then());
            List<Expr> otherwise = new ArrayList<>(arguments);
            otherwise.set(0, choice.otherwise());
            return new Paren(new Ternary(choice.condition(), this.textureCall(scope, function, then), this.textureCall(scope, function, otherwise)));
        }
        boolean isImageFetch = function.equals("texelFetch") && arguments.size() == 3 && first instanceof Name image && !scope.isLocal(image.name()) && this.context.packGlobals().get(image.name()) instanceof Opaque opaque && opaque.kind() == AvelShaderType.Kind.IMAGE && arguments.get(2) instanceof Literal level && level.text().equals("0");
        // A pack image read through its sampler: Iris binds both to one texture, so a pass that stores into the image reads it as a storage image too.
        if (isImageFetch) return new Call(new Name("imageLoad"), arguments.subList(0, 2));
        Call call = new Call(new Name(function), arguments);
        String absentType = absentTexture(scope, call);
        String result = absentType == null ? null : absentResult(function, absentType);
        if (result == null) return call;
        this.unprovided.add(((Name) first).name());
        return zero(result);
    }

    /** The GLSL type of the absent texture {@code call} reads or writes as its first argument, or null. */
    private static String absentTexture(Scope scope, Call call) {
        if (call.arguments().isEmpty() || !(call.arguments().get(0) instanceof Name texture) || scope.isLocal(texture.name())) return null;
        return scope.unit.absentTextures.get(texture.name());
    }

    /** Stores and atomics on an absent image or storage block go nowhere, as on an unbound GL unit or binding. */
    private static boolean isAbsentWrite(Scope scope, Expr expression) {
        if (expression instanceof Assign assign) return isAbsentBuffer(scope, rootName(assign.target()));
        if (expression instanceof Postfix postfix) return isAbsentBuffer(scope, rootName(postfix.operand()));
        if (expression instanceof Unary unary && (unary.operator().equals("++") || unary.operator().equals("--"))) return isAbsentBuffer(scope, rootName(unary.operand()));
        if (!(expression instanceof Call call) || !(call.callee() instanceof Name callee)) return false;
        if (callee.name().startsWith("atomic")) return !call.arguments().isEmpty() && isAbsentBuffer(scope, rootName(call.arguments().get(0)));
        return (callee.name().equals("imageStore") || callee.name().startsWith("imageAtomic")) && absentTexture(scope, call) != null;
    }

    private static boolean isAbsentBuffer(Scope scope, String instance) {
        return instance != null && scope.unit.absentBuffers.containsKey(instance) && !scope.isLocal(instance);
    }

    /** The type a read of an absent storage block member or array element gives, or null when {@code expression} is no such read. */
    private static String absentBufferRead(Scope scope, Expr expression) {
        boolean isElement = expression instanceof Index;
        Expr member = expression instanceof Index index ? index.target() : expression;
        if (!(member instanceof Member read) || !(read.target() instanceof Name instance) || !isAbsentBuffer(scope, instance.name())) return null;
        Type type = scope.unit.absentBuffers.get(instance.name()).get(read.name());
        return type != null && type.arraySizes().size() == (isElement ? 1 : 0) ? type.name() : null;
    }

    /** The type {@code function} returns for a texture of {@code textureType}; null for functions that return nothing. */
    private static String absentResult(String function, String textureType) {
        String prefix = textureType.startsWith("u") ? "u" : textureType.startsWith("isampler") || textureType.startsWith("iimage") ? "i" : "";
        boolean isShadow = textureType.endsWith("Shadow");
        return switch (function) {
            case "texture", "textureLod", "textureProj", "textureProjLod", "textureGrad", "textureProjGrad", "textureOffset", "textureLodOffset", "textureProjOffset", "textureGradOffset" -> isShadow ? "float" : prefix + "vec4";
            case "texelFetch", "texelFetchOffset", "textureGather", "textureGatherOffset", "imageLoad" -> prefix + "vec4";
            case "imageAtomicAdd", "imageAtomicMin", "imageAtomicMax", "imageAtomicAnd", "imageAtomicOr", "imageAtomicXor", "imageAtomicExchange", "imageAtomicCompSwap" -> prefix.equals("u") ? "uint" : "int";
            case "textureSize", "imageSize" -> sizeType(textureType);
            case "textureQueryLevels", "textureSamples", "imageSamples" -> "int";
            case "textureQueryLod" -> "vec2";
            default -> null;
        };
    }

    private static String sizeType(String textureType) {
        if (textureType.contains("Cube")) return textureType.contains("Array") ? "ivec3" : "ivec2";
        if (textureType.contains("1DArray")) return "ivec2";
        if (textureType.contains("1D") || textureType.contains("Buffer")) return "int";
        if (textureType.contains("2DArray") || textureType.contains("3D")) return "ivec3";
        return "ivec2";
    }

    private Expr expandCall(Unit unit, MacroUse macro, Call call, Scope scope, int depth) {
        Map<String, Expr> arguments = new HashMap<>();
        for (int i = 0; i < macro.macro().parameters().size() && i < call.arguments().size(); i++) arguments.put(macro.macro().parameters().get(i), call.arguments().get(i));
        Expr substituted = AvelSourceSyntax.map(macro.body(), node -> node instanceof Name name && arguments.containsKey(name.name()) ? wrap(arguments.get(name.name())) : node);
        Expr expanded = this.rewriteNode(unit, substituted, scope, depth + 1);
        return expanded instanceof Name || expanded instanceof Literal || expanded instanceof Call || expanded instanceof Paren ? expanded : new Paren(expanded);
    }

    private static Expr wrap(Expr expression) {
        return expression instanceof Name || expression instanceof Literal || expression instanceof Call || expression instanceof Paren || expression instanceof Member || expression instanceof Index ? expression : new Paren(expression);
    }

    /* Type fixes for implicit conversions GLSL drivers accept and the checker does not. */

    private Expr fix(Expr expression, Scope scope) {
        if (!(expression instanceof Binary binary)) return expression;
        AvelSourceTypes types = scope.unit.types;
        AvelShaderType left = types.typeOf(binary.left(), scope::lookup);
        AvelShaderType right = types.typeOf(binary.right(), scope::lookup);
        if (left == null || right == null) return expression;
        boolean isLeftBool = AvelShaderTypes.isBoolScalar(left);
        boolean isRightBool = AvelShaderTypes.isBoolScalar(right);
        if (isLeftBool == isRightBool) return expression;
        Expr flag = isLeftBool ? binary.left() : binary.right();
        Expr other = isLeftBool ? binary.right() : binary.left();
        if ((binary.operator().equals("==") || binary.operator().equals("!=")) && other instanceof Literal literal && (literal.text().equals("0") || literal.text().equals("1"))) {
            boolean isTrue = literal.text().equals("1") == binary.operator().equals("==");
            return isTrue ? flag : AvelSourcePreprocessor.not(flag);
        }
        AvelShaderType numeric = isLeftBool ? right : left;
        if (!(numeric instanceof Numeric number) || binary.operator().equals("&&") || binary.operator().equals("||")) return expression;
        Expr converted = new Call(new Name(number.scalar() == Scalar.INT ? "int" : number.scalar() == Scalar.UINT ? "uint" : "float"), List.of(flag));
        return isLeftBool ? new Binary(binary.operator(), converted, binary.right()) : new Binary(binary.operator(), binary.left(), converted);
    }

    /** Converts a bool value stored into a number, as GLSL drivers do for uniforms Iris declares as int. */
    private Expr fitTo(AvelShaderType target, Expr value, Scope scope) {
        if (!(target instanceof Numeric number) || !number.isScalar() || number.scalar() == Scalar.BOOL) return value;
        AvelShaderType type = scope.unit.types.typeOf(value, scope::lookup);
        if (type == null || !AvelShaderTypes.isBoolScalar(type)) return value;
        return new Call(new Name(number.scalar() == Scalar.INT ? "int" : number.scalar() == Scalar.UINT ? "uint" : "float"), List.of(value));
    }

    private Expr fitArguments(Unit unit, Call call, Scope scope) {
        if (!(call.callee() instanceof Name callee)) return call;
        List<AvelSourceTypes.Declared> declared = unit.types.declared(callee.name());
        if (declared.size() != 1 || declared.get(0).parameters().size() != call.arguments().size()) return call;
        List<Expr> arguments = new ArrayList<>();
        for (int i = 0; i < call.arguments().size(); i++) arguments.add(this.fitTo(declared.get(0).parameters().get(i), call.arguments().get(i), scope));
        return new Call(callee, arguments);
    }

    /* Handing stage globals to functions. */

    private record Needs(Set<String> reads, Set<String> writes) {
    }

    /** @param blockNames names the stage block declares besides the unit's own globals, such as inlined vertex outputs */
    private void thread(Unit unit, Set<String> blockNames) {
        this.demoteConstants(unit);
        renameShadowingLocals(unit, blockNames);
        Map<String, Type> threaded = new LinkedHashMap<>();
        Map<String, List<Expr>> sizes = new HashMap<>();
        Set<String> constantNames = new HashSet<>();
        for (VariableItem constant : unit.constants) constantNames.add(constant.declarators().get(0).name());
        Map<String, Needs> needs = new HashMap<>();
        for (FunctionItem function : unit.functions) needs.computeIfAbsent(function.name(), key -> new Needs(new LinkedHashSet<>(), new LinkedHashSet<>()));
        Set<String> writtenAnywhere = new HashSet<>(unit.written);
        List<Local> stillLocal = new ArrayList<>();
        for (Local local : unit.locals) {
            boolean isConstant = local.initializer() != null && !writtenAnywhere.contains(local.name()) && this.isConstantInitializer(unit, local.initializer(), constantNames);
            if (isConstant) {
                unit.constants.add(new VariableItem(List.of("const"), null, local.type(), List.of(new Declarator(local.name(), local.sizes(), local.initializer())), local.file(), local.line(), local.note()));
                constantNames.add(local.name());
            } else {
                stillLocal.add(local);
            }
        }
        unit.locals.clear();
        unit.locals.addAll(stillLocal);
        for (Local local : unit.locals) {
            threaded.put(local.name(), local.type());
            sizes.put(local.name(), local.sizes());
        }
        Map<String, Type> interpolants = unit.kind == StageKind.VERTEX ? unit.outputs : unit.inputs;
        for (Map.Entry<String, Type> interpolant : interpolants.entrySet()) {
            if (!(unit.kind == StageKind.VERTEX && unit.inputs.containsKey(interpolant.getKey()))) threaded.putIfAbsent(interpolant.getKey(), interpolant.getValue());
        }
        for (String generated : unit.generated) threaded.putIfAbsent(generated, Type.of(generated.equals("fogFragCoord") ? "float" : "vec4"));
        if (threaded.isEmpty()) return;
        Map<String, Set<String>> calls = new HashMap<>();
        for (FunctionItem function : unit.functions) {
            Set<String> shadowed = new HashSet<>();
            for (Parameter parameter : function.parameters()) shadowed.add(parameter.name());
            collectDeclared(function.body(), shadowed);
            Needs own = needs.get(function.name());
            Set<String> callees = calls.computeIfAbsent(function.name(), key -> new HashSet<>());
            forEachExpression(function.body(), expression -> AvelSourceSyntax.walk(expression, node -> {
                if (node instanceof Name name && threaded.containsKey(name.name()) && !shadowed.contains(name.name())) own.reads().add(name.name());
                if (node instanceof Call call && call.callee() instanceof Name callee && needs.containsKey(callee.name())) callees.add(callee.name());
                Expr target = node instanceof Assign assign ? assign.target() : node instanceof Postfix postfix ? postfix.operand() : node instanceof Unary unary && (unary.operator().equals("++") || unary.operator().equals("--")) ? unary.operand() : null;
                String root = target == null ? null : rootName(target);
                if (root != null && threaded.containsKey(root) && !shadowed.contains(root)) own.writes().add(root);
            }));
        }
        for (boolean isChanged = true; isChanged; ) {
            isChanged = false;
            for (Map.Entry<String, Set<String>> caller : calls.entrySet()) {
                Needs own = needs.get(caller.getKey());
                for (String callee : caller.getValue()) {
                    Needs other = needs.get(callee);
                    isChanged |= own.reads().addAll(other.reads()) | own.writes().addAll(other.writes());
                }
            }
        }
        List<FunctionItem> functions = new ArrayList<>();
        for (FunctionItem function : unit.functions) {
            Needs own = needs.get(function.name());
            List<Parameter> parameters = new ArrayList<>(function.parameters());
            for (String name : threaded.keySet()) {
                if (!own.reads().contains(name) && !own.writes().contains(name)) continue;
                Type type = threaded.get(name);
                parameters.add(new Parameter(own.writes().contains(name) ? List.of("inout") : List.of(), type, name, sizes.getOrDefault(name, List.of())));
            }
            Block body = (Block) mapStatement(function.body(), expression -> threadCalls(expression, needs, threaded.keySet()));
            functions.add(new FunctionItem(function.returnType(), function.name(), parameters, body, function.file(), function.line(), function.note()));
        }
        unit.functions.clear();
        unit.functions.addAll(functions);
        if (unit.main != null) unit.main = unit.main.withBody((Block) mapStatement(unit.main.body(), expression -> threadCalls(expression, needs, threaded.keySet())));
        List<Local> locals = new ArrayList<>();
        for (Local local : unit.locals) locals.add(local.withInitializer(local.initializer() == null ? null : threadCalls(local.initializer(), needs, threaded.keySet())));
        unit.locals.clear();
        unit.locals.addAll(locals);
    }

    private static Expr threadCalls(Expr expression, Map<String, Needs> needs, Set<String> order) {
        return AvelSourceSyntax.map(expression, node -> {
            if (!(node instanceof Call call) || !(call.callee() instanceof Name callee)) return node;
            Needs callNeeds = needs.get(callee.name());
            if (callNeeds == null || callNeeds.reads().isEmpty() && callNeeds.writes().isEmpty()) return node;
            List<Expr> arguments = new ArrayList<>(call.arguments());
            for (String name : order) {
                if (callNeeds.reads().contains(name) || callNeeds.writes().contains(name)) arguments.add(new Name(name));
            }
            return new Call(callee, arguments);
        });
    }

    /**
     * Stage globals become names of the stage block and parameters of the functions that read them, so a top-level local
     * or a parameter named like one would redeclare it; it gets a {@code _} suffix from its declaration on, and earlier
     * statements, like calls to functions that read the global, still read the global.
     */
    private static void renameShadowingLocals(Unit unit, Set<String> blockNames) {
        Set<String> stageNames = new HashSet<>(blockNames);
        stageNames.addAll(unit.inputs.keySet());
        stageNames.addAll(unit.outputs.keySet());
        stageNames.addAll(unit.generated);
        for (Local local : unit.locals) stageNames.add(local.name());
        unit.functions.replaceAll(function -> withoutShadowing(function, stageNames));
        if (unit.main != null) unit.main = withoutShadowing(unit.main, stageNames);
    }

    private static FunctionItem withoutShadowing(FunctionItem function, Set<String> stageNames) {
        List<Stmt> statements = new ArrayList<>(function.body().statements());
        Map<String, String> parameterRenames = new HashMap<>();
        List<Parameter> parameters = new ArrayList<>();
        for (Parameter parameter : function.parameters()) {
            String name = stageNames.contains(parameter.name()) ? parameter.name() + "_" : parameter.name();
            if (!name.equals(parameter.name())) parameterRenames.put(parameter.name(), name);
            parameters.add(new Parameter(parameter.qualifiers(), parameter.type(), name, parameter.arraySizes()));
        }
        if (!parameterRenames.isEmpty()) statements.replaceAll(statement -> mapStatement(statement, expression -> AvelSourceSyntax.map(expression, node -> node instanceof Name name && parameterRenames.containsKey(name.name()) ? new Name(parameterRenames.get(name.name())) : node)));
        for (int i = 0; i < statements.size(); i++) {
            if (!(statements.get(i) instanceof Declaration declaration)) continue;
            Map<String, String> renames = new HashMap<>();
            List<Declarator> declarators = new ArrayList<>();
            for (Declarator declarator : declaration.declarators()) {
                String name = stageNames.contains(declarator.name()) ? declarator.name() + "_" : declarator.name();
                if (!name.equals(declarator.name())) renames.put(declarator.name(), name);
                declarators.add(new Declarator(name, declarator.arraySizes(), declarator.initializer()));
            }
            if (renames.isEmpty()) continue;
            statements.set(i, new Declaration(declaration.qualifiers(), declaration.type(), declarators, declaration.note()));
            for (int j = i + 1; j < statements.size(); j++) {
                statements.set(j, mapStatement(statements.get(j), expression -> AvelSourceSyntax.map(expression, node -> node instanceof Name name && renames.containsKey(name.name()) ? new Name(renames.get(name.name())) : node)));
            }
        }
        return new FunctionItem(function.returnType(), function.name(), parameters, new Block(statements, function.body().note()), function.file(), function.line(), function.note());
    }

    /**
     * Lenient drivers accept a GLSL constant that calls a pack function, an AvelSL constant may not; such a constant and
     * those built on it become stage locals, ahead of the other locals since they read only constants and uniforms.
     */
    private void demoteConstants(Unit unit) {
        Set<String> functions = new HashSet<>();
        for (FunctionItem function : unit.functions) functions.add(function.name());
        Set<String> demoted = new HashSet<>();
        List<Local> locals = new ArrayList<>();
        List<VariableItem> constants = new ArrayList<>();
        for (VariableItem constant : unit.constants) {
            Declarator declarator = constant.declarators().get(0);
            boolean[] isRuntime = {false};
            if (declarator.initializer() != null) {
                AvelSourceSyntax.walk(declarator.initializer(), node -> {
                    if (node instanceof Call call && call.callee() instanceof Name callee && functions.contains(callee.name())) isRuntime[0] = true;
                    if (node instanceof Name name && demoted.contains(name.name())) isRuntime[0] = true;
                });
            }
            if (isRuntime[0]) {
                demoted.add(declarator.name());
                locals.add(new Local(declarator.name(), constant.type(), declarator.arraySizes(), declarator.initializer(), constant.file(), constant.line(), constant.note()));
            } else {
                constants.add(constant);
            }
        }
        if (demoted.isEmpty()) return;
        unit.constants.clear();
        unit.constants.addAll(constants);
        unit.locals.addAll(0, locals);
    }

    private boolean isConstantInitializer(Unit unit, Expr initializer, Set<String> constantNames) {
        boolean[] isConstant = {true};
        AvelSourceSyntax.walk(initializer, node -> {
            if (node instanceof Call call && call.callee() instanceof Name callee) {
                boolean isPure = unit.types.resolve(callee.name()) != null || AvelShaderBuiltins.exists(callee.name()) && !callee.name().startsWith("texture") && !callee.name().startsWith("image");
                if (!isPure) isConstant[0] = false;
            } else if (node instanceof Name name) {
                boolean isKnown = constantNames.contains(name.name()) || this.context.constants().contains(name.name()) || this.context.hostConstants().contains(name.name()) || unit.types.resolve(name.name()) != null || AvelShaderBuiltins.exists(name.name());
                if (!isKnown) isConstant[0] = false;
            }
        });
        return isConstant[0];
    }

    private static void collectDeclared(Stmt statement, Set<String> names) {
        if (statement instanceof Declaration declaration) {
            for (Declarator declarator : declaration.declarators()) names.add(declarator.name());
        } else if (statement instanceof Block block) {
            for (Stmt child : block.statements()) collectDeclared(child, names);
        } else if (statement instanceof If branch) {
            collectDeclared(branch.then(), names);
            if (branch.otherwise() != null) collectDeclared(branch.otherwise(), names);
        } else if (statement instanceof For loop) {
            if (loop.initializer() != null) collectDeclared(loop.initializer(), names);
            collectDeclared(loop.body(), names);
        } else if (statement instanceof While loop) {
            collectDeclared(loop.body(), names);
        } else if (statement instanceof DoWhile loop) {
            collectDeclared(loop.body(), names);
        } else if (statement instanceof Switch choice) {
            for (Stmt child : choice.body()) collectDeclared(child, names);
        }
    }

    private static void forEachExpression(Stmt statement, Consumer<Expr> visitor) {
        AvelSourceSyntax.expressions(statement, visitor);
    }

    /* Printing the pass. */

    private Output assemble(Unit vertex, Unit fragment) {
        if (fragment.main == null) this.problems.add(AvelIncludePaths.displayName(fragment.file) + (fragment.kind == StageKind.COMPUTE ? ": compute shader has no main()" : ": fragment shader has no main()"));
        if (vertex != null && vertex.main == null) this.problems.add(AvelIncludePaths.displayName(vertex.file) + ": vertex shader has no main()");
        if (vertex != null) this.renameConflicts(vertex, fragment);
        Map<String, Helper> helpers = new LinkedHashMap<>();
        Set<String> reachable = new HashSet<>();
        List<Unit> units = vertex == null ? List.of(fragment) : List.of(vertex, fragment);
        for (Unit unit : units) this.collectHelpers(unit, helpers, reachable);
        StringBuilder body = new StringBuilder();
        Set<String> references = new LinkedHashSet<>();
        if (fragment.kind == StageKind.COMPUTE) {
            body.append(AvelSourcePrinter.INDENT).append("compute(").append(fragment.localSize[0]).append(", ").append(fragment.localSize[1]).append(", ").append(fragment.localSize[2]).append(") {\n");
            this.printFragment(fragment, null, body, false);
            body.append(AvelSourcePrinter.INDENT).append("}\n");
        } else if (this.input.shape() == Shape.SCENE && vertex != null) {
            body.append(AvelSourcePrinter.INDENT).append("vertex {\n");
            this.printVertex(vertex, fragment, body);
            body.append(AvelSourcePrinter.INDENT).append("}\n");
            body.append(AvelSourcePrinter.INDENT).append("fragment {\n");
            this.printFragment(fragment, vertex, body, false);
            body.append(AvelSourcePrinter.INDENT).append("}\n");
        } else {
            body.append(AvelSourcePrinter.INDENT).append("fragment {\n");
            if (vertex != null) this.printInlinedVertex(vertex, fragment, body);
            this.printFragment(fragment, vertex, body, vertex != null);
            body.append(AvelSourcePrinter.INDENT).append("}\n");
        }
        collectWords(body.toString(), references);
        Set<String> written = new LinkedHashSet<>();
        for (String name : fragment.written) {
            if (this.input.targetPrefix() != null && name.startsWith(this.input.targetPrefix())) written.add(name);
        }
        for (FragmentOutput output : fragment.fragmentOutputs.values()) {
            String target = this.defaultTarget(this.outputTargets(output.location()));
            if (target != null && fragment.written.contains(target)) written.add(target);
        }
        Set<String> used = new HashSet<>(references);
        for (Helper helper : helpers.values()) used.addAll(helper.references());
        for (Map.Entry<String, String> texture : this.missingTextures.entrySet()) {
            if (used.contains(texture.getKey())) this.problems.add(texture.getValue());
        }
        return new Output(List.copyOf(helpers.values()), body.toString(), references, written, this.unprovided, this.notes, this.problems);
    }

    /** Functions both stages define under one name but with different bodies get a stage suffix in the vertex stage. */
    private void renameConflicts(Unit vertex, Unit fragment) {
        Map<String, String> fragmentTexts = new HashMap<>();
        for (FunctionItem function : fragment.functions) fragmentTexts.put(key(function), AvelSourcePrinter.function(function));
        Set<String> conflicting = new HashSet<>();
        for (FunctionItem function : vertex.functions) {
            String text = fragmentTexts.get(key(function));
            boolean isNameShared = fragment.functions.stream().anyMatch(other -> other.name().equals(function.name()));
            if (isNameShared && (text == null || !text.equals(AvelSourcePrinter.function(function)))) conflicting.add(function.name());
        }
        Map<String, String> constants = new HashMap<>();
        for (VariableItem constant : fragment.constants) constants.put(constant.declarators().get(0).name(), AvelSourcePrinter.variable(constant));
        for (VariableItem constant : vertex.constants) {
            String text = constants.get(constant.declarators().get(0).name());
            if (text != null && !text.equals(AvelSourcePrinter.variable(constant))) conflicting.add(constant.declarators().get(0).name());
        }
        if (conflicting.isEmpty()) return;
        UnaryOperator<Expr> rename = expression -> AvelSourceSyntax.map(expression, node -> {
            if (node instanceof Call call && call.callee() instanceof Name callee && conflicting.contains(callee.name())) return new Call(new Name(callee.name() + "Vertex"), call.arguments());
            if (node instanceof Name name && conflicting.contains(name.name())) return new Name(name.name() + "Vertex");
            return node;
        });
        List<FunctionItem> functions = new ArrayList<>();
        for (FunctionItem function : vertex.functions) {
            String name = conflicting.contains(function.name()) ? function.name() + "Vertex" : function.name();
            functions.add(new FunctionItem(function.returnType(), name, function.parameters(), (Block) mapStatement(function.body(), rename), function.file(), function.line(), function.note()));
        }
        vertex.functions.clear();
        vertex.functions.addAll(functions);
        List<VariableItem> renamedConstants = new ArrayList<>();
        for (VariableItem constant : vertex.constants) {
            Declarator declarator = constant.declarators().get(0);
            String name = conflicting.contains(declarator.name()) ? declarator.name() + "Vertex" : declarator.name();
            renamedConstants.add(new VariableItem(constant.qualifiers(), constant.layout(), constant.type(), List.of(new Declarator(name, declarator.arraySizes(), declarator.initializer() == null ? null : rename.apply(declarator.initializer()))), constant.file(), constant.line(), constant.note()));
        }
        vertex.constants.clear();
        vertex.constants.addAll(renamedConstants);
        if (vertex.main != null) vertex.main = vertex.main.withBody((Block) mapStatement(vertex.main.body(), rename));
        List<Local> locals = new ArrayList<>();
        for (Local local : vertex.locals) locals.add(local.withInitializer(local.initializer() == null ? null : rename.apply(local.initializer())));
        vertex.locals.clear();
        vertex.locals.addAll(locals);
    }

    /** Adds the module-level items the stage reaches from main, in declaration order. */
    private void collectHelpers(Unit unit, Map<String, Helper> helpers, Set<String> reachable) {
        Map<String, List<Item>> byName = new LinkedHashMap<>();
        List<Item> ordered = new ArrayList<>();
        for (StructItem struct : unit.structs) {
            if (this.context.buffers().values().stream().noneMatch(buffer -> buffer.members().contains(struct.name()))) ordered.add(struct);
        }
        ordered.addAll(unit.constants);
        ordered.addAll(unit.shared);
        ordered.addAll(unit.functions);
        for (Item item : ordered) byName.computeIfAbsent(itemName(item), key -> new ArrayList<>()).add(item);
        Deque<String> pending = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        Set<String> roots = new LinkedHashSet<>();
        if (unit.main != null) collectWords(AvelSourcePrinter.function(unit.main), roots);
        for (Local local : unit.locals) {
            collectWords(AvelSourcePrinter.type(local.type()), roots);
            if (local.initializer() != null) collectWords(AvelSourcePrinter.expression(local.initializer()), roots);
            for (Expr size : local.sizes()) {
                if (size != null) collectWords(AvelSourcePrinter.expression(size), roots);
            }
        }
        for (Type type : unit.outputs.values()) collectWords(AvelSourcePrinter.type(type), roots);
        for (String root : roots) {
            if (byName.containsKey(root) && seen.add(root)) pending.add(root);
        }
        Map<Item, String> texts = new HashMap<>();
        while (!pending.isEmpty()) {
            for (Item item : byName.get(pending.poll())) {
                String text = printedHelper(item);
                texts.put(item, text);
                Set<String> words = new LinkedHashSet<>();
                collectWords(text, words);
                for (String word : words) {
                    if (byName.containsKey(word) && seen.add(word)) pending.add(word);
                }
            }
        }
        for (Item item : ordered) {
            String text = texts.get(item);
            if (text == null) continue;
            Set<String> words = new LinkedHashSet<>();
            collectWords(text, words);
            words.remove(itemName(item));
            String helperKey = key(item);
            helpers.putIfAbsent(helperKey + "\u0000" + text, new Helper(item.file(), item.line(), helperKey, itemName(item), text, words));
        }
        reachable.addAll(seen);
    }

    private static String itemName(Item item) {
        if (item instanceof FunctionItem function) return function.name();
        if (item instanceof VariableItem variable) return variable.declarators().get(0).name();
        if (item instanceof StructItem struct) return struct.name();
        return "";
    }

    private static String printedHelper(Item item) {
        if (item instanceof FunctionItem function) return AvelSourcePrinter.function(function);
        if (item instanceof VariableItem variable) return AvelSourcePrinter.variable(variable);
        return AvelSourcePrinter.struct((StructItem) item);
    }

    /** Collects every identifier of AvelSL text, dotted member names apart. */
    static void collectWords(String text, Set<String> words) {
        scanWords(text, (start, end) -> words.add(text.substring(start, end)));
    }

    /** Renames identifiers of AvelSL text outside comments and member names. */
    static String renameWords(String text, Map<String, String> renames) {
        if (renames.isEmpty()) return text;
        StringBuilder renamed = new StringBuilder(text.length() + 16);
        int[] copied = {0};
        scanWords(text, (start, end) -> {
            String rename = renames.get(text.substring(start, end));
            if (rename == null) return;
            renamed.append(text, copied[0], start).append(rename);
            copied[0] = end;
        });
        return renamed.append(text, copied[0], text.length()).toString();
    }

    private interface WordSink {
        void accept(int start, int end);
    }

    private static void scanWords(String text, WordSink sink) {
        int length = text.length();
        int i = 0;
        while (i < length) {
            char c = text.charAt(i);
            if (c == '/' && i + 1 < length && text.charAt(i + 1) == '/') {
                while (i < length && text.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < length && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*/", i + 2);
                i = end < 0 ? length : end + 2;
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < length && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_')) i++;
                boolean isMember = start > 0 && text.charAt(start - 1) == '.';
                if (!isMember) sink.accept(start, i);
                continue;
            }
            if (Character.isDigit(c)) {
                while (i < length && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '.')) i++;
                continue;
            }
            i++;
        }
    }

    private static final String STAGE_INDENT = AvelSourcePrinter.INDENT + AvelSourcePrinter.INDENT;

    private void printVertex(Unit vertex, Unit fragment, StringBuilder out) {
        Map<String, Type> outputs = new LinkedHashMap<>(vertex.outputs);
        for (String generated : vertex.generated) outputs.putIfAbsent(generated, Type.of(generated.equals("fogFragCoord") ? "float" : "vec4"));
        Set<String> wanted = new LinkedHashSet<>(fragment.inputs.keySet());
        wanted.addAll(fragment.generated);
        for (String name : wanted) {
            if (outputs.containsKey(name)) continue;
            if (name.equals("frontColor")) {
                out.append(STAGE_INDENT).append("out vec4 frontColor = vertex.color;\n");
                continue;
            }
            Type type = fragment.inputs.get(name);
            if (type != null) this.notes.add(AvelIncludePaths.displayName(fragment.file) + ": " + name + " is not written by the vertex shader; it reads 0");
        }
        for (Map.Entry<String, Type> output : outputs.entrySet()) {
            if (!wanted.contains(output.getKey())) {
                out.append(STAGE_INDENT).append(AvelSourcePrinter.type(output.getValue())).append(' ').append(output.getKey()).append(";\n");
                continue;
            }
            String qualifier = INTEGER_TYPES.contains(output.getValue().name()) ? "out flat " : "out ";
            out.append(STAGE_INDENT).append(qualifier).append(AvelSourcePrinter.type(output.getValue())).append(' ').append(output.getKey()).append(";\n");
        }
        this.printLocals(vertex, out, STAGE_INDENT);
        if (vertex.main != null) {
            for (Stmt statement : vertex.main.body().statements()) AvelSourcePrinter.statement(statement, STAGE_INDENT, out);
        }
    }

    private void printLocals(Unit unit, StringBuilder out, String indent) {
        for (Local local : unit.locals) {
            AvelSourcePrinter.comments(local.note().leading(), indent, out);
            out.append(indent).append(AvelSourcePrinter.type(local.type())).append(' ').append(AvelSourcePrinter.declarators(List.of(new Declarator(local.name(), local.sizes(), local.initializer())))).append(";\n");
        }
    }

    /** A fullscreen pass runs no vertex shader of its own: the vertex main runs first, in a block, and fills the interpolants. */
    private void printInlinedVertex(Unit vertex, Unit fragment, StringBuilder out) {
        Map<String, Type> outputs = new LinkedHashMap<>(vertex.outputs);
        for (String generated : vertex.generated) outputs.putIfAbsent(generated, Type.of(generated.equals("fogFragCoord") ? "float" : "vec4"));
        for (Map.Entry<String, Type> output : outputs.entrySet()) out.append(STAGE_INDENT).append(AvelSourcePrinter.type(output.getValue())).append(' ').append(output.getKey()).append(";\n");
        if (vertex.main == null) return;
        List<Stmt> statements = new ArrayList<>();
        boolean usesPosition = false;
        for (Stmt statement : vertex.main.body().statements()) {
            boolean isPositionWrite = statement instanceof ExprStmt expressionStatement && expressionStatement.expression() instanceof Assign assign && "vertexPosition".equals(rootName(assign.target()));
            if (isPositionWrite) continue;
            Set<String> names = new HashSet<>();
            collectNames(statement, names);
            usesPosition |= names.contains("vertexPosition");
            statements.add(statement);
        }
        if (usesPosition) statements.add(0, new Declaration(List.of(), Type.of("vec4"), List.of(new Declarator("vertexPosition", List.of(), FULLSCREEN_VERTEX)), Note.NONE));
        List<Stmt> block = new ArrayList<>();
        for (Local local : vertex.locals) block.add(new Declaration(List.of(), local.type(), List.of(new Declarator(local.name(), local.sizes(), local.initializer())), local.note()));
        block.addAll(statements);
        if (block.isEmpty()) return;
        AvelSourcePrinter.statement(new Block(block, new Note(List.of("// Vertex stage of " + this.input.name() + "."), List.of())), STAGE_INDENT, out);
    }

    private void printFragment(Unit fragment, Unit vertex, StringBuilder out, boolean isInlined) {
        if (vertex == null || this.input.shape() == Shape.SCENE) {
            for (Map.Entry<String, Type> input : fragment.inputs.entrySet()) {
                boolean isWritten = vertex != null && (vertex.outputs.containsKey(input.getKey()) || vertex.generated.contains(input.getKey()));
                if (!isWritten) out.append(STAGE_INDENT).append(AvelSourcePrinter.type(input.getValue())).append(' ').append(input.getKey()).append(" = ").append(AvelSourcePrinter.type(input.getValue())).append("(0);\n");
            }
        } else if (isInlined) {
            for (Map.Entry<String, Type> input : fragment.inputs.entrySet()) {
                if (!vertex.outputs.containsKey(input.getKey())) out.append(STAGE_INDENT).append(AvelSourcePrinter.type(input.getValue())).append(' ').append(input.getKey()).append(" = ").append(AvelSourcePrinter.type(input.getValue())).append("(0);\n");
            }
        }
        this.printLocals(fragment, out, STAGE_INDENT);
        if (fragment.main == null) return;
        Stmt alphaTest = this.alphaTest(fragment);
        List<Stmt> statements = alphaTest == null ? fragment.main.body().statements() : testBeforeReturns(fragment.main.body().statements(), alphaTest);
        for (Stmt statement : statements) AvelSourcePrinter.statement(statement, STAGE_INDENT, out);
        if (alphaTest != null) AvelSourcePrinter.statement(alphaTest, STAGE_INDENT, out);
    }

    /** The discard of the input's alpha test on what output 0 holds, null when the fragment shader never writes output 0. */
    private Stmt alphaTest(Unit fragment) {
        AlphaTest test = this.input.alphaTest();
        if (test == null) return null;
        String target = this.defaultTarget(this.outputTargets(0));
        if (target == null || !fragment.written.contains(target)) return null;
        String alpha = target + ".a";
        String condition;
        if (test.directive() == null) condition = "fragment.alphaTested && !(" + alpha + " > alphaTestRef)";
        else if (test.directive().function() == AvelAlphaTest.Function.NEVER) condition = "true";
        else condition = "!(" + alpha + " " + test.directive().function().operator() + " " + test.directive().reference() + ")";
        return new If(parse(condition), new Jump("discard", null, Note.NONE), null, Note.NONE);
    }

    /** {@code statements} of main with {@code test} ahead of every return, which would skip the test at the end. */
    private static List<Stmt> testBeforeReturns(List<Stmt> statements, Stmt test) {
        List<Stmt> tested = new ArrayList<>();
        for (Stmt statement : statements) tested.add(testBeforeReturns(statement, test));
        return tested;
    }

    private static Stmt testBeforeReturns(Stmt statement, Stmt test) {
        if (statement instanceof Jump jump && jump.keyword().equals("return")) return new Block(List.of(test, jump), Note.NONE);
        if (statement instanceof Block block) return new Block(testBeforeReturns(block.statements(), test), block.note());
        if (statement instanceof If branch) return new If(branch.condition(), testBeforeReturns(branch.then(), test), branch.otherwise() == null ? null : testBeforeReturns(branch.otherwise(), test), statement.note());
        if (statement instanceof For loop) return new For(loop.initializer(), loop.condition(), loop.step(), testBeforeReturns(loop.body(), test), statement.note());
        if (statement instanceof While loop) return new While(loop.condition(), testBeforeReturns(loop.body(), test), statement.note());
        if (statement instanceof DoWhile loop) return new DoWhile(testBeforeReturns(loop.body(), test), loop.condition(), statement.note());
        if (statement instanceof Switch choice) return new Switch(choice.value(), testBeforeReturns(choice.body(), test), statement.note());
        if (!(statement instanceof Choice choice)) return statement;
        List<Arm<Stmt>> arms = new ArrayList<>();
        for (Arm<Stmt> arm : choice.arms()) arms.add(new Arm<>(arm.condition(), testBeforeReturns(arm.body(), test)));
        return new Choice(arms, statement.note());
    }
}
