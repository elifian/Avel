package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphGeometry;
import dev.elifian.avel.common.graph.AvelGraphSize;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.shader.check.AvelShaderExports.Footprint;
import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Attribute;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Dispatch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Option;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.PassKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Requirement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Size;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceChannel;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SurfaceField;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderProblem;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.Declaration;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.TypeRef;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Dimension;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Checks one parsed AvelSL module against the exports of its imports and lowers it to the typed IR. Top-level names are
 * resolved on demand, so declarations may come in any order; every error is reported with its line and checking goes on.
 */
public final class AvelShaderChecker {
    /** An import as the checker sees it; {@code alias} is null for an import whose names come in unqualified. */
    public record Imported(AvelShaderExports exports, String alias) {
    }

    public record Result(AvelShaderModule module, AvelShaderExports exports, List<AvelShaderProblem> problems) {
    }

    sealed interface Symbol permits TypeSymbol, InterfaceSymbol, ConstantSymbol, OptionSymbol, DimensionSymbol, MaterialSymbol, ResourceSymbol, MemberSymbol, FunctionSymbol, AliasSymbol {
    }

    record TypeSymbol(Struct type) implements Symbol {
    }

    record InterfaceSymbol(Interface declaration) implements Symbol {
    }

    /** {@code value} is the folded value, null when the initializer is not a constant expression. */
    record ConstantSymbol(SymbolId id, AvelShaderType type, Expression value) implements Symbol {
    }

    record OptionSymbol(Option option) implements Symbol {
    }

    record DimensionSymbol(AvelShaderIr.Dimension dimension) implements Symbol {
    }

    record MaterialSymbol(AvelShaderIr.Material material) implements Symbol {
    }

    record ResourceSymbol(Resource resource) implements Symbol {
    }

    record MemberSymbol(Resource buffer, AvelShaderType.Field field) implements Symbol {
    }

    /** Overloads of one name; functions of this module carry a null footprint until their bodies are checked. */
    record FunctionSymbol(List<AvelShaderExports.Function> overloads) implements Symbol {
    }

    record AliasSymbol(String module, Map<String, Symbol> names) implements Symbol {
    }

    private static final Set<String> STAGE_KEYS = Set.of("vertex", "tessControl", "tessEvaluation", "geometry", "fragment", "compute");
    private static final List<String> STAGE_ORDER = List.of("vertex", "tessControl", "tessEvaluation", "geometry", "fragment", "compute");
    private static final String SHADOW_VIEW = "shadow";
    private static final Set<String> VIEWS = Set.of(AvelShaderIr.Pass.MAIN_VIEW, SHADOW_VIEW);
    private static final Map<String, AvelGraphGeometry> GEOMETRY = byLowercaseName(AvelGraphGeometry.values());
    private static final Map<String, AvelGraphDepthTest.Compare> COMPARES = byLowercaseName(AvelGraphDepthTest.Compare.values());
    private static final Map<String, Set<PassKind>> PASS_ATTRIBUTES = Map.of("when", EnumSet.allOf(PassKind.class), "draws", EnumSet.of(PassKind.SCENE), "view", EnumSet.of(PassKind.SCENE), "depth", EnumSet.of(PassKind.SCENE), "blend", EnumSet.of(PassKind.SCENE, PassKind.FULLSCREEN), "mipmaps", EnumSet.allOf(PassKind.class), "groups", EnumSet.of(PassKind.COMPUTE), "scale", EnumSet.of(PassKind.FULLSCREEN, PassKind.COMPUTE), "once", EnumSet.of(PassKind.COMPUTE));
    private static final Set<String> TARGET_FLAGS = Set.of("keep", "clear", "shadow", "mipmaps", "output", "surface");
    private static final String SURFACE_FIELDS = "color, gamma_color, albedo, normal, lightmap, material, emission and specular";
    private static final List<String> COUNT_WORDS = List.of("no", "one", "two", "three");
    private static final Set<String> OPTION_ATTRIBUTES = Set.of("values", "range", "slider", "role");
    /* The keys of AvelOptionRole, which shader code cannot import: its API package depends on the platform. */
    private static final List<String> ROLES = List.of("shadows", "shadow_resolution", "shadow_distance", "sun_path_rotation", "ambient_occlusion", "volumetric_light", "bloom", "depth_of_field", "motion_blur", "reflections", "clouds", "anti_aliasing");
    private static final int MAXIMUM_RANGE_VALUES = 1000;

    private final AvelShaderSyntax.File file;
    private final String module;
    private final String hash;
    private final List<AvelShaderProblem> problems = new ArrayList<>();
    private final Map<String, Declaration> declared = new LinkedHashMap<>();
    private final Map<String, AvelShaderSyntax.Buffer> memberOwners = new HashMap<>();
    private final Map<String, List<AvelShaderSyntax.Function>> functionsByName = new LinkedHashMap<>();
    private final Map<String, Symbol> resolved = new HashMap<>();
    private final Set<String> resolving = new HashSet<>();
    private final Map<String, List<Symbol>> imported = new HashMap<>();
    private final Map<String, AliasSymbol> aliases = new HashMap<>();
    private final Map<String, AvelShaderExports> exportsByModule = new HashMap<>();
    private final List<String> importPaths = new ArrayList<>();

    private final List<Struct> structs = new ArrayList<>();
    private final Set<String> privateNames = new HashSet<>();
    private final List<Interface> interfaces = new ArrayList<>();
    private final List<AvelShaderIr.Constant> constants = new ArrayList<>();
    private final List<AvelShaderExports.Constant> exportedConstants = new ArrayList<>();
    private final List<Option> options = new ArrayList<>();
    private final List<AvelShaderIr.Dimension> dimensions = new ArrayList<>();
    private final List<AvelShaderIr.Material> materials = new ArrayList<>();
    private final List<Resource> resources = new ArrayList<>();
    private final Map<SymbolId, Resource> resourcesById = new HashMap<>();
    private final Map<String, Interface> interfacesByName = new HashMap<>();
    private final Map<String, Struct> structsByName = new HashMap<>();
    private final Map<String, AvelShaderSyntax.Function> methodSyntax = new HashMap<>();
    private final Map<String, List<AvelShaderExports.Function>> methods = new HashMap<>();
    private final List<AvelShaderExports.Function> signatures = new ArrayList<>();
    private final Map<String, AvelShaderSyntax.Function> signatureSyntax = new HashMap<>();
    private final Map<String, AvelShaderBodyChecker> bodies = new HashMap<>();
    private final Map<String, Footprint> footprints = new HashMap<>();
    private final List<AvelShaderIr.Function> functions = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final List<AvelShaderIr.Pass> passes = new ArrayList<>();
    private final List<AvelShaderIr.Layer> layers = new ArrayList<>();
    private final List<AvelShaderIr.CoreShader> shaders = new ArrayList<>();
    private final List<Attribute> settings = new ArrayList<>();
    private final AvelShaderMenuChecker menu = new AvelShaderMenuChecker(this);

    private AvelShaderChecker(AvelShaderSyntax.File file, String hash) {
        this.file = file;
        this.module = file.path();
        this.hash = hash;
    }

    /**
     * Checks {@code file}; {@code imports} are the implicit imports followed by the file's own, in source order, and
     * {@code hash} is the module hash the caller computed from the source and the export hashes of the imports.
     */
    public static Result check(AvelShaderSyntax.File file, String hash, List<Imported> imports) {
        AvelShaderChecker checker = new AvelShaderChecker(file, hash);
        checker.run(imports);
        return checker.result();
    }

    private void run(List<Imported> imports) {
        for (Imported entry : imports) this.addImport(entry);
        for (Declaration declaration : this.file.declarations()) this.register(declaration);
        for (String name : new ArrayList<>(this.declared.keySet())) this.own(name);
        for (String name : new ArrayList<>(this.functionsByName.keySet())) this.own(name);
        for (Struct struct : new ArrayList<>(this.structs)) this.checkConformance(struct);
        this.checkBodies();
        this.computeFootprints();
        for (Declaration declaration : this.file.declarations()) this.block(declaration);
    }

    private Result result() {
        List<AvelShaderExports.Function> exportedFunctions = new ArrayList<>();
        for (AvelShaderExports.Function signature : this.signatures) {
            String owner = owner(signature.id().name());
            boolean isPrivate = this.privateNames.contains(owner == null ? plainName(signature.id().name()) : owner);
            if (!isPrivate) exportedFunctions.add(this.completed(signature));
        }
        List<Struct> exportedStructs = new ArrayList<>();
        for (Struct struct : this.structs) {
            if (!this.privateNames.contains(struct.name())) exportedStructs.add(struct);
        }
        List<Interface> exportedInterfaces = new ArrayList<>();
        for (Interface declared : this.interfaces) {
            if (!this.privateNames.contains(declared.id().name())) exportedInterfaces.add(declared);
        }
        List<AvelShaderExports.Constant> exportedConstants = new ArrayList<>();
        for (AvelShaderExports.Constant constant : this.exportedConstants) {
            if (!this.privateNames.contains(constant.id().name())) exportedConstants.add(constant);
        }
        AvelShaderExports exports = AvelShaderExports.of(this.module, exportedStructs, exportedInterfaces, exportedConstants, this.options, this.dimensions, this.materials, this.resources, exportedFunctions);
        AvelShaderModule result = new AvelShaderModule(this.module, this.hash, List.copyOf(this.importPaths), List.copyOf(this.structs), List.copyOf(this.interfaces), List.copyOf(this.constants), List.copyOf(this.options), List.copyOf(this.dimensions), List.copyOf(this.materials), List.copyOf(this.resources), List.copyOf(this.functions), List.copyOf(this.entries), List.copyOf(this.passes), List.copyOf(this.layers), List.copyOf(this.shaders), List.copyOf(this.settings), this.menu.menu());
        List<AvelShaderProblem> sorted = new ArrayList<>(this.problems);
        sorted.sort(Comparator.comparing((AvelShaderProblem problem) -> problem.location().file()).thenComparingInt(problem -> problem.location().line()));
        return new Result(result, exports, List.copyOf(sorted));
    }

    private static <E extends Enum<E>> Map<String, E> byLowercaseName(E[] values) {
        Map<String, E> names = new LinkedHashMap<>();
        for (E value : values) names.put(value.name().toLowerCase(Locale.ROOT), value);
        return Collections.unmodifiableMap(names);
    }

    private static String owner(String functionName) {
        String name = plainName(functionName);
        int dot = name.indexOf('.');
        return dot < 0 ? null : name.substring(0, dot);
    }

    /**
     * The id of a function, method or interface requirement: {@code name(type,type)} with {@code this} left out, structs by
     * qualified name and type parameters as {@code #index}, so every overload and generic has its own id.
     */
    static SymbolId functionId(String module, String name, List<AvelShaderType.Parameter> typeParameters, List<AvelShaderType> parameterTypes) {
        List<String> names = new ArrayList<>();
        for (AvelShaderType type : parameterTypes) names.add(signatureName(type, typeParameters));
        return new SymbolId(module, name + "(" + String.join(",", names) + ")");
    }

    private static String signatureName(AvelShaderType type, List<AvelShaderType.Parameter> typeParameters) {
        if (type instanceof AvelShaderType.Parameter parameter) return "#" + typeParameters.indexOf(parameter);
        if (type instanceof AvelShaderType.Array array) return signatureName(array.element(), typeParameters) + "[" + (array.isOptionSized() ? array.lengthOf() : array.length() == 0 ? "" : array.length()) + "]";
        return type.toString();
    }

    /** The name of a function id without its signature: {@code mix} or {@code Light.shade}. */
    static String plainName(String functionName) {
        int open = functionName.indexOf('(');
        return open < 0 ? functionName : functionName.substring(0, open);
    }

    // Imports and name lookup.

    private void addImport(Imported entry) {
        AvelShaderExports exports = entry.exports();
        this.exportsByModule.put(exports.module(), exports);
        this.importPaths.add(exports.module());
        Map<String, Symbol> names = symbolsOf(exports);
        if (entry.alias() != null) {
            this.aliases.put(entry.alias(), new AliasSymbol(exports.module(), names));
            return;
        }
        for (Map.Entry<String, Symbol> name : names.entrySet()) this.imported.computeIfAbsent(name.getKey(), key -> new ArrayList<>()).add(name.getValue());
    }

    private static Map<String, Symbol> symbolsOf(AvelShaderExports exports) {
        Map<String, Symbol> names = new LinkedHashMap<>();
        for (Struct struct : exports.structs()) names.put(struct.name(), new TypeSymbol(struct));
        for (Interface declared : exports.interfaces()) names.put(declared.id().name(), new InterfaceSymbol(declared));
        for (AvelShaderExports.Constant constant : exports.constants()) names.put(constant.id().name(), new ConstantSymbol(constant.id(), constant.type(), constant.value()));
        for (Option option : exports.options()) names.put(option.id().name(), new OptionSymbol(option));
        for (AvelShaderIr.Dimension dimension : exports.dimensions()) names.put(dimension.id().name(), new DimensionSymbol(dimension));
        for (AvelShaderIr.Material material : exports.materials()) names.put(material.id().name(), new MaterialSymbol(material));
        for (Resource resource : exports.resources()) {
            names.put(resource.id().name(), new ResourceSymbol(resource));
            if (resource.kind() != ResourceKind.STORAGE_BUFFER && resource.kind() != ResourceKind.UNIFORM_BLOCK) continue;
            for (AvelShaderType.Field field : ((Struct) resource.type()).fields()) names.put(field.name(), new MemberSymbol(resource, field));
        }
        Map<String, List<AvelShaderExports.Function>> overloads = new LinkedHashMap<>();
        for (AvelShaderExports.Function function : exports.functions()) {
            if (owner(function.id().name()) == null) overloads.computeIfAbsent(plainName(function.id().name()), key -> new ArrayList<>()).add(function);
        }
        for (Map.Entry<String, List<AvelShaderExports.Function>> entry : overloads.entrySet()) names.put(entry.getKey(), new FunctionSymbol(List.copyOf(entry.getValue())));
        return names;
    }

    String module() {
        return this.module;
    }

    /** Resolves a top-level name: this module first, then the unqualified imports, then import aliases; null when unknown. */
    Symbol lookup(String name, AvelShaderLocation location) {
        Symbol own = this.own(name);
        List<Symbol> found = this.imported.get(name);
        if (own instanceof FunctionSymbol function && found != null) return this.mergeFunctions(function, found);
        if (own != null) return own;
        if (found == null) return this.aliases.get(name);
        if (found.size() == 1) return found.get(0);
        if (found.get(0) instanceof FunctionSymbol function) return this.mergeFunctions(function, found.subList(1, found.size()));
        Set<Symbol> distinct = new LinkedHashSet<>(found);
        if (distinct.size() > 1) this.problem(location, "'" + name + "' is exported by several imported modules; import one of them with as and qualify the name");
        return found.get(0);
    }

    private FunctionSymbol mergeFunctions(FunctionSymbol first, List<Symbol> others) {
        List<AvelShaderExports.Function> overloads = new ArrayList<>(first.overloads());
        for (Symbol other : others) {
            if (other instanceof FunctionSymbol function) overloads.addAll(function.overloads());
        }
        return new FunctionSymbol(overloads);
    }

    /** Returns the overloads of method {@code name} of {@code struct}, empty when it has none. */
    List<AvelShaderExports.Function> methods(Struct struct, String name) {
        String id = struct.name() + "." + name;
        if (struct.module().equals(this.module)) {
            this.own(struct.name());
            return this.methods.getOrDefault(id, List.of());
        }
        AvelShaderExports exports = this.exportsByModule.get(struct.module());
        List<AvelShaderExports.Function> found = new ArrayList<>();
        if (exports == null) return found;
        for (AvelShaderExports.Function function : exports.functions()) {
            if (plainName(function.id().name()).equals(id)) found.add(function);
        }
        return found;
    }

    /** Returns the interface of qualified name {@code module:Name}. */
    Interface interfaceOf(String qualifiedName) {
        int colon = qualifiedName.lastIndexOf(':');
        String owner = qualifiedName.substring(0, colon);
        String name = qualifiedName.substring(colon + 1);
        if (owner.equals(this.module)) return this.own(name) instanceof InterfaceSymbol symbol ? symbol.declaration() : null;
        AvelShaderExports exports = this.exportsByModule.get(owner);
        if (exports == null) return null;
        for (Interface declared : exports.interfaces()) {
            if (declared.id().name().equals(name)) return declared;
        }
        return null;
    }

    Resource resource(SymbolId id) {
        if (id.module().equals(this.module)) return this.resourcesById.get(id);
        AvelShaderExports exports = this.exportsByModule.get(id.module());
        if (exports == null) return null;
        for (Resource resource : exports.resources()) {
            if (resource.id().equals(id)) return resource;
        }
        return null;
    }

    Map<String, Option> visibleOptions() {
        Map<String, Option> visible = new LinkedHashMap<>();
        for (List<Symbol> symbols : this.imported.values()) {
            for (Symbol symbol : symbols) {
                if (symbol instanceof OptionSymbol option) visible.put(option.option().id().name(), option.option());
            }
        }
        for (Option option : this.options) visible.put(option.id().name(), option);
        return visible;
    }

    /** Returns the folded value of a constant, null when it has none. */
    Expression constantValue(SymbolId id) {
        if (id.module().equals(this.module)) return this.own(id.name()) instanceof ConstantSymbol constant ? constant.value() : null;
        AvelShaderExports exports = this.exportsByModule.get(id.module());
        if (exports == null) return null;
        for (AvelShaderExports.Constant constant : exports.constants()) {
            if (constant.id().equals(id)) return constant.value();
        }
        return null;
    }

    static String key(AvelShaderExports.Function signature) {
        List<AvelShaderType> types = new ArrayList<>();
        for (Local parameter : signature.parameters()) types.add(parameter.type());
        return signature.id() + types.toString();
    }

    /** Returns the footprint of a function; functions of this module have one once their bodies are checked. */
    Footprint footprint(AvelShaderExports.Function signature) {
        if (signature.footprint() != null) return signature.footprint();
        return this.footprints.getOrDefault(key(signature), Footprint.EMPTY);
    }

    private AvelShaderExports.Function completed(AvelShaderExports.Function signature) {
        return new AvelShaderExports.Function(signature.id(), signature.typeParameters(), signature.parameters(), signature.returnType(), this.footprint(signature));
    }

    void problem(AvelShaderLocation location, String message) {
        this.problems.add(new AvelShaderProblem(location, message));
    }

    // Declarations.

    private void register(Declaration declaration) {
        if (declaration instanceof AvelShaderSyntax.Import || declaration instanceof AvelShaderSyntax.Settings || declaration instanceof AvelShaderSyntax.Variable) return;
        if (declaration instanceof AvelShaderSyntax.Profile || declaration instanceof AvelShaderSyntax.Screen || declaration instanceof AvelShaderSyntax.Text) return;
        if (declaration instanceof AvelShaderSyntax.Pass || declaration instanceof AvelShaderSyntax.Layer || declaration instanceof AvelShaderSyntax.Shader) return;
        if (declaration instanceof AvelShaderSyntax.Function function) {
            if (AvelShaderBuiltins.exists(function.name()) || AvelShaderTypes.named(function.name()) != null) {
                this.problem(function.location(), "function " + function.name() + " has the name of a built-in; rename it");
                return;
            }
            if (this.declared.containsKey(function.name())) {
                this.problem(function.location(), "'" + function.name() + "' is already declared in this module");
                return;
            }
            this.functionsByName.computeIfAbsent(function.name(), key -> new ArrayList<>()).add(function);
            if (function.isPrivate()) this.privateNames.add(function.name());
            return;
        }
        String name = declaredName(declaration);
        if (this.declared.containsKey(name) || this.functionsByName.containsKey(name) || this.memberOwners.containsKey(name)) {
            this.problem(declaration.location(), "'" + name + "' is already declared in this module");
            return;
        }
        if (AvelShaderTypes.named(name) != null || name.startsWith("gl_")) {
            this.problem(declaration.location(), "'" + name + "' is a reserved name");
            return;
        }
        List<Symbol> imported = this.imported.get(name);
        if (imported != null) {
            this.problem(declaration.location(), "'" + name + "' is already imported from " + moduleOf(imported.get(0)) + "; a second declaration would be a different object, so rename it or use the imported one");
        }
        this.declared.put(name, declaration);
        if (declaration instanceof AvelShaderSyntax.Struct struct && struct.isPrivate()) this.privateNames.add(name);
        if (declaration instanceof AvelShaderSyntax.Interface declaredInterface && declaredInterface.isPrivate()) this.privateNames.add(name);
        if (declaration instanceof AvelShaderSyntax.Constant constant && constant.isPrivate()) this.privateNames.add(name);
        if (declaration instanceof AvelShaderSyntax.Buffer buffer) {
            for (AvelShaderSyntax.Field member : buffer.members()) {
                if (this.declared.containsKey(member.name()) || this.memberOwners.containsKey(member.name())) {
                    this.problem(member.location(), "'" + member.name() + "' is already declared in this module");
                    continue;
                }
                this.memberOwners.put(member.name(), buffer);
            }
        }
    }

    private static String moduleOf(Symbol symbol) {
        if (symbol instanceof TypeSymbol type) return type.type().module();
        if (symbol instanceof InterfaceSymbol declared) return declared.declaration().id().module();
        if (symbol instanceof ConstantSymbol constant) return constant.id().module();
        if (symbol instanceof OptionSymbol option) return option.option().id().module();
        if (symbol instanceof DimensionSymbol dimension) return dimension.dimension().id().module();
        if (symbol instanceof MaterialSymbol material) return material.material().id().module();
        if (symbol instanceof ResourceSymbol resource) return resource.resource().id().module();
        if (symbol instanceof MemberSymbol member) return member.buffer().id().module();
        if (symbol instanceof FunctionSymbol function) return function.overloads().get(0).id().module();
        return ((AliasSymbol) symbol).module();
    }

    private static String declaredName(Declaration declaration) {
        if (declaration instanceof AvelShaderSyntax.Struct struct) return struct.name();
        if (declaration instanceof AvelShaderSyntax.Interface declared) return declared.name();
        if (declaration instanceof AvelShaderSyntax.Constant constant) return constant.name();
        if (declaration instanceof AvelShaderSyntax.Option option) return option.name();
        if (declaration instanceof AvelShaderSyntax.Dimension dimension) return dimension.name();
        if (declaration instanceof AvelShaderSyntax.Materials materials) return materials.name();
        if (declaration instanceof AvelShaderSyntax.Target target) return target.name();
        if (declaration instanceof AvelShaderSyntax.Image image) return image.name();
        if (declaration instanceof AvelShaderSyntax.Texture texture) return texture.name();
        if (declaration instanceof AvelShaderSyntax.Uniform uniform) return uniform.name();
        if (declaration instanceof AvelShaderSyntax.Shared shared) return shared.name();
        return ((AvelShaderSyntax.Buffer) declaration).name();
    }

    /* Resolves a name of this module on first use; a name that needs itself to resolve is reported once and stays unknown. */
    private Symbol own(String name) {
        Symbol symbol = this.resolved.get(name);
        if (symbol != null || this.resolved.containsKey(name)) return symbol;
        Declaration declaration = this.declared.get(name);
        List<AvelShaderSyntax.Function> overloads = this.functionsByName.get(name);
        AvelShaderSyntax.Buffer owner = this.memberOwners.get(name);
        if (declaration == null && overloads == null && owner == null) return null;
        if (!this.resolving.add(name)) {
            AvelShaderLocation location = declaration != null ? declaration.location() : owner != null ? owner.location() : overloads.get(0).location();
            this.problem(location, "'" + name + "' depends on itself");
            this.resolved.put(name, null);
            return null;
        }
        if (owner != null) {
            symbol = this.memberOf(owner, name);
        } else if (overloads != null) {
            symbol = this.functionSymbol(overloads);
        } else {
            symbol = this.resolve(declaration);
        }
        this.resolving.remove(name);
        this.resolved.put(name, symbol);
        return symbol;
    }

    private Symbol memberOf(AvelShaderSyntax.Buffer owner, String name) {
        if (!(this.own(owner.name()) instanceof ResourceSymbol buffer)) return null;
        AvelShaderType.Field field = ((Struct) buffer.resource().type()).field(name);
        return field == null ? null : new MemberSymbol(buffer.resource(), field);
    }

    private Symbol resolve(Declaration declaration) {
        if (declaration instanceof AvelShaderSyntax.Struct struct) return this.struct(struct);
        if (declaration instanceof AvelShaderSyntax.Interface declared) return this.interfaceDeclaration(declared);
        if (declaration instanceof AvelShaderSyntax.Constant constant) return this.constant(constant);
        if (declaration instanceof AvelShaderSyntax.Option option) return this.option(option);
        if (declaration instanceof AvelShaderSyntax.Dimension dimension) return this.dimension(dimension);
        if (declaration instanceof AvelShaderSyntax.Materials materials) return this.material(materials);
        return this.resource(declaration);
    }

    private TypeSymbol struct(AvelShaderSyntax.Struct syntax) {
        List<AvelShaderType.Field> fields = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (AvelShaderSyntax.Field field : syntax.fields()) {
            if (!names.add(field.name())) this.problem(field.location(), "struct " + syntax.name() + " already has a field " + field.name());
            AvelShaderType type = this.type(field.type(), Map.of(), false);
            if (type == null) continue;
            if (!AvelShaderTypes.isStorable(type)) this.problem(field.location(), "field " + field.name() + " cannot hold " + type);
            fields.add(new AvelShaderType.Field(field.name(), type));
        }
        List<String> implemented = new ArrayList<>();
        for (String written : syntax.interfaces()) {
            String qualified = this.interfaceName(written, syntax.location());
            if (qualified != null) implemented.add(qualified);
        }
        Struct struct = new Struct(this.module, syntax.name(), List.copyOf(fields), List.copyOf(implemented));
        this.structs.add(struct);
        this.structsByName.put(syntax.name(), struct);
        TypeSymbol symbol = new TypeSymbol(struct);
        this.resolved.put(syntax.name(), symbol);
        for (AvelShaderSyntax.Function method : syntax.methods()) {
            if (!names.add(method.name()) && this.methods.get(syntax.name() + "." + method.name()) == null) {
                this.problem(method.location(), "struct " + syntax.name() + " already has a field " + method.name());
                continue;
            }
            AvelShaderExports.Function signature = this.signature(method, struct);
            if (signature == null) continue;
            this.methods.computeIfAbsent(syntax.name() + "." + method.name(), key -> new ArrayList<>()).add(signature);
            this.methodSyntax.put(key(signature), method);
        }
        return symbol;
    }

    private InterfaceSymbol interfaceDeclaration(AvelShaderSyntax.Interface syntax) {
        List<Requirement> requirements = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (AvelShaderSyntax.Function method : syntax.methods()) {
            if (!names.add(method.name())) {
                this.problem(method.location(), "interface " + syntax.name() + " already requires " + method.name() + "; interface methods cannot be overloaded");
                continue;
            }
            List<AvelShaderType> parameters = new ArrayList<>();
            boolean isValid = true;
            for (AvelShaderSyntax.Parameter parameter : method.parameters()) {
                AvelShaderType type = this.type(parameter.type(), Map.of(), false);
                if (type == null) isValid = false;
                if (!parameter.qualifier().isEmpty() && !parameter.qualifier().equals("in")) {
                    this.problem(parameter.location(), "interface method parameters cannot be " + parameter.qualifier());
                    isValid = false;
                }
                parameters.add(type);
            }
            AvelShaderType returnType = this.type(method.returnType(), Map.of(), false);
            if (isValid && returnType != null) requirements.add(new Requirement(method.name(), List.copyOf(parameters), returnType));
        }
        Interface declared = new Interface(new SymbolId(this.module, syntax.name()), List.copyOf(requirements), syntax.location());
        this.interfaces.add(declared);
        this.interfacesByName.put(syntax.name(), declared);
        return new InterfaceSymbol(declared);
    }

    private ConstantSymbol constant(AvelShaderSyntax.Constant syntax) {
        SymbolId id = new SymbolId(this.module, syntax.name());
        AvelShaderType type = this.type(syntax.type(), Map.of(), true);
        AvelShaderBodyChecker body = AvelShaderBodyChecker.constant(this);
        Expression value = body.constantInitializer(syntax.value(), type);
        if (value == null || type == null) return null;
        AvelShaderType declaredType = value.type();
        Expression folded = AvelShaderConstants.fold(value, body.lookup());
        this.constants.add(new AvelShaderIr.Constant(id, declaredType, value, syntax.location()));
        this.exportedConstants.add(new AvelShaderExports.Constant(id, declaredType, folded, value));
        return new ConstantSymbol(id, declaredType, folded);
    }

    private OptionSymbol option(AvelShaderSyntax.Option syntax) {
        AvelShaderType type = this.type(syntax.type(), Map.of(), false);
        if (type == null) return null;
        if (!(type instanceof Numeric numeric) || !numeric.isScalar()) {
            this.problem(syntax.location(), "option " + syntax.name() + " must be a bool, int, uint or float");
            return null;
        }
        AvelShaderBodyChecker body = AvelShaderBodyChecker.constant(this);
        Expression value = body.constantInitializer(syntax.value(), type);
        Expression folded = value == null ? null : AvelShaderConstants.fold(value, body.lookup());
        if (value != null && !(folded instanceof Literal)) this.problem(syntax.value().location(), "the default of option " + syntax.name() + " must be a literal value");
        if (!(folded instanceof Literal defaultValue)) return null;
        String name = syntax.name();
        List<Literal> values = new ArrayList<>();
        boolean isSlider = false;
        String role = null;
        Set<String> seen = new HashSet<>();
        for (AvelShaderSyntax.Attribute attribute : syntax.attributes()) {
            if (!OPTION_ATTRIBUTES.contains(attribute.name())) {
                this.problem(attribute.location(), "unknown option attribute " + attribute.name() + "; options take values, range, slider and role");
                continue;
            }
            if (!seen.add(attribute.name())) {
                this.problem(attribute.location(), "option " + name + " already has " + attribute.name() + "(...)");
                continue;
            }
            switch (attribute.name()) {
                case "values" -> this.values(attribute, numeric, values);
                case "range" -> this.range(attribute, numeric, values);
                case "slider" -> {
                    if (!attribute.arguments().isEmpty()) this.problem(attribute.location(), "slider takes no arguments");
                    isSlider = true;
                }
                case "role" -> {
                    if (attribute.arguments().size() == 1 && ROLES.contains(attribute.arguments().get(0))) role = attribute.arguments().get(0);
                    else this.problem(attribute.location(), "role takes one of " + String.join(", ", ROLES));
                }
                default -> throw new IllegalStateException(attribute.name());
            }
        }
        boolean hasValues = seen.contains("values") || seen.contains("range");
        if (numeric.scalar() == Scalar.BOOL) {
            if (hasValues) this.problem(syntax.location(), "bool option " + name + " is on or off and takes no values(...) or range(...)");
            if (isSlider) this.problem(syntax.location(), "bool option " + name + " is a toggle and takes no slider");
            values.clear();
        } else if (seen.contains("values") && seen.contains("range")) {
            this.problem(syntax.location(), "option " + name + " takes values(...) or range(...), not both");
        } else if (!hasValues) {
            this.problem(syntax.location(), "option " + name + " needs values(...) or range(minimum, maximum, step)");
        }
        Option option = new Option(new SymbolId(this.module, name), type, defaultValue, List.copyOf(values), syntax.isLive(), isSlider, role, syntax.location());
        if (!values.isEmpty() && !AvelShaderMenuChecker.isValue(option, defaultValue)) this.problem(syntax.value().location(), "the default " + defaultValue.spelling() + " of option " + name + " is not one of its values");
        this.options.add(option);
        return new OptionSymbol(option);
    }

    private void values(AvelShaderSyntax.Attribute attribute, Numeric type, List<Literal> values) {
        if (attribute.arguments().isEmpty()) this.problem(attribute.location(), "values needs at least one value");
        Set<Double> seen = new HashSet<>();
        for (String text : attribute.arguments()) {
            Literal literal = this.literal(text, type, attribute.location());
            if (literal == null) continue;
            if (seen.add(literal.value())) values.add(literal);
            else this.problem(attribute.location(), "values lists " + text + " twice");
        }
    }

    Literal literal(String text, Numeric type, AvelShaderLocation location) {
        if (type.scalar() == Scalar.BOOL) {
            if (text.equals("true") || text.equals("false")) return new Literal(type, text.equals("true") ? 1 : 0, location);
            this.problem(location, "'" + text + "' is not a bool");
            return null;
        }
        try {
            double value = Double.parseDouble(text);
            boolean isWhole = value == Math.rint(value);
            if (type.scalar() != Scalar.FLOAT && !isWhole) {
                this.problem(location, "'" + text + "' is not a whole number");
                return null;
            }
            return new Literal(type, AvelShaderConstants.normalize(type.scalar(), value), location);
        } catch (NumberFormatException exception) {
            this.problem(location, "'" + text + "' is not a number");
            return null;
        }
    }

    private void range(AvelShaderSyntax.Attribute attribute, Numeric type, List<Literal> values) {
        if (attribute.arguments().size() != 3) {
            this.problem(attribute.location(), "range needs a minimum, a maximum and a step");
            return;
        }
        try {
            BigDecimal minimum = new BigDecimal(attribute.arguments().get(0));
            BigDecimal maximum = new BigDecimal(attribute.arguments().get(1));
            BigDecimal step = new BigDecimal(attribute.arguments().get(2));
            if (step.signum() <= 0 || maximum.compareTo(minimum) < 0) {
                this.problem(attribute.location(), "range needs a positive step and a maximum not below the minimum");
                return;
            }
            int count = maximum.subtract(minimum).divideToIntegralValue(step).intValueExact() + 1;
            if (count > MAXIMUM_RANGE_VALUES) {
                this.problem(attribute.location(), "range gives " + count + " values; a menu takes at most " + MAXIMUM_RANGE_VALUES);
                return;
            }
            if (type.scalar() != Scalar.FLOAT && (minimum.stripTrailingZeros().scale() > 0 || step.stripTrailingZeros().scale() > 0)) {
                this.problem(attribute.location(), "range of a whole-number option needs whole numbers");
                return;
            }
            for (BigDecimal value = minimum; value.compareTo(maximum) <= 0; value = value.add(step)) {
                values.add(new Literal(type, AvelShaderConstants.normalize(type.scalar(), value.doubleValue()), attribute.location()));
            }
        } catch (NumberFormatException exception) {
            this.problem(attribute.location(), "range arguments must be numbers");
        }
    }

    private DimensionSymbol dimension(AvelShaderSyntax.Dimension syntax) {
        for (String id : syntax.ids()) {
            if (!id.equals("*") && !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) this.problem(syntax.location(), "dimension id " + id + " is not a namespaced id like minecraft:the_nether, or * for every other dimension");
        }
        AvelShaderIr.Dimension dimension = new AvelShaderIr.Dimension(new SymbolId(this.module, syntax.name()), List.copyOf(syntax.ids()), syntax.location());
        this.dimensions.add(dimension);
        return new DimensionSymbol(dimension);
    }

    private MaterialSymbol material(AvelShaderSyntax.Materials syntax) {
        AvelShaderIr.MaterialKind kind = AvelShaderMaterials.kind(syntax.keyword());
        for (String id : syntax.ids()) {
            String problem = AvelShaderMaterials.problem(kind, id);
            if (problem != null) this.problem(syntax.location(), problem);
        }
        Integer number = syntax.number() == null ? null : AvelShaderMaterials.number(syntax.number());
        if (syntax.number() != null && number == null) this.problem(syntax.location(), syntax.keyword() + " " + syntax.name() + " = " + syntax.number() + ": the number is too large for an int");
        AvelShaderIr.Material material = new AvelShaderIr.Material(new SymbolId(this.module, syntax.name()), kind, List.copyOf(syntax.ids()), number, syntax.location());
        this.materials.add(material);
        return new MaterialSymbol(material);
    }

    private ResourceSymbol resource(Declaration declaration) {
        Resource resource = this.resourceOf(declaration);
        if (resource == null) return null;
        this.resources.add(resource);
        this.resourcesById.put(resource.id(), resource);
        return new ResourceSymbol(resource);
    }

    private Resource resourceOf(Declaration declaration) {
        if (declaration instanceof AvelShaderSyntax.Target target) return this.target(target);
        if (declaration instanceof AvelShaderSyntax.Image image) return this.image(image);
        if (declaration instanceof AvelShaderSyntax.Texture texture) return this.texture(texture);
        if (declaration instanceof AvelShaderSyntax.Uniform uniform) return this.uniform(uniform);
        if (declaration instanceof AvelShaderSyntax.Shared shared) return this.shared(shared);
        return this.buffer((AvelShaderSyntax.Buffer) declaration);
    }

    /* A target's sizes are scale(...) or size(...) attributes, each optionally followed by the when(...) that picks it. */
    private Resource target(AvelShaderSyntax.Target target) {
        if (!this.isFormat(target.format(), target.location())) return null;
        String name = target.name();
        List<Size> sizes = new ArrayList<>();
        boolean hasUnconditional = false;
        AvelGraphClear clear = AvelGraphClear.TRANSPARENT;
        Set<String> written = new HashSet<>();
        List<SurfaceChannel> surface = List.of();
        List<AvelShaderSyntax.Attribute> attributes = target.attributes();
        for (int i = 0; i < attributes.size(); i++) {
            AvelShaderSyntax.Attribute attribute = attributes.get(i);
            String attributeName = attribute.name();
            if (attributeName.equals("scale") || attributeName.equals("size")) {
                if (hasUnconditional) this.problem(attribute.location(), attributeName + "(...) after a size without when(...) is never used");
                boolean isConditional = i + 1 < attributes.size() && attributes.get(i + 1).name().equals("when");
                Expression condition = isConditional ? this.condition(attributes.get(++i)) : null;
                hasUnconditional |= !isConditional;
                AvelGraphSize size = attributeName.equals("scale") ? this.scale(attribute) : this.fixedSize(attribute, 2, 2);
                if (size != null) sizes.add(new Size(size, condition));
                written.add(attributeName);
                continue;
            }
            if (attributeName.equals("when")) {
                this.problem(attribute.location(), "when(...) on a target picks the scale(...) or size(...) right before it");
                continue;
            }
            if (!TARGET_FLAGS.contains(attributeName)) {
                this.problem(attribute.location(), "unknown target attribute " + attributeName + "; targets take scale, size, when, shadow, keep, clear, mipmaps, output and surface");
                continue;
            }
            if (!written.add(attributeName)) {
                this.problem(attribute.location(), "target " + name + " already has " + attributeName);
                continue;
            }
            if (attributeName.equals("clear")) clear = this.clearValue(attribute);
            else if (attributeName.equals("surface")) surface = this.surfaceChannels(target, attribute);
            else if (!attribute.arguments().isEmpty()) this.problem(attribute.location(), attributeName + " takes no arguments");
        }
        AvelShaderLocation location = target.location();
        boolean isShadow = written.contains("shadow");
        if (written.contains("keep") && written.contains("clear")) this.problem(location, "target " + name + " cannot both keep last frame's contents and clear them");
        if (written.contains("keep")) clear = AvelGraphClear.KEEP;
        if (written.contains("scale") && written.contains("size")) this.problem(location, "target " + name + " takes scale(...) or size(...), not both");
        if (isShadow && !sizes.isEmpty()) this.problem(location, "shadow target " + name + " has the size of the shadow map and takes no scale(...) or size(...)");
        if (isShadow && written.contains("output")) this.problem(location, "shadow target " + name + " cannot be the frame output");
        if (isShadow && written.contains("surface")) this.problem(location, "shadow target " + name + " holds the shadow map and takes no surface(...)");
        if (isShadow) sizes = List.of(new Size(new AvelGraphSize.ShadowMap(SHADOW_VIEW), null));
        else if (!hasUnconditional) sizes.add(new Size(AvelGraphSize.RENDER, null));
        return new Resource(new SymbolId(this.module, name), ResourceKind.TARGET, AvelShaderTypes.samplerOf(target.format(), Dimension.D2), target.format(), List.copyOf(sizes), clear, written.contains("mipmaps"), written.contains("output"), 0, "", null, false, surface, location);
    }

    /* Each argument is a field or "field: components"; without components the field takes the first ones its size needs. */
    private List<SurfaceChannel> surfaceChannels(AvelShaderSyntax.Target target, AvelShaderSyntax.Attribute attribute) {
        String format = target.format();
        if (attribute.arguments().isEmpty()) {
            this.problem(attribute.location(), "surface(...) on target " + target.name() + " names no field; fields are " + SURFACE_FIELDS);
            return List.of();
        }
        if (format.endsWith("I")) {
            this.problem(attribute.location(), "target " + target.name() + " has the integer format " + format + " and cannot hold surface(...); a surface is stored in float or normalized components");
            return List.of();
        }
        int available = formatComponents(format);
        List<SurfaceChannel> channels = new ArrayList<>();
        Map<Character, SurfaceField> owners = new HashMap<>();
        for (String argument : attribute.arguments()) {
            int colon = argument.indexOf(':');
            String keyword = (colon < 0 ? argument : argument.substring(0, colon)).strip();
            String components = colon < 0 ? null : argument.substring(colon + 1).strip();
            SurfaceField field = SurfaceField.ofKeyword(keyword);
            if (field == null) {
                this.problem(attribute.location(), "unknown surface field " + keyword + "; fields are " + SURFACE_FIELDS);
                continue;
            }
            if (components == null) components = "rgba".substring(0, Math.min(available, field.maximumComponents()));
            if (!this.isSurfaceComponents(target, attribute, field, components, format, available)) continue;
            boolean isOverlapping = false;
            for (char component : components.toCharArray()) {
                SurfaceField owner = owners.put(component, field);
                if (owner == null) continue;
                this.problem(attribute.location(), "surface fields " + owner.keyword() + " and " + field.keyword() + " both store component " + component + " of target " + target.name());
                isOverlapping = true;
            }
            if (!isOverlapping) channels.add(new SurfaceChannel(field, components));
        }
        return List.copyOf(channels);
    }

    private boolean isSurfaceComponents(AvelShaderSyntax.Target target, AvelShaderSyntax.Attribute attribute, SurfaceField field, String components, String format, int available) {
        AvelShaderLocation location = attribute.location();
        String keyword = field.keyword();
        if (!components.matches("[rgba]+") || components.chars().distinct().count() != components.length()) {
            this.problem(location, "components " + components + " of surface field " + keyword + " must be distinct letters of rgba");
            return false;
        }
        for (char component : components.toCharArray()) {
            if ("rgba".indexOf(component) < available) continue;
            this.problem(location, "surface field " + keyword + " names component " + component + ", but format " + format + " of target " + target.name() + " has only " + "rgba".substring(0, available));
            return false;
        }
        int count = components.length();
        if (count >= field.minimumComponents() && count <= field.maximumComponents()) return true;
        String needed = field.minimumComponents() == field.maximumComponents() ? Integer.toString(field.minimumComponents()) : field.minimumComponents() + " to " + field.maximumComponents();
        this.problem(location, "surface field " + keyword + " takes " + needed + " component(s), not " + count);
        return false;
    }

    private static int formatComponents(String format) {
        if (format.matches("S?RGBA.*|RGB10_A2.*|RGB5_A1|SRGB8_ALPHA8")) return 4;
        if (format.matches("S?RGB.*|R11F_G11F_B10F|R3_G3_B2")) return 3;
        return format.startsWith("RG") ? 2 : 1;
    }

    private AvelGraphClear clearValue(AvelShaderSyntax.Attribute attribute) {
        List<String> arguments = attribute.arguments();
        if (arguments.equals(List.of("fog"))) return AvelGraphClear.FOG;
        float[] channels = new float[4];
        boolean isValid = arguments.size() == 4;
        for (int i = 0; isValid && i < 4; i++) {
            Double channel = this.numberOf(arguments.get(i), attribute.location());
            isValid = channel != null;
            if (isValid) channels[i] = channel.floatValue();
        }
        if (isValid) return new AvelGraphClear.Color(channels[0], channels[1], channels[2], channels[3]);
        this.problem(attribute.location(), "clear takes fog or four numbers: red, green, blue and alpha");
        return AvelGraphClear.TRANSPARENT;
    }

    /* Like a target's, an image's sizes may each be followed by the when(...) that picks it; all give it the same dimensions. */
    private Resource image(AvelShaderSyntax.Image image) {
        if (!this.isFormat(image.format(), image.location())) return null;
        List<Size> sizes = new ArrayList<>();
        boolean hasUnconditional = false;
        Dimension dimension = null;
        AvelGraphClear clear = AvelGraphClear.TRANSPARENT;
        List<AvelShaderSyntax.Attribute> attributes = image.attributes();
        for (int i = 0; i < attributes.size(); i++) {
            AvelShaderSyntax.Attribute attribute = attributes.get(i);
            switch (attribute.name()) {
                case "size", "scale" -> {
                    if (hasUnconditional) this.problem(attribute.location(), attribute.name() + "(...) after a size without when(...) is never used");
                    boolean isConditional = i + 1 < attributes.size() && attributes.get(i + 1).name().equals("when");
                    Expression condition = isConditional ? this.condition(attributes.get(++i)) : null;
                    hasUnconditional |= !isConditional;
                    boolean isVolume = attribute.name().equals("size") && attribute.arguments().size() == 3;
                    Dimension sized = isVolume ? Dimension.D3 : Dimension.D2;
                    if (dimension != null && dimension != sized) this.problem(attribute.location(), "image " + image.name() + " has 2D and 3D sizes; every size of an image has the same dimensions");
                    dimension = sized;
                    AvelGraphSize size = attribute.name().equals("size") ? this.fixedSize(attribute, 2, 3) : this.scale(attribute);
                    if (size != null) sizes.add(new Size(size, condition));
                }
                case "when" -> this.problem(attribute.location(), "when(...) on an image picks the scale(...) or size(...) right before it");
                case "keep" -> clear = AvelGraphClear.KEEP;
                default -> this.problem(attribute.location(), "unknown image attribute " + attribute.name() + "; images take size, scale, when and keep");
            }
        }
        if (dimension == null) this.problem(image.location(), "an image needs a size(width, height), size(width, height, depth) or scale(x, y)");
        else if (!hasUnconditional) this.problem(image.location(), "image " + image.name() + " needs a last size(...) or scale(...) without when(...) for the options no condition picks");
        if (sizes.isEmpty() || !hasUnconditional) return null;
        return new Resource(new SymbolId(this.module, image.name()), ResourceKind.IMAGE, AvelShaderTypes.imageOf(image.format(), dimension), image.format(), List.copyOf(sizes), clear, false, false, 0, "", null, false, List.of(), image.location());
    }

    private Resource shared(AvelShaderSyntax.Shared shared) {
        AvelShaderType type = this.type(shared.type(), Map.of(), false);
        if (type == null) return null;
        AvelShaderType element = type;
        while (element instanceof AvelShaderType.Array array) {
            if (array.length() <= 0) {
                this.problem(shared.location(), "shared " + shared.name() + " needs a length; work group memory has a fixed size");
                return null;
            }
            element = array.element();
        }
        if (element instanceof Opaque) {
            this.problem(shared.location(), "shared " + shared.name() + " cannot hold a " + element + "; work group memory holds numbers and structs of them");
            return null;
        }
        return new Resource(new SymbolId(this.module, shared.name()), ResourceKind.SHARED, type, "", List.of(), AvelGraphClear.DONT_CARE, false, false, 0, "", null, false, List.of(), shared.location());
    }

    private Resource uniform(AvelShaderSyntax.Uniform uniform) {
        AvelShaderType type = this.type(uniform.type(), Map.of(), false);
        if (type == null) return null;
        if (uniform.isExtern()) {
            if (!this.isHostModule(uniform.location(), "extern uniform " + uniform.name())) return null;
            AvelShaderType element = type instanceof AvelShaderType.Array array ? array.element() : type;
            if (!(element instanceof Numeric) || type instanceof AvelShaderType.Array array && array.length() <= 0) {
                this.problem(uniform.location(), "extern uniform " + uniform.name() + " must be numeric or a sized array of a numeric type");
                return null;
            }
            return new Resource(new SymbolId(this.module, uniform.name()), ResourceKind.UNIFORM, type, "", List.of(), AvelGraphClear.DONT_CARE, false, false, 0, "", null, true, List.of(), uniform.location());
        }
        if (!(type instanceof Numeric numeric)) {
            this.problem(uniform.location(), "uniform " + uniform.name() + " must have a numeric type; declare textures with texture");
            return null;
        }
        String expression = uniform.expression() == null ? "" : uniform.expression();
        if (!expression.isEmpty()) this.problems.addAll(AvelCpuExpressionChecker.check(expression, uniform.location(), name -> this.cpuType(name, uniform.location()), numeric));
        return new Resource(new SymbolId(this.module, uniform.name()), ResourceKind.UNIFORM, type, "", List.of(), AvelGraphClear.DONT_CARE, false, false, 0, expression, null, false, List.of(), uniform.location());
    }

    /* Extern declarations name GLSL the host supplies, so only modules under the host's own namespace may make them. */
    private boolean isHostModule(AvelShaderLocation location, String what) {
        if (this.module.startsWith(AvelShaderSession.HOST_NAMESPACE)) return true;
        this.problem(location, what + ": extern declarations belong to Avel's own modules, a pack cannot make them");
        return false;
    }

    /* The names a uniform's CPU expression may use: other uniforms and numeric constants. */
    private Numeric cpuType(String name, AvelShaderLocation location) {
        Symbol symbol = this.lookup(name, location);
        if (symbol instanceof ResourceSymbol resource && resource.resource().kind() == ResourceKind.UNIFORM) return (Numeric) resource.resource().type();
        if (symbol instanceof ConstantSymbol constant && constant.type() instanceof Numeric numeric) return numeric;
        return null;
    }

    /* A buffer holds whole elements of size(bytes) bytes: one, or with scale(x, y) one per pixel of the scaled render size. */
    private Resource buffer(AvelShaderSyntax.Buffer buffer) {
        List<AvelShaderType.Field> fields = new ArrayList<>();
        for (int i = 0; i < buffer.members().size(); i++) {
            AvelShaderSyntax.Field member = buffer.members().get(i);
            AvelShaderType type = this.type(member.type(), Map.of(), true);
            if (type == null) continue;
            boolean isLast = i == buffer.members().size() - 1;
            if (!AvelShaderTypes.isStorable(type) || containsUnsized(type) && !(isLast && type instanceof AvelShaderType.Array array && !containsUnsized(array.element()))) {
                this.problem(member.location(), "buffer member " + member.name() + " cannot be " + type + "; only the last member may be an unsized array");
                continue;
            }
            fields.add(new AvelShaderType.Field(member.name(), type));
        }
        long stride = 0;
        AvelGraphSize count = new AvelGraphSize.Fixed(1, 1, 1);
        List<Size> picked = new ArrayList<>();
        List<AvelShaderSyntax.Attribute> attributes = buffer.attributes();
        for (int i = 0; i < attributes.size(); i++) {
            AvelShaderSyntax.Attribute attribute = attributes.get(i);
            switch (attribute.name()) {
                case "size" -> {
                    AvelGraphSize.Fixed bytes = this.fixedSize(attribute, 1, 1);
                    boolean isConditional = i + 1 < attributes.size() && attributes.get(i + 1).name().equals("when");
                    Expression condition = isConditional ? this.condition(attributes.get(++i)) : null;
                    if (bytes == null) continue;
                    if (isConditional || !picked.isEmpty()) picked.add(new Size(bytes, condition));
                    else stride = bytes.width();
                }
                case "scale" -> {
                    AvelGraphSize scaled = this.scale(attribute);
                    if (scaled != null) count = scaled;
                }
                case "when" -> this.problem(attribute.location(), "when(...) on a buffer picks the size(...) right before it");
                default -> this.problem(attribute.location(), "unknown buffer attribute " + attribute.name() + "; buffers take size, when and scale");
            }
        }
        /* Sizes picked by when(...) count bytes, so the buffer holds one byte per element of its size. */
        if (!picked.isEmpty()) {
            if (picked.get(picked.size() - 1).condition() != null) this.problem(buffer.location(), "buffer " + buffer.name() + " needs a last size(...) without when(...) for the options no condition picks");
            if (stride != 0 || !(count instanceof AvelGraphSize.Fixed)) this.problem(buffer.location(), "buffer " + buffer.name() + " picks its size with when(...), so every size(...) comes with one and none follows scale(...)");
            stride = 1;
        }
        if (stride == 0) this.problem(buffer.location(), "buffer " + buffer.name() + " needs size(bytes), or with scale(x, y) size(bytes per pixel)");
        Struct type = new Struct(this.module, buffer.name(), List.copyOf(fields), List.of());
        List<Size> sizes = picked.isEmpty() ? List.of(new Size(count, null)) : List.copyOf(picked);
        return new Resource(new SymbolId(this.module, buffer.name()), ResourceKind.STORAGE_BUFFER, type, "", sizes, AvelGraphClear.KEEP, false, false, stride, "", null, false, List.of(), buffer.location());
    }

    private Resource texture(AvelShaderSyntax.Texture texture) {
        SymbolId id = new SymbolId(this.module, texture.name());
        if (texture.type() != null) {
            AvelShaderType type = this.type(texture.type(), Map.of(), false);
            if (type == null) return null;
            if (!(type instanceof Opaque opaque) || opaque.kind() != AvelShaderType.Kind.SAMPLER) {
                this.problem(texture.location(), "texture " + texture.name() + " needs a sampler type such as sampler2D");
                return null;
            }
            return new Resource(id, ResourceKind.TEXTURE, type, "", List.of(), AvelGraphClear.DONT_CARE, false, false, 0, "", null, false, List.of(), texture.location());
        }
        String format = "";
        List<Size> sizes = new ArrayList<>();
        Dimension dimension = Dimension.D2;
        AvelShaderIr.Pixels pixels = null;
        for (AvelShaderSyntax.Attribute attribute : texture.attributes()) {
            List<String> arguments = attribute.arguments();
            switch (attribute.name()) {
                case "format" -> {
                    if (arguments.size() == 1) format = arguments.get(0);
                    else this.problem(attribute.location(), "format takes one pixel format");
                }
                case "size" -> {
                    AvelGraphSize.Fixed size = this.fixedSize(attribute, 1, 3);
                    if (size == null) return null;
                    sizes.add(new Size(size, null));
                    dimension = List.of(Dimension.D1, Dimension.D2, Dimension.D3).get(arguments.size() - 1);
                }
                case "pixel" -> {
                    if (arguments.size() == 2) pixels = new AvelShaderIr.Pixels(arguments.get(0), arguments.get(1));
                    else this.problem(attribute.location(), "pixel takes the layout and component type of the file, like pixel(RED, UNSIGNED_BYTE)");
                }
                default -> this.problem(attribute.location(), "unknown texture attribute " + attribute.name() + "; textures take format, size and pixel");
            }
        }
        if (!format.isEmpty() && !this.isFormat(format, texture.location())) return null;
        boolean isUnit = !texture.value().isEmpty() && Character.isDigit(texture.value().charAt(0));
        if (isUnit && Integer.parseInt(texture.value()) > 11) this.problem(texture.location(), "core shader texture units run from 0 to 11");
        return new Resource(id, ResourceKind.TEXTURE, AvelShaderTypes.samplerOf(format.isEmpty() ? "RGBA8" : format, dimension), format, List.copyOf(sizes), AvelGraphClear.DONT_CARE, false, false, 0, texture.value(), pixels, false, List.of(), texture.location());
    }

    private AvelGraphSize.Scaled scale(AvelShaderSyntax.Attribute attribute) {
        List<String> arguments = attribute.arguments();
        Double x = arguments.size() == 2 ? this.numberOf(arguments.get(0), attribute.location()) : null;
        Double y = arguments.size() == 2 ? this.numberOf(arguments.get(1), attribute.location()) : null;
        if (x != null && y != null && x > 0 && y > 0) return new AvelGraphSize.Scaled(x.floatValue(), y.floatValue());
        this.problem(attribute.location(), "scale takes two positive numbers, the fractions of the render size, like scale(0.5, 0.5)");
        return null;
    }

    private AvelGraphSize.Fixed fixedSize(AvelShaderSyntax.Attribute attribute, int minimum, int maximum) {
        List<String> arguments = attribute.arguments();
        int[] size = {1, 1, 1};
        boolean isValid = arguments.size() >= minimum && arguments.size() <= maximum;
        for (int i = 0; isValid && i < arguments.size(); i++) {
            Integer value = this.wholeOf(arguments.get(i), attribute.location());
            isValid = value != null && value > 0;
            if (isValid) size[i] = value;
        }
        if (isValid) return new AvelGraphSize.Fixed(size[0], size[1], size[2]);
        String count = minimum == maximum ? COUNT_WORDS.get(minimum) : COUNT_WORDS.get(minimum) + (maximum - minimum == 1 ? " or " : " to ") + COUNT_WORDS.get(maximum);
        this.problem(attribute.location(), "size takes " + count + " positive whole number" + (maximum > 1 ? "s" : ""));
        return null;
    }

    /** Reads an attribute argument as a number: a literal or the name of a numeric constant; null when it is neither. */
    Double numberOf(String text, AvelShaderLocation location) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException exception) {
            if (this.lookup(text, location) instanceof ConstantSymbol constant && constant.value() instanceof Literal literal) return literal.value();
            return null;
        }
    }

    /** Reads an attribute argument as a whole number: an int literal or the name of an int or uint constant; null otherwise. */
    Integer wholeOf(String text, AvelShaderLocation location) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException exception) {
            if (this.lookup(text, location) instanceof ConstantSymbol constant && constant.value() instanceof Literal literal && AvelShaderTypes.isIntegral(literal.type())) return (int) literal.value();
            return null;
        }
    }

    private Expression condition(AvelShaderSyntax.Attribute attribute) {
        if (attribute.condition() != null) return AvelShaderBodyChecker.constant(this).condition(attribute.condition());
        this.problem(attribute.location(), "when needs a condition, like when(SHADOWS)");
        return null;
    }

    private boolean isFormat(String format, AvelShaderLocation location) {
        boolean isKnown = format.matches("R(G(BA?)?)?(8|16|32)(F|I|UI|_SNORM)?|R11F_G11F_B10F|RGB10_A2|RGB10_A2UI|RGB5_A1|RGB565|R3_G3_B2|RGB9_E5|SRGB8(_ALPHA8)?|RGBA4|RGB4|RGB5|RGB12|RGBA2|RGBA12");
        if (!isKnown) this.problem(location, "unknown pixel format " + format);
        return isKnown;
    }

    private static boolean containsUnsized(AvelShaderType type) {
        return type instanceof AvelShaderType.Array array && (array.isRuntimeSized() || containsUnsized(array.element()));
    }

    private FunctionSymbol functionSymbol(List<AvelShaderSyntax.Function> overloads) {
        List<AvelShaderExports.Function> found = new ArrayList<>();
        for (AvelShaderSyntax.Function syntax : overloads) {
            AvelShaderExports.Function signature = this.signature(syntax, null);
            if (signature == null) continue;
            for (AvelShaderExports.Function existing : found) {
                if (key(existing).equals(key(signature))) this.problem(syntax.location(), "function " + syntax.name() + " is already declared with these parameter types");
            }
            found.add(signature);
            this.signatureSyntax.put(key(signature), syntax);
        }
        return new FunctionSymbol(List.copyOf(found));
    }

    private AvelShaderExports.Function signature(AvelShaderSyntax.Function syntax, Struct owner) {
        Map<String, AvelShaderType> typeParameters = new LinkedHashMap<>();
        List<AvelShaderType.Parameter> declaredParameters = new ArrayList<>();
        for (AvelShaderSyntax.TypeParameter parameter : syntax.typeParameters()) {
            List<String> bounds = new ArrayList<>();
            for (String bound : parameter.bounds()) {
                String qualified = this.interfaceName(bound, parameter.location());
                if (qualified != null) bounds.add(qualified);
            }
            AvelShaderType.Parameter type = new AvelShaderType.Parameter(parameter.name(), List.copyOf(bounds));
            if (typeParameters.put(parameter.name(), type) != null) this.problem(parameter.location(), "type parameter " + parameter.name() + " is declared twice");
            declaredParameters.add(type);
        }
        List<Local> parameters = new ArrayList<>();
        boolean isValid = true;
        if (owner != null) parameters.add(new Local(0, "this", owner, Qualifier.IN));
        Set<String> used = new HashSet<>();
        for (AvelShaderSyntax.Parameter parameter : syntax.parameters()) {
            AvelShaderType type = this.type(parameter.type(), typeParameters, false);
            if (type == null) {
                isValid = false;
                continue;
            }
            if (!AvelShaderTypes.isStorable(type) && !(type instanceof Opaque)) {
                this.problem(parameter.location(), "parameter " + parameter.name() + " cannot be " + type);
                isValid = false;
            }
            if (!used.add(parameter.name())) this.problem(parameter.location(), "parameter " + parameter.name() + " is declared twice");
            parameters.add(new Local(parameters.size(), parameter.name(), type, qualifier(parameter.qualifier())));
        }
        AvelShaderType returnType = this.type(syntax.returnType(), typeParameters, false);
        if (returnType == null || !isValid) return null;
        if (returnType instanceof Opaque) {
            this.problem(syntax.location(), "function " + syntax.name() + " cannot return " + returnType);
            return null;
        }
        for (AvelShaderType.Parameter parameter : declaredParameters) {
            boolean isUsed = false;
            for (Local local : parameters) isUsed |= local.type().equals(parameter);
            if (!isUsed) this.problem(syntax.location(), "type parameter " + parameter.name() + " of " + syntax.name() + " must be the type of a parameter, so calls can infer it");
        }
        String name = owner == null ? syntax.name() : owner.name() + "." + syntax.name();
        List<AvelShaderType> signatureTypes = new ArrayList<>();
        for (Local parameter : parameters.subList(owner == null ? 0 : 1, parameters.size())) signatureTypes.add(parameter.type());
        return new AvelShaderExports.Function(functionId(this.module, name, declaredParameters, signatureTypes), List.copyOf(declaredParameters), List.copyOf(parameters), returnType, null);
    }

    private static Qualifier qualifier(String written) {
        return switch (written) {
            case "in" -> Qualifier.IN;
            case "out" -> Qualifier.OUT;
            case "inout" -> Qualifier.INOUT;
            case "const" -> Qualifier.CONST;
            default -> Qualifier.NONE;
        };
    }

    /** Resolves an interface name as written ({@code Shape} or {@code alias.Shape}) to its qualified name; null after reporting an error. */
    String interfaceName(String written, AvelShaderLocation location) {
        Symbol symbol = this.qualifiedSymbol(written, location);
        if (symbol instanceof InterfaceSymbol declared) return declared.declaration().id().toString();
        this.problem(location, symbol == null ? "unknown interface " + written : written + " is not an interface");
        return null;
    }

    private Symbol qualifiedSymbol(String written, AvelShaderLocation location) {
        int dot = written.indexOf('.');
        if (dot < 0) return this.lookup(written, location);
        AliasSymbol alias = this.aliases.get(written.substring(0, dot));
        return alias == null ? null : alias.names().get(written.substring(dot + 1));
    }

    /**
     * Resolves a written type. Array sizes must be constant or name specialized options or constants computed from them; an unsized {@code []} is kept as length 0 when
     * {@code allowsUnsized}, and the caller decides where that is legal. Returns null after reporting an error.
     */
    AvelShaderType type(TypeRef ref, Map<String, AvelShaderType> typeParameters, boolean allowsUnsized) {
        AvelShaderType base = typeParameters.get(ref.name());
        if (base == null) base = AvelShaderTypes.named(ref.name());
        if (base == null) {
            Symbol symbol = this.qualifiedSymbol(ref.name(), ref.location());
            if (symbol instanceof TypeSymbol struct) {
                base = struct.type();
            } else {
                this.problem(ref.location(), symbol == null ? "unknown type " + ref.name() : ref.name() + " is not a type");
                return null;
            }
        }
        AvelShaderType type = base;
        for (int i = ref.dimensions().size() - 1; i >= 0; i--) {
            AvelShaderSyntax.Expression size = ref.dimensions().get(i);
            if (size == null) {
                if (!allowsUnsized) {
                    this.problem(ref.location(), "array size missing");
                    return null;
                }
                type = new AvelShaderType.Array(type, 0);
                continue;
            }
            AvelShaderType.Array array = this.arraySize(type, size);
            if (array == null) return null;
            type = array;
        }
        return type;
    }

    /* A size that folds is fixed; one naming a specialized option or a constant computed from them differs per variant and must be at least 1 for every allowed value. */
    private AvelShaderType.Array arraySize(AvelShaderType element, AvelShaderSyntax.Expression size) {
        AvelShaderBodyChecker body = AvelShaderBodyChecker.constant(this);
        Expression checked = body.constantInitializer(size, null);
        if (checked == null) return null;
        if (!AvelShaderTypes.isIntegral(checked.type()) || !AvelShaderTypes.isScalar(checked.type())) {
            this.problem(size.location(), "array size must be a constant int");
            return null;
        }
        if (AvelShaderConstants.fold(checked, body.lookup()) instanceof Literal literal) {
            if (literal.value() > 0) return new AvelShaderType.Array(element, (int) literal.value());
            this.problem(size.location(), "array size must be positive");
            return null;
        }
        if (!(checked instanceof AvelShaderIr.GlobalRef named) || !checked.type().equals(AvelShaderType.INT)) {
            this.problem(size.location(), "an array size that depends on options must name an int option or constant, like const int TAPS = SAMPLES * 2;");
            return null;
        }
        String name = named.id().name();
        List<Integer> lengths = new ArrayList<>();
        AvelShaderAssignments.Outcome outcome = AvelShaderAssignments.search(new OptionSpace(), lookup -> {
            if (AvelShaderConstants.fold(named, lookup) instanceof Literal value) lengths.add((int) value.value());
            return false;
        });
        if (outcome == AvelShaderAssignments.Outcome.UNDECIDED || lengths.isEmpty()) {
            this.problem(size.location(), "array size " + name + " must fold from specialized options; live options and runtime values cannot size an array");
            return null;
        }
        int smallest = Collections.min(lengths);
        if (smallest < 1) {
            this.problem(size.location(), "array size " + name + " is " + smallest + " for some option values; it must be at least 1 for every value");
            return null;
        }
        return new AvelShaderType.Array(element, smallest, named.id().module() + ":" + name);
    }

    /** Specialized options and constants of this module and its imports, for folding a value over every option value. */
    private final class OptionSpace implements AvelShaderAssignments.Space {
        @Override
        public AvelShaderAssignments.Choice choice(SymbolId id) {
            List<Option> candidates = id.module().equals(AvelShaderChecker.this.module) ? AvelShaderChecker.this.options : AvelShaderChecker.this.exportsByModule.get(id.module()).options();
            for (Option option : candidates) {
                if (!option.id().equals(id)) continue;
                if (option.isLive()) return null;
                return new AvelShaderAssignments.Choice(id, option.values().isEmpty() ? List.of(new Literal(AvelShaderType.BOOL, 0, option.location()), new Literal(AvelShaderType.BOOL, 1, option.location())) : option.values());
            }
            return null;
        }

        @Override
        public Expression definition(SymbolId id) {
            if (id.module().equals(AvelShaderChecker.this.module)) {
                for (AvelShaderIr.Constant constant : AvelShaderChecker.this.constants) {
                    if (constant.id().equals(id)) return constant.value();
                }
                return null;
            }
            for (AvelShaderExports.Constant constant : AvelShaderChecker.this.exportsByModule.get(id.module()).constants()) {
                if (constant.id().equals(id)) return constant.definition();
            }
            return null;
        }
    }

    private static List<Attribute> attributes(List<AvelShaderSyntax.Attribute> written) {
        List<Attribute> attributes = new ArrayList<>();
        for (AvelShaderSyntax.Attribute attribute : written) attributes.add(new Attribute(attribute.name(), attribute.arguments(), attribute.location()));
        return List.copyOf(attributes);
    }

    private void checkConformance(Struct struct) {
        AvelShaderSyntax.Struct syntax = (AvelShaderSyntax.Struct) this.declared.get(struct.name());
        for (String qualified : struct.interfaces()) {
            Interface declared = this.interfaceOf(qualified);
            if (declared == null) continue;
            for (Requirement requirement : declared.requirements()) {
                boolean isImplemented = false;
                AvelShaderLocation named = null;
                for (AvelShaderExports.Function method : this.methods.getOrDefault(struct.name() + "." + requirement.name(), List.of())) {
                    named = this.methodSyntax.get(key(method)).location();
                    List<AvelShaderType> types = new ArrayList<>();
                    for (Local parameter : method.parameters().subList(1, method.parameters().size())) types.add(parameter.type());
                    if (types.equals(requirement.parameterTypes()) && method.returnType().equals(requirement.returnType()) && method.typeParameters().isEmpty()) isImplemented = true;
                }
                if (isImplemented) continue;
                String wanted = requirement.returnType() + " " + requirement.name() + "(" + join(requirement.parameterTypes()) + ")";
                if (named != null) this.problem(named, "method " + requirement.name() + " of " + struct.name() + " must be " + wanted + " to implement " + declared.id().name());
                else this.problem(syntax.location(), "struct " + struct.name() + " implements " + declared.id().name() + " but has no method " + requirement.name() + "; add " + wanted);
            }
        }
    }

    static String join(List<?> values) {
        List<String> texts = new ArrayList<>();
        for (Object value : values) texts.add(String.valueOf(value));
        return String.join(", ", texts);
    }

    // Function bodies and footprints.

    private void checkBodies() {
        for (String name : this.functionsByName.keySet()) {
            if (!(this.resolved.get(name) instanceof FunctionSymbol symbol)) continue;
            for (AvelShaderExports.Function signature : symbol.overloads()) {
                this.signatures.add(signature);
                this.body(signature, this.signatureSyntax.get(key(signature)));
            }
        }
        for (Struct struct : this.structs) {
            AvelShaderSyntax.Struct syntax = (AvelShaderSyntax.Struct) this.declared.get(struct.name());
            for (AvelShaderSyntax.Function method : syntax.methods()) {
                for (AvelShaderExports.Function signature : this.methods.getOrDefault(struct.name() + "." + method.name(), List.of())) {
                    if (this.methodSyntax.get(key(signature)) != method || this.bodies.containsKey(key(signature))) continue;
                    this.signatures.add(signature);
                    this.body(signature, method);
                }
            }
        }
    }

    private void body(AvelShaderExports.Function signature, AvelShaderSyntax.Function syntax) {
        if (syntax.body() == null) {
            if (this.isHostModule(syntax.location(), "extern function " + syntax.name())) {
                this.functions.add(new AvelShaderIr.Function(signature.id(), plainName(signature.id().name()), signature.typeParameters(), signature.parameters(), signature.returnType(), null, syntax.location()));
            }
            return;
        }
        AvelShaderBodyChecker body = AvelShaderBodyChecker.function(this, signature);
        AvelShaderIr.Function function = body.function(syntax);
        this.functions.add(function);
        this.bodies.put(key(signature), body);
    }

    private void computeFootprints() {
        Map<String, Integer> states = new HashMap<>();
        for (AvelShaderExports.Function signature : this.signatures) this.footprintOf(signature, states, new ArrayList<>());
    }

    /* Depth-first over the call graph of this module; a call back into a function still on the path is recursion, which GLSL forbids. */
    private Footprint footprintOf(AvelShaderExports.Function signature, Map<String, Integer> states, List<String> path) {
        if (signature.footprint() != null) return signature.footprint();
        String key = key(signature);
        Integer state = states.get(key);
        if (state != null && state == 2) return this.footprints.get(key);
        AvelShaderBodyChecker body = this.bodies.get(key);
        if (body == null) return Footprint.EMPTY;
        if (state != null) {
            List<String> cycle = new ArrayList<>(path.subList(path.indexOf(signature.id().name()), path.size()));
            cycle.add(signature.id().name());
            this.problem(this.locationOf(signature), "recursion is not allowed in shaders: " + String.join(" -> ", cycle));
            return Footprint.EMPTY;
        }
        states.put(key, 1);
        path.add(signature.id().name());
        List<Footprint> parts = new ArrayList<>();
        parts.add(body.directFootprint());
        for (AvelShaderExports.Function callee : body.calls()) parts.add(this.footprintOf(callee, states, path));
        path.remove(path.size() - 1);
        Footprint footprint = union(parts);
        this.footprints.put(key, footprint);
        states.put(key, 2);
        return footprint;
    }

    private AvelShaderLocation locationOf(AvelShaderExports.Function signature) {
        AvelShaderSyntax.Function syntax = this.signatureSyntax.get(key(signature));
        if (syntax == null) syntax = this.methodSyntax.get(key(signature));
        return syntax.location();
    }

    static Footprint union(List<Footprint> parts) {
        Set<String> builtins = new TreeSet<>();
        Set<String> builtinWrites = new TreeSet<>();
        Set<String> operations = new TreeSet<>();
        Map<SymbolId, Resource> targets = new HashMap<>();
        for (Footprint part : parts) {
            builtins.addAll(part.builtins());
            builtinWrites.addAll(part.builtinWrites());
            operations.addAll(part.operations());
            for (Resource target : part.targets()) targets.putIfAbsent(target.id(), target);
        }
        List<Resource> written = new ArrayList<>(targets.values());
        written.sort(Comparator.comparing(resource -> resource.id().toString()));
        return new Footprint(List.copyOf(builtins), List.copyOf(builtinWrites), List.copyOf(operations), List.copyOf(written));
    }

    // Passes, layers, core shader blocks and pack settings.

    private void block(Declaration declaration) {
        if (declaration instanceof AvelShaderSyntax.Pass pass) {
            this.pass(pass);
        } else if (declaration instanceof AvelShaderSyntax.Shader shader) {
            this.coreShader(shader);
        } else if (declaration instanceof AvelShaderSyntax.Layer layer) {
            this.layer(layer);
        } else if (declaration instanceof AvelShaderSyntax.Settings block && block.block().equals("menu")) {
            this.menu.colors(block);
        } else if (declaration instanceof AvelShaderSyntax.Settings block) {
            for (AvelShaderSyntax.Setting setting : block.settings()) this.settings.add(new Attribute(block.block() + "." + setting.key(), List.of(setting.value()), setting.location()));
        } else if (declaration instanceof AvelShaderSyntax.Variable variable) {
            this.settings.add(new Attribute("variable." + variable.name(), List.of(variable.type().name(), variable.expression()), variable.location()));
        } else if (declaration instanceof AvelShaderSyntax.Profile profile) {
            this.menu.profile(profile);
        } else if (declaration instanceof AvelShaderSyntax.Screen screen) {
            this.menu.screen(screen);
        } else if (declaration instanceof AvelShaderSyntax.Text text) {
            this.menu.text(text);
        }
    }

    /* The kind of a pass follows from its stage blocks: compute, a vertex block that draws geometry, or a fragment block alone. */
    private void pass(AvelShaderSyntax.Pass syntax) {
        String name = syntax.name();
        AvelShaderLocation location = syntax.location();
        for (AvelShaderIr.Pass existing : this.passes) {
            if (existing.name().equals(name)) this.problem(location, "pass " + name + " is already declared in this module");
        }
        Map<String, AvelShaderSyntax.StageBlock> byKey = this.stageBlocks(syntax.stages());
        if (!this.isValidComposition(byKey, Block.PASS, location)) return;
        PassKind kind = byKey.containsKey("compute") ? PassKind.COMPUTE : byKey.containsKey("vertex") ? PassKind.SCENE : PassKind.FULLSCREEN;
        Set<String> builtinWrites = new HashSet<>();
        List<Entry> built = this.stageEntries("pass/" + name + "/", Block.PASS, kind == PassKind.FULLSCREEN, byKey, builtinWrites);
        Set<SymbolId> written = new HashSet<>();
        for (Entry entry : built) {
            for (Output output : entry.targets()) written.add(output.target());
        }
        int[] localSize = kind == PassKind.COMPUTE ? built.get(0).localSize() : new int[0];
        Expression condition = null;
        Set<AvelGraphGeometry> geometry = EnumSet.noneOf(AvelGraphGeometry.class);
        boolean isDefaultGeometry = false;
        String view = AvelShaderIr.Pass.MAIN_VIEW;
        Dispatch dispatch = null;
        AvelGraphViewport viewport = AvelGraphViewport.FULL;
        // Scene passes keep the blend and depth state each draw class sets in vanilla unless the pass replaces it, as Iris gbuffers do: the sky writes no depth.
        AvelGraphBlend blend = kind == PassKind.SCENE ? AvelGraphBlend.HOST : AvelGraphBlend.OFF;
        Map<SymbolId, AvelGraphBlend> targetBlends = new LinkedHashMap<>();
        AvelGraphDepthTest depthTest = kind == PassKind.SCENE ? AvelGraphDepthTest.HOST : AvelGraphDepthTest.OFF;
        List<SymbolId> mipmaps = List.of();
        Set<String> seen = new HashSet<>();
        for (AvelShaderSyntax.Attribute attribute : syntax.attributes()) {
            Set<PassKind> kinds = PASS_ATTRIBUTES.get(attribute.name());
            if (kinds == null) {
                this.problem(attribute.location(), "unknown pass attribute " + attribute.name() + "; passes take when, draws, view, depth, blend, mipmaps, groups, scale and once");
                continue;
            }
            if (!seen.add(attribute.name())) {
                this.problem(attribute.location(), "pass " + name + " already has " + attribute.name() + "(...)");
                continue;
            }
            if (!kinds.contains(kind)) {
                this.problem(attribute.location(), "pass " + name + " is " + describe(kind) + " and takes no " + attribute.name() + "(...)");
                continue;
            }
            switch (attribute.name()) {
                case "when" -> condition = this.condition(attribute);
                case "draws" -> isDefaultGeometry = this.draws(attribute, geometry);
                case "view" -> view = this.view(attribute);
                case "depth" -> depthTest = this.depth(attribute);
                case "blend" -> blend = this.blend(attribute, name, written, targetBlends, blend);
                case "mipmaps" -> mipmaps = this.mipmaps(attribute);
                case "groups" -> dispatch = this.groups(attribute, localSize);
                case "once" -> {
                    if (!attribute.arguments().isEmpty()) this.problem(attribute.location(), "once takes no arguments");
                }
                default -> {
                    if (kind == PassKind.COMPUTE) dispatch = this.texels(attribute, localSize);
                    else viewport = this.viewport(attribute);
                }
            }
        }
        if (kind == PassKind.SCENE && !seen.contains("draws")) this.problem(location, "pass " + name + " has a vertex block but draws nothing; name its geometry with draws(...)");
        if (kind == PassKind.COMPUTE && !seen.contains("groups") && !seen.contains("scale")) this.problem(location, "compute pass " + name + " needs groups(...) or scale(...)");
        if (seen.contains("groups") && seen.contains("scale")) this.problem(location, "compute pass " + name + " takes groups(...) or scale(...), not both");
        List<String> entryNames = built.stream().map(Entry::name).toList();
        boolean writesScreen = builtinWrites.contains("screen.color");
        this.passes.add(new AvelShaderIr.Pass(name, kind, condition, entryNames, Collections.unmodifiableSet(geometry), isDefaultGeometry, view, dispatch, seen.contains("once"), viewport, blend, Collections.unmodifiableMap(targetBlends), depthTest, mipmaps, writesScreen, location));
    }

    private static String describe(PassKind kind) {
        return switch (kind) {
            case SCENE -> "a scene pass";
            case FULLSCREEN -> "a fullscreen pass (it has no vertex block)";
            case COMPUTE -> "a compute pass";
        };
    }

    /* Returns whether the pass draws every class of its view that no other pass draws. */
    private boolean draws(AvelShaderSyntax.Attribute attribute, Set<AvelGraphGeometry> geometry) {
        List<String> arguments = attribute.arguments();
        if (arguments.contains("default")) {
            if (arguments.size() > 1) this.problem(attribute.location(), "draws(default) takes every class no other pass draws and lists nothing else");
            return true;
        }
        if (arguments.isEmpty()) this.problem(attribute.location(), "draws needs geometry classes, like draws(terrain_solid, terrain_cutout), or default");
        for (String argument : arguments) {
            AvelGraphGeometry found = GEOMETRY.get(argument);
            if (found == null) this.problem(attribute.location(), "unknown geometry " + argument + "; draws takes default or " + String.join(", ", GEOMETRY.keySet()));
            else if (!geometry.add(found)) this.problem(attribute.location(), "draws names " + argument + " twice");
        }
        return false;
    }

    private String view(AvelShaderSyntax.Attribute attribute) {
        if (attribute.arguments().size() == 1 && VIEWS.contains(attribute.arguments().get(0))) return attribute.arguments().get(0);
        this.problem(attribute.location(), "view takes main or shadow");
        return AvelShaderIr.Pass.MAIN_VIEW;
    }

    private AvelGraphDepthTest depth(AvelShaderSyntax.Attribute attribute) {
        List<String> arguments = attribute.arguments();
        if (arguments.equals(List.of("off"))) return AvelGraphDepthTest.OFF;
        AvelGraphDepthTest.Compare compare = arguments.size() == 1 || arguments.size() == 2 ? COMPARES.get(arguments.get(0)) : null;
        boolean isReadOnly = arguments.size() == 2 && arguments.get(1).equals("readonly");
        if (compare != null && (arguments.size() == 1 || isReadOnly)) return new AvelGraphDepthTest(compare, !isReadOnly);
        this.problem(attribute.location(), "depth takes off, or a test (" + String.join(", ", COMPARES.keySet()) + ") optionally followed by readonly");
        return AvelGraphDepthTest.HOST;
    }

    /* Arguments are blends for the whole pass, replacing fallback, or target: blend pairs for single targets the pass writes. */
    private AvelGraphBlend blend(AvelShaderSyntax.Attribute attribute, String pass, Set<SymbolId> written, Map<SymbolId, AvelGraphBlend> targetBlends, AvelGraphBlend fallback) {
        AvelGraphBlend whole = null;
        for (String argument : attribute.arguments()) {
            int colon = argument.indexOf(':');
            AvelGraphBlend blend = this.blendOf(colon < 0 ? argument : argument.substring(colon + 1).strip(), attribute.location());
            if (colon < 0) {
                if (whole != null) this.problem(attribute.location(), "blend gives pass " + pass + " two blends; name the target of the second, like blend(alpha, maskTex: off)");
                whole = blend;
                continue;
            }
            String name = argument.substring(0, colon).strip();
            Resource target = this.targetNamed(name, attribute.location(), "blend");
            if (target == null || blend == null) continue;
            if (!written.contains(target.id())) this.problem(attribute.location(), "blend names " + name + ", which pass " + pass + " does not write");
            else if (targetBlends.put(target.id(), blend) != null) this.problem(attribute.location(), "blend names " + name + " twice");
        }
        return whole == null ? fallback : whole;
    }

    private AvelGraphBlend blendOf(String text, AvelShaderLocation location) {
        if (text.equals("off")) return AvelGraphBlend.OFF;
        if (text.equals("alpha")) return AvelGraphBlend.ALPHA;
        if (text.equals("add")) return AvelGraphBlend.ADD;
        String[] words = text.split("\\s+");
        List<AvelGraphBlend.Factor> factors = new ArrayList<>();
        for (String word : words) {
            for (AvelGraphBlend.Factor factor : AvelGraphBlend.Factor.values()) {
                if (factor.name().equals(word)) factors.add(factor);
            }
        }
        boolean isKnown = factors.size() == words.length;
        if (isKnown && factors.size() == 2) return new AvelGraphBlend(factors.get(0), factors.get(1), factors.get(0), factors.get(1));
        if (isKnown && factors.size() == 4) return new AvelGraphBlend(factors.get(0), factors.get(1), factors.get(2), factors.get(3));
        this.problem(location, "blend takes off, alpha, add, or two or four factors like SRC_ALPHA ONE_MINUS_SRC_ALPHA, '" + text + "' is none of these");
        return null;
    }

    private Resource targetNamed(String name, AvelShaderLocation location, String attribute) {
        if (this.lookup(name, location) instanceof ResourceSymbol symbol && symbol.resource().kind() == ResourceKind.TARGET) return symbol.resource();
        this.problem(location, attribute + " names " + name + ", which is not a target");
        return null;
    }

    private List<SymbolId> mipmaps(AvelShaderSyntax.Attribute attribute) {
        if (attribute.arguments().isEmpty()) this.problem(attribute.location(), "mipmaps names the targets whose mip levels the pass reads, like mipmaps(sceneTex)");
        List<SymbolId> targets = new ArrayList<>();
        for (String name : attribute.arguments()) {
            Resource target = this.targetNamed(name, attribute.location(), "mipmaps");
            if (target == null) continue;
            if (!target.hasMipmaps()) this.problem(attribute.location(), "target " + name + " has no mip levels; declare it with mipmaps");
            else targets.add(target.id());
        }
        return List.copyOf(targets);
    }

    /* groups(x, y, z) counts work groups, groups(target) covers a target or image per texel, groups(buffer, offset) reads the counts from a buffer. */
    private Dispatch groups(AvelShaderSyntax.Attribute attribute, int[] localSize) {
        List<String> arguments = attribute.arguments();
        AvelShaderLocation location = attribute.location();
        String usage = "groups takes one to three positive work group counts, a target or image to cover per texel, or a buffer and the byte offset of the counts";
        if (arguments.isEmpty() || arguments.size() > 3) {
            this.problem(location, usage);
            return null;
        }
        Resource resource = this.lookup(arguments.get(0), location) instanceof ResourceSymbol symbol ? symbol.resource() : null;
        if (resource != null && resource.kind() == ResourceKind.STORAGE_BUFFER) {
            Integer offset = arguments.size() == 1 ? Integer.valueOf(0) : arguments.size() == 2 ? this.wholeOf(arguments.get(1), location) : null;
            if (offset != null && offset >= 0 && offset % 4 == 0) return new Dispatch.Indirect(resource.id(), offset);
            this.problem(location, "groups(" + arguments.get(0) + ", offset) reads the counts at a byte offset that is a multiple of 4");
            return null;
        }
        if (resource != null && (resource.kind() == ResourceKind.TARGET || resource.kind() == ResourceKind.IMAGE)) {
            if (arguments.size() == 1 && resource.sizes().size() == 1) return new Dispatch.Texels(resource.sizes().get(0).size(), localSize[0], localSize[1], localSize[2]);
            this.problem(location, "groups(" + arguments.get(0) + ") runs one invocation per texel and needs one target or image of a single size");
            return null;
        }
        int[] counts = {1, 1, 1};
        for (int i = 0; i < arguments.size(); i++) {
            Integer count = this.wholeOf(arguments.get(i), location);
            if (count == null || count <= 0) {
                this.problem(location, usage);
                return null;
            }
            counts[i] = count;
        }
        return new Dispatch.Groups(counts[0], counts[1], counts[2]);
    }

    private Dispatch texels(AvelShaderSyntax.Attribute attribute, int[] localSize) {
        AvelGraphSize size = this.scale(attribute);
        return size == null ? null : new Dispatch.Texels(size, localSize[0], localSize[1], localSize[2]);
    }

    private AvelGraphViewport viewport(AvelShaderSyntax.Attribute attribute) {
        List<String> arguments = attribute.arguments();
        boolean hasCorner = arguments.size() == 3;
        Double scale = arguments.size() == 1 || hasCorner ? this.numberOf(arguments.get(0), attribute.location()) : null;
        Double x = hasCorner ? this.numberOf(arguments.get(1), attribute.location()) : Double.valueOf(0.0);
        Double y = hasCorner ? this.numberOf(arguments.get(2), attribute.location()) : Double.valueOf(0.0);
        boolean isInside = scale != null && x != null && y != null && scale > 0.0 && x >= 0.0 && y >= 0.0 && x + scale <= 1.0 && y + scale <= 1.0;
        if (isInside) return new AvelGraphViewport(scale.floatValue(), x.floatValue(), y.floatValue());
        this.problem(attribute.location(), "scale on a fullscreen pass takes the covered fraction and optionally its corner, inside the target, like scale(0.5) or scale(0.5, 0.5, 0.0)");
        return AvelGraphViewport.FULL;
    }

    private void coreShader(AvelShaderSyntax.Shader syntax) {
        if (!this.shaders.isEmpty()) this.problem(syntax.location(), "a shader block is already declared in this module");
        Map<String, AvelShaderSyntax.StageBlock> byKey = this.stageBlocks(syntax.stages());
        if (!this.isValidComposition(byKey, Block.SHADER, syntax.location())) return;
        List<Entry> built = this.stageEntries("shader/", Block.SHADER, false, byKey, new HashSet<>());
        this.shaders.add(new AvelShaderIr.CoreShader(built.stream().map(Entry::name).toList(), attributes(syntax.attributes()), syntax.location()));
    }

    private Map<String, AvelShaderSyntax.StageBlock> stageBlocks(List<AvelShaderSyntax.StageBlock> blocks) {
        Map<String, AvelShaderSyntax.StageBlock> byKey = new HashMap<>();
        int lastOrder = -1;
        for (AvelShaderSyntax.StageBlock block : blocks) {
            if (!STAGE_KEYS.contains(block.stage())) {
                this.problem(block.location(), "unknown stage " + block.stage() + "; stages are " + String.join(", ", STAGE_ORDER));
                continue;
            }
            if (byKey.put(block.stage(), block) != null) this.problem(block.location(), "stage " + block.stage() + " appears twice");
            int order = STAGE_ORDER.indexOf(block.stage());
            if (order < lastOrder) this.problem(block.location(), "stage " + block.stage() + " must come before " + STAGE_ORDER.get(lastOrder));
            lastOrder = Math.max(lastOrder, order);
        }
        return byKey;
    }

    /* Checks the stage blocks in stage order, each seeing the outputs of the one before; adds every built-in they write, through calls too, to builtinWrites. */
    private List<Entry> stageEntries(String prefix, Block block, boolean isFullscreen, Map<String, AvelShaderSyntax.StageBlock> byKey, Set<String> builtinWrites) {
        List<Entry> built = new ArrayList<>();
        List<AvelShaderIr.Interpolant> previous = List.of();
        AvelShaderIr.Stage previousStage = null;
        for (String key : STAGE_ORDER) {
            AvelShaderSyntax.StageBlock stageBlock = byKey.get(key);
            if (stageBlock == null) continue;
            AvelShaderIr.Stage stage = stageOf(key);
            AvelShaderBodyChecker.StageContext context = new AvelShaderBodyChecker.StageContext(stage, block, AvelShaderStageBuiltins.table(stage, block, isFullscreen));
            AvelShaderBodyChecker body = AvelShaderBodyChecker.entry(this, context, prefix + key);
            Entry entry = body.entry(stageBlock, inputs(previous, previousStage, stage), this.localSize(stageBlock), stageBlock.layout());
            builtinWrites.addAll(body.directFootprint().builtinWrites());
            for (AvelShaderExports.Function call : body.calls()) builtinWrites.addAll(this.footprint(call).builtinWrites());
            this.entries.add(entry);
            built.add(entry);
            previous = entry.outputs();
            previousStage = stage;
        }
        return built;
    }

    private boolean isValidComposition(Map<String, AvelShaderSyntax.StageBlock> byKey, Block block, AvelShaderLocation location) {
        if (byKey.isEmpty()) {
            this.problem(location, "a pass needs at least one stage block");
            return false;
        }
        if (byKey.containsKey("compute") && byKey.size() > 1) {
            this.problem(location, "a compute pass has only a compute block");
            return false;
        }
        if (block == Block.SHADER && (byKey.keySet().stream().anyMatch(key -> !key.equals("vertex") && !key.equals("fragment")))) {
            this.problem(location, "a core shader block has only vertex and fragment blocks");
            return false;
        }
        boolean hasTessellation = byKey.containsKey("tessControl") || byKey.containsKey("tessEvaluation");
        if (hasTessellation && !byKey.containsKey("tessEvaluation")) {
            this.problem(location, "tessControl needs a tessEvaluation block");
            return false;
        }
        if ((hasTessellation || byKey.containsKey("geometry")) && !byKey.containsKey("vertex")) {
            this.problem(location, "tessellation and geometry blocks need a vertex block");
            return false;
        }
        return true;
    }

    private static AvelShaderIr.Stage stageOf(String key) {
        return switch (key) {
            case "vertex" -> AvelShaderIr.Stage.VERTEX;
            case "tessControl" -> AvelShaderIr.Stage.TESS_CONTROL;
            case "tessEvaluation" -> AvelShaderIr.Stage.TESS_EVALUATION;
            case "geometry" -> AvelShaderIr.Stage.GEOMETRY;
            case "fragment" -> AvelShaderIr.Stage.FRAGMENT;
            default -> AvelShaderIr.Stage.COMPUTE;
        };
    }

    /* The outputs of the previous stage become inputs; tessellation and geometry stages see them as unsized per-vertex arrays. */
    private static List<AvelShaderIr.Interpolant> inputs(List<AvelShaderIr.Interpolant> previous, AvelShaderIr.Stage previousStage, AvelShaderIr.Stage stage) {
        List<AvelShaderIr.Interpolant> inputs = new ArrayList<>();
        boolean isPerVertex = stage == AvelShaderIr.Stage.TESS_CONTROL || stage == AvelShaderIr.Stage.TESS_EVALUATION || stage == AvelShaderIr.Stage.GEOMETRY;
        for (AvelShaderIr.Interpolant output : previous) {
            AvelShaderType type = output.local().type();
            if (previousStage == AvelShaderIr.Stage.TESS_CONTROL && !output.isPatch() && type instanceof AvelShaderType.Array array) type = array.element();
            if (isPerVertex && !output.isPatch()) type = new AvelShaderType.Array(type, 0);
            inputs.add(new AvelShaderIr.Interpolant(new Local(inputs.size(), output.local().name(), type, Qualifier.IN), output.interpolation(), output.isPatch()));
        }
        return inputs;
    }

    private int[] localSize(AvelShaderSyntax.StageBlock block) {
        if (!block.stage().equals("compute")) return new int[0];
        int[] size = {1, 1, 1};
        if (block.layout().isEmpty() || block.layout().size() > 3) {
            this.problem(block.location(), "compute needs a work group size of one to three values, like compute(8, 8)");
            return size;
        }
        for (int i = 0; i < block.layout().size(); i++) {
            String word = block.layout().get(i);
            Integer value = this.wholeOf(word, block.location());
            if (value == null || value <= 0) {
                this.problem(block.location(), "work group size '" + word + "' must be a positive int constant");
                continue;
            }
            size[i] = value;
        }
        return size;
    }

    private void layer(AvelShaderSyntax.Layer layer) {
        List<String> entryNames = new ArrayList<>();
        if (layer.body() != null) {
            String entryName = "layer/" + layer.name() + "/fragment";
            Map<String, AvelShaderStageBuiltins.Builtin> table = AvelShaderStageBuiltins.table(AvelShaderIr.Stage.FRAGMENT, Block.LAYER, true);
            for (String option : this.visibleOptions().keySet()) table.put("hover." + option, new AvelShaderStageBuiltins.Builtin("hover." + option, AvelShaderType.FLOAT, false));
            AvelShaderBodyChecker.StageContext context = new AvelShaderBodyChecker.StageContext(AvelShaderIr.Stage.FRAGMENT, Block.LAYER, table);
            AvelShaderBodyChecker body = AvelShaderBodyChecker.entry(this, context, entryName);
            AvelShaderSyntax.StageBlock block = new AvelShaderSyntax.StageBlock("fragment", List.of(), layer.body(), layer.location());
            this.entries.add(body.entry(block, List.of(), new int[0], List.of()));
            entryNames.add(entryName);
        }
        for (AvelShaderIr.Layer existing : this.layers) {
            if (existing.name().equals(layer.name())) this.problem(layer.location(), "layer " + layer.name() + " is already declared in this module");
        }
        this.layers.add(this.menu.layer(layer, List.copyOf(entryNames)));
    }
}
