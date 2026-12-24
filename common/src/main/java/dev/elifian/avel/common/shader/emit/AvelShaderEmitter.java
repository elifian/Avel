package dev.elifian.avel.common.shader.emit;

import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import dev.elifian.avel.common.shader.host.AvelHostUniforms;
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
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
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
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Return;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Swizzle;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Switch;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.While;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderHostCode;
import dev.elifian.avel.common.shader.link.AvelShaderNames;
import dev.elifian.avel.common.shader.reflect.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.reflect.AvelShaderFeature;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.Access;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection.View;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflector;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Array;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Writes GLSL for a linked entry. One emitter serves every {@link AvelShaderTarget}; the targets differ only in the version
 * line, binding and location qualifiers and built-in spellings, all read from the reflection.
 */
public final class AvelShaderEmitter {
    private static final Set<String> IMAGE_FORMATS = Set.of("rgba32f", "rgba16f", "rg32f", "rg16f", "r11f_g11f_b10f", "r32f", "r16f", "rgba16", "rgb10_a2", "rgba8", "rg16", "rg8", "r16", "r8", "rgba16_snorm", "rgba8_snorm", "rg16_snorm", "rg8_snorm", "r16_snorm", "r8_snorm", "rgba32i", "rgba16i", "rgba8i", "rg32i", "rg16i", "rg8i", "r32i", "r16i", "r8i", "rgba32ui", "rgba16ui", "rgb10_a2ui", "rgba8ui", "rg32ui", "rg16ui", "rg8ui", "r32ui", "r16ui", "r8ui");
    private static final String INDENT = "    ";

    /* GLSL operator precedence, higher binds tighter (GLSL 4.60 specification, section 5.1). */
    private static final int SEQUENCE = 1;
    private static final int ASSIGNMENT = 2;
    private static final int CONDITIONAL = 3;
    private static final int LOGICAL_OR = 4;
    private static final int PREFIX = 15;
    private static final int POSTFIX = 16;
    private static final int PRIMARY = 17;

    private final AvelLinkedShader shader;
    private final AvelShaderTarget target;
    private final AvelShaderReflection reflection;
    private final UnaryOperator<String> generatedNames;
    /** GLSL that reads each uniform a host block holds, by the uniform's id; the others are read by their linked name. */
    private final Map<String, String> blockReads = new HashMap<>();
    private final Map<SymbolId, Resource> resources = new HashMap<>();
    private final Set<String> globalNames = new HashSet<>();
    private final StringBuilder text = new StringBuilder(4096);
    private final List<AvelShaderLocation> lines = new ArrayList<>();
    private final ExpressionWriter expressions = new ExpressionWriter();
    private final StatementWriter statements = new StatementWriter();
    private int indent;
    private Map<Integer, String> localNames = new HashMap<>();
    private Set<Integer> outputSlots = Set.of();
    private AvelShaderNames names;

    private AvelShaderEmitter(AvelLinkedShader shader, AvelShaderReflection reflection, UnaryOperator<String> generatedNames) {
        this.shader = shader;
        this.target = reflection.target();
        this.reflection = reflection;
        this.generatedNames = generatedNames;
        for (AvelShaderReflection.Uniform uniform : reflection.uniforms()) {
            for (AvelShaderReflection.HostBlock read : reflection.hostBlocks()) {
                String text = read.block().read(uniform.source());
                if (text != null) this.blockReads.put(uniform.source(), text);
            }
        }
        for (Resource resource : shader.resources()) this.resources.put(resource.id(), resource);
        this.globalNames.addAll(shader.symbolNames().values());
        this.globalNames.addAll(shader.structNames().values());
    }

    /** Returns the features {@code shader} needs that {@code target} lacks, in declaration order; empty when it can be emitted. */
    public static List<AvelShaderFeature> missingFeatures(AvelLinkedShader shader, AvelShaderTarget target) {
        return missingFeatures(AvelShaderReflector.reflect(List.of(shader), target).get(0));
    }

    /**
     * Emits the stages of one program, linked together and given in pipeline order, for {@code target}; see
     * {@link AvelShaderReflector#reflect(List, AvelShaderTarget, List)} for what the stages share.
     *
     * @throws AvelShaderCapabilityException for the first entry that needs features the target lacks
     * @throws IllegalArgumentException if an image has no format usable in GLSL, or the stages do not form a program
     */
    public static List<AvelEmittedShader> emit(List<AvelLinkedShader> program, AvelShaderTarget target, AvelHostUniforms hostUniforms) {
        List<AvelShaderReflection> reflections = AvelShaderReflector.reflect(program, target, hostUniforms.blocks());
        for (AvelShaderReflection reflection : reflections) requireFeatures(reflection);
        List<AvelEmittedShader> emitted = new ArrayList<>(program.size());
        for (int i = 0; i < program.size(); i++) {
            AvelShaderEmitter emitter = new AvelShaderEmitter(program.get(i), reflections.get(i), UnaryOperator.identity());
            emitter.write(hostUniforms.isAlphaTested());
            emitted.add(new AvelEmittedShader(emitter.text.toString(), new AvelShaderSourceMap(emitter.lines), reflections.get(i)));
        }
        return emitted;
    }

    /**
     * Emits one stage as code that a host program embeds, for hosts with their own vertex input, output and uniform conventions,
     * such as vanilla core shaders and menu layers. The text holds the structs, constants and functions of {@code shader} and its
     * main as {@code void function()}; the host writes the version line and declares everything {@code reflection} lists
     * (resources, uniforms, specialization constants, vertex inputs, interpolants and fragment outputs), then calls the function.
     * Built-ins and interpolants get the names {@link AvelShaderBuiltins} gives them passed through {@code generatedNames};
     * every other global keeps its linked name.
     *
     * @param reflection the reflection of {@code shader} in its program, from {@link AvelShaderReflector#reflect(List, AvelShaderTarget)}
     * @throws AvelShaderCapabilityException if the entry needs features the target lacks
     */
    public static AvelEmittedShader emitEmbedded(AvelLinkedShader shader, AvelShaderReflection reflection, String function, UnaryOperator<String> generatedNames) {
        requireFeatures(reflection);
        AvelShaderEmitter emitter = new AvelShaderEmitter(shader, reflection, generatedNames);
        emitter.globalNames.add(function);
        emitter.writeEmbedded(function);
        return new AvelEmittedShader(emitter.text.toString(), new AvelShaderSourceMap(emitter.lines), reflection);
    }

    private static void requireFeatures(AvelShaderReflection reflection) {
        List<AvelShaderFeature> missing = missingFeatures(reflection);
        if (!missing.isEmpty()) throw new AvelShaderCapabilityException(reflection.entry(), reflection.target(), missing);
    }

    private static List<AvelShaderFeature> missingFeatures(AvelShaderReflection reflection) {
        List<AvelShaderFeature> missing = new ArrayList<>();
        for (AvelShaderFeature feature : AvelShaderFeature.values()) {
            if (reflection.features().contains(feature) && !reflection.target().supports(feature)) missing.add(feature);
        }
        return missing;
    }

    private void write(boolean isAlphaTested) {
        Entry entry = this.shader.entry();
        String hostText = this.target.isVulkan ? this.shader.hostCode().vulkan() : this.shader.hostCode().glsl();
        if (hostText == null) throw new IllegalArgumentException("The host code of entry " + entry.name() + " has no Vulkan form");
        List<String> hostLines = hostText.isEmpty() ? List.of() : List.of(hostText.split("\n", -1));
        this.line(this.target.versionLine(this.shader.hostCode().glslVersion()), null);
        for (String hostLine : hostLines) {
            if (hostLine.startsWith("#extension")) this.line(hostLine, null);
        }
        this.stageLayout(entry);
        for (Struct struct : this.shader.structs()) {
            this.line("struct " + this.shader.name(struct) + " {", null);
            this.members(struct.fields());
            this.line("};", null);
        }
        for (AvelShaderReflection.Specialization constant : this.reflection.specializations()) {
            this.line("layout(constant_id = " + constant.constantId() + ") const " + constant.defaultValue().type() + " " + constant.name() + " = " + literal(constant.defaultValue()).text + ";", null);
        }
        for (Constant constant : this.shader.constants()) {
            this.line("const " + this.declaration(constant.type(), this.shader.name(constant.id())) + " = " + this.expression(constant.value(), ASSIGNMENT) + ";", constant.location());
        }
        for (AvelShaderReflection.Resource resource : this.reflection.resources()) this.resource(resource);
        for (Resource shared : this.shader.shared()) this.line("shared " + this.declaration(shared.type(), this.shader.name(shared.id())) + ";", shared.location());
        this.hostUniforms(isAlphaTested);
        /* Reflection lists the attributes the host code declares itself after the stage's own. */
        for (AvelShaderReflection.VertexInput input : this.reflection.vertexInputs().subList(0, this.shader.vertexInputs().size())) {
            this.line("layout(location = " + input.location() + ") in " + this.declaration(input.type(), input.name()) + ";", null);
        }
        boolean isInputArrayed = entry.stage() == Stage.TESS_CONTROL || entry.stage() == Stage.TESS_EVALUATION || entry.stage() == Stage.GEOMETRY;
        for (AvelShaderReflection.Interpolant input : this.reflection.inputs()) this.interpolant(input, "in", isInputArrayed);
        for (AvelShaderReflection.Interpolant output : this.reflection.outputs()) this.interpolant(output, "out", entry.stage() == Stage.TESS_CONTROL);
        for (AvelShaderReflection.FragmentOutput output : this.reflection.fragmentOutputs()) {
            this.line("layout(location = " + output.location() + ") out " + this.declaration(output.type(), output.name()) + ";", null);
        }
        if (entry.stage() == Stage.FRAGMENT && !hostLines.isEmpty()) this.outputMacros(entry);
        for (String hostLine : hostLines) {
            if (!hostLine.startsWith("#extension")) this.line(hostLine, null);
        }
        for (Function function : this.shader.functions()) this.function(function, this.shader.name(function.id()));
        this.main(entry, "main");
    }

    /** Names the outputs for fragment host code, which tests which of them the stage has; see {@link AvelShaderHostCode}. */
    private void outputMacros(Entry entry) {
        for (AvelShaderReflection.FragmentOutput output : this.reflection.fragmentOutputs()) this.line("#define " + AvelShaderBuiltins.locationOutputMacro(output.location()) + " " + output.name(), null);
        for (Output output : entry.targets()) this.line("#define " + AvelShaderBuiltins.targetMacro(output.target()) + " " + AvelShaderBuiltins.targetOutputName(this.shader.name(output.target())), null);
    }

    private void writeEmbedded(String function) {
        for (Struct struct : this.shader.structs()) {
            this.line("struct " + this.shader.name(struct) + " {", null);
            this.members(struct.fields());
            this.line("};", null);
        }
        for (Constant constant : this.shader.constants()) {
            this.line("const " + this.declaration(constant.type(), this.shader.name(constant.id())) + " = " + this.expression(constant.value(), ASSIGNMENT) + ";", constant.location());
        }
        for (Function declared : this.shader.functions()) this.function(declared, this.shader.name(declared.id()));
        this.main(this.shader.entry(), function);
    }

    private void stageLayout(Entry entry) {
        List<String> words = entry.layout();
        switch (entry.stage()) {
            case COMPUTE:
                int[] size = entry.localSize();
                this.line("layout(local_size_x = " + size[0] + ", local_size_y = " + size[1] + ", local_size_z = " + size[2] + ") in;", entry.main().location());
                break;
            case TESS_CONTROL:
                this.line("layout(vertices = " + words.get(0) + ") out;", entry.main().location());
                break;
            case TESS_EVALUATION:
                this.line("layout(" + String.join(", ", words) + ") in;", entry.main().location());
                break;
            case GEOMETRY:
                this.line("layout(" + words.get(0) + ") in;", entry.main().location());
                this.line("layout(" + words.get(1) + ", max_vertices = " + words.get(2) + ") out;", entry.main().location());
                break;
            default:
                break;
        }
    }

    private void resource(AvelShaderReflection.Resource reflected) {
        if (reflected.binding() < 0) return;
        String binding = this.bindingQualifier(reflected.binding());
        String name = reflected.name();
        Resource resource = this.resources.get(reflected.id());
        if (resource.kind() == ResourceKind.UNIFORM_BLOCK || resource.kind() == ResourceKind.STORAGE_BUFFER) {
            boolean isStorage = resource.kind() == ResourceKind.STORAGE_BUFFER;
            String layout = "layout(" + (isStorage ? "std430" : "std140") + (binding == null ? "" : ", " + binding) + ") ";
            String memory = isStorage ? memoryQualifier(reflected.access()) : "";
            this.line(layout + memory + (isStorage ? "buffer " : "uniform ") + name + " {", null);
            this.members(((Struct) resource.type()).fields());
            this.line("} " + blockInstance(name) + ";", null);
            return;
        }
        if (reflected.type() instanceof Opaque opaque && opaque.kind() == Kind.IMAGE) {
            String format = resource.format().toLowerCase(Locale.ROOT);
            if (!IMAGE_FORMATS.contains(format)) throw new IllegalArgumentException("Image " + resource.id() + " has format '" + resource.format() + "', which GLSL images cannot use");
            this.line("layout(" + format + (binding == null ? "" : ", " + binding) + ") " + memoryQualifier(reflected.access()) + "uniform " + opaque.name() + " " + name + ";", null);
            return;
        }
        this.line((binding == null ? "" : "layout(" + binding + ") ") + "uniform " + this.declaration(reflected.type(), name) + ";", null);
    }

    private String bindingQualifier(int binding) {
        if (this.target.isVulkan) return "set = 0, binding = " + binding;
        return this.target.hasBindingQualifiers() ? "binding = " + binding : null;
    }

    private static String memoryQualifier(Access access) {
        if (access == Access.READ) return "readonly ";
        if (access == Access.WRITE) return "writeonly ";
        return "";
    }

    private static String blockInstance(String blockName) {
        return AvelShaderNames.GENERATED_PREFIX + blockName;
    }

    private void hostUniforms(boolean isAlphaTested) {
        for (AvelShaderReflection.HostBlock read : this.reflection.hostBlocks()) {
            String binding = this.bindingQualifier(read.binding());
            this.line("layout(std140" + (binding == null ? "" : ", " + binding) + ") uniform " + read.block().name() + " {", null);
            this.indent++;
            for (String member : read.block().declarations()) this.line(member + ";", null);
            this.indent--;
            this.line(read.block().instance() == null ? "};" : "} " + read.block().instance() + ";", null);
        }
        Set<String> externs = new HashSet<>();
        for (Resource resource : this.shader.resources()) {
            if (resource.isExtern()) externs.add(resource.id().toString());
        }
        for (AvelShaderReflection.Uniform uniform : this.reflection.uniforms()) {
            if (this.blockReads.containsKey(uniform.source())) continue;
            if (externs.contains(uniform.source())) {
                this.line("uniform " + this.declaration(uniform.type(), uniform.name()) + ";", null);
                continue;
            }
            String value = uniform.source().equals(AvelShaderStageBuiltins.ALPHA_TESTED) ? String.valueOf(isAlphaTested) : uniform.type() + "(0)";
            this.line("const " + this.declaration(uniform.type(), uniform.name()) + " = " + value + ";", null);
        }
    }

    private void members(List<AvelShaderType.Field> fields) {
        this.indent++;
        for (AvelShaderType.Field field : fields) this.line(this.declaration(field.type(), field.name()) + ";", null);
        this.indent--;
    }

    private void interpolant(AvelShaderReflection.Interpolant interpolant, String direction, boolean isStageArrayed) {
        StringBuilder declaration = new StringBuilder();
        if (this.target.hasInterpolantLocations()) declaration.append("layout(location = ").append(interpolant.location()).append(") ");
        if (interpolant.isPatch()) declaration.append("patch ");
        if (interpolant.interpolation() == Interpolation.FLAT) declaration.append("flat ");
        if (interpolant.interpolation() == Interpolation.NO_PERSPECTIVE) declaration.append("noperspective ");
        AvelShaderType type = isStageArrayed && !interpolant.isPatch() ? new Array(interpolant.type(), 0) : interpolant.type();
        declaration.append(direction).append(' ').append(this.declaration(type, interpolant.name())).append(';');
        this.line(declaration.toString(), null);
    }

    private void function(Function function, String name) {
        if (function.body() == null) return;
        this.beginFunction();
        /* Values forwarded from the vertex stage are read wherever the fragment stage read the input they stand for. */
        for (Interpolant input : this.shader.entry().inputs()) {
            if (input.local().slot() < 0) this.localNames.put(input.local().slot(), this.generatedNames.apply(AvelShaderBuiltins.interpolantName(input.local().name())));
        }
        List<String> parameters = new ArrayList<>();
        for (Local parameter : function.parameters()) {
            String parameterName = this.names.allocate(parameter.name());
            this.localNames.put(parameter.slot(), parameterName);
            parameters.add(qualifier(parameter) + this.declaration(parameter.type(), parameterName));
        }
        this.line(this.typeName(function.returnType()) + " " + name + "(" + String.join(", ", parameters) + ") {", function.location());
        this.body(function.body());
        this.line("}", null);
    }

    private void main(Entry entry, String function) {
        this.beginFunction();
        for (Interpolant input : entry.inputs()) this.localNames.put(input.local().slot(), this.generatedNames.apply(AvelShaderBuiltins.interpolantName(input.local().name())));
        Set<Integer> outputs = new HashSet<>();
        for (Interpolant output : entry.outputs()) {
            this.localNames.put(output.local().slot(), this.generatedNames.apply(AvelShaderBuiltins.interpolantName(output.local().name())));
            outputs.add(output.local().slot());
        }
        this.outputSlots = outputs;
        String init = this.shader.hostCode().init();
        String finish = this.shader.hostCode().finish();
        this.line("void " + (finish == null ? function : AvelShaderHostCode.ENTRY) + "() {", entry.main().location());
        if (init != null && finish == null) this.line(INDENT + init + "();", null);
        this.body(entry.main().body());
        this.line("}", null);
        this.outputSlots = Set.of();
        if (finish == null) return;
        /* The entry may return early; the finish still runs on what it wrote. */
        this.line("void " + function + "() {", null);
        if (init != null) this.line(INDENT + init + "();", null);
        this.line(INDENT + AvelShaderHostCode.ENTRY + "();", null);
        this.line(INDENT + finish + "();", null);
        this.line("}", null);
    }

    private void beginFunction() {
        this.names = new AvelShaderNames();
        for (String name : this.globalNames) this.names.reserve(name);
        this.localNames = new HashMap<>();
    }

    private static String qualifier(Local local) {
        switch (local.qualifier()) {
            case CONST:
                return "const ";
            case IN:
                return "in ";
            case OUT:
                return "out ";
            case INOUT:
                return "inout ";
            default:
                return "";
        }
    }

    private void body(Statement statement) {
        this.indent++;
        if (statement instanceof Block block) {
            for (Statement child : block.statements()) child.accept(this.statements);
        } else {
            statement.accept(this.statements);
        }
        this.indent--;
    }

    private void line(String code, AvelShaderLocation location) {
        for (int i = 0; i < this.indent; i++) this.text.append(INDENT);
        this.text.append(code).append('\n');
        this.lines.add(location);
    }

    /** Returns a declarator: the base type, the name, then array dimensions outermost first ({@code float name[2][3]}). */
    private String declaration(AvelShaderType type, String name) {
        StringBuilder dimensions = new StringBuilder();
        AvelShaderType element = type;
        while (element instanceof Array array) {
            dimensions.append('[').append(array.isRuntimeSized() ? "" : Integer.toString(array.length())).append(']');
            element = array.element();
        }
        return this.typeName(element) + " " + name + dimensions;
    }

    private String typeName(AvelShaderType type) {
        if (type instanceof Array array) {
            StringBuilder name = new StringBuilder();
            AvelShaderType element = array;
            while (element instanceof Array dimension) {
                name.append('[').append(dimension.isRuntimeSized() ? "" : Integer.toString(dimension.length())).append(']');
                element = dimension.element();
            }
            return this.typeName(element) + name;
        }
        if (type instanceof Struct struct) return this.shader.name(struct);
        if (type instanceof AvelShaderType.Parameter parameter) throw new IllegalStateException("Type parameter " + parameter.name() + " survived linking");
        return type.toString();
    }

    private String expression(Expression expression, int precedence) {
        return wrap(expression.accept(this.expressions), precedence);
    }

    private static String wrap(Code code, int precedence) {
        return code.precedence >= precedence ? code.text : "(" + code.text + ")";
    }

    private static Code literal(Literal literal) {
        Scalar scalar = literal.type().scalar();
        String text;
        if (scalar == Scalar.BOOL) {
            text = literal.booleanValue() ? "true" : "false";
        } else if (scalar == Scalar.FLOAT) {
            text = Float.toString((float) literal.value());
        } else if (scalar == Scalar.UINT) {
            text = literal.integerValue() + "u";
        } else if (literal.integerValue() == Integer.MIN_VALUE) {
            return new Code("(-2147483647 - 1)", PRIMARY);
        } else {
            text = Long.toString(literal.integerValue());
        }
        return new Code(text, text.startsWith("-") ? PREFIX : PRIMARY);
    }

    private static int precedence(BinaryOperator operator) {
        switch (operator) {
            case MULTIPLY:
            case DIVIDE:
            case MODULO:
                return 14;
            case ADD:
            case SUBTRACT:
                return 13;
            case SHIFT_LEFT:
            case SHIFT_RIGHT:
                return 12;
            case LESS:
            case LESS_EQUAL:
            case GREATER:
            case GREATER_EQUAL:
                return 11;
            case EQUAL:
            case NOT_EQUAL:
                return 10;
            case BIT_AND:
                return 9;
            case BIT_XOR:
                return 8;
            case BIT_OR:
                return 7;
            case AND:
                return 6;
            case XOR:
                return 5;
            case OR:
                return LOGICAL_OR;
            default:
                return SEQUENCE;
        }
    }

    private String declare(Declare statement) {
        String name = this.names.allocate(statement.local().name());
        this.localNames.put(statement.local().slot(), name);
        String declaration = this.declaration(statement.local().type(), name);
        return statement.initializer() == null ? declaration : declaration + " = " + this.expression(statement.initializer(), ASSIGNMENT);
    }

    private record Code(String text, int precedence) {
    }

    private final class ExpressionWriter implements Expression.Visitor<Code> {
        @Override
        public Code visitLiteral(Literal expression) {
            return literal(expression);
        }

        @Override
        public Code visitLocalRef(LocalRef expression) {
            String name = AvelShaderEmitter.this.localNames.get(expression.local().slot());
            if (name == null) throw new IllegalStateException("Local " + expression.local().name() + " is used before its declaration at " + expression.location());
            return new Code(name, PRIMARY);
        }

        @Override
        public Code visitGlobalRef(GlobalRef expression) {
            String blockRead = AvelShaderEmitter.this.blockReads.get(expression.id().toString());
            String name = blockRead != null ? blockRead : AvelShaderEmitter.this.shader.name(expression.id());
            Resource resource = AvelShaderEmitter.this.resources.get(expression.id());
            if (resource == null) return new Code(name, PRIMARY);
            AvelHostUniform host = AvelHostPrelude.frameUniform(resource.id().module(), resource.id().name());
            if (host != null && host.isConverted()) return new Code(host.read(name), PRIMARY);
            if (expression.age() > 0) return new Code(AvelShaderEmitter.this.reflection.resource(resource.id(), View.PREVIOUS).name(), PRIMARY);
            if (resource.kind() == ResourceKind.TARGET && !(expression.type() instanceof Opaque)) return new Code(AvelShaderBuiltins.targetOutputName(name), PRIMARY);
            if (resource.kind() == ResourceKind.UNIFORM_BLOCK || resource.kind() == ResourceKind.STORAGE_BUFFER) return new Code(blockInstance(name), PRIMARY);
            if (resource.kind() == ResourceKind.IMAGE && expression.type() instanceof Opaque opaque && opaque.kind() == Kind.SAMPLER) return new Code(AvelShaderEmitter.this.reflection.resource(resource.id(), View.SAMPLED_IMAGE).name(), PRIMARY);
            return new Code(name, PRIMARY);
        }

        @Override
        public Code visitBuiltinRef(BuiltinRef expression) {
            if (expression.name().equals(AvelShaderBuiltins.POSITION_IN) || expression.type() instanceof Array && expression.name().equals(AvelShaderBuiltins.POSITION)) {
                throw new IllegalArgumentException("Per-vertex " + expression.name() + " must be indexed at " + expression.location());
            }
            return new Code(AvelShaderEmitter.this.generatedNames.apply(AvelShaderBuiltins.of(expression.name()).glslName(AvelShaderEmitter.this.target)), PRIMARY);
        }

        @Override
        public Code visitUnary(Unary expression) {
            if (expression.operator().isPostfix()) return new Code(AvelShaderEmitter.this.expression(expression.operand(), POSTFIX) + expression.operator().symbol, POSTFIX);
            String operand = AvelShaderEmitter.this.expression(expression.operand(), PREFIX);
            boolean merges = operand.startsWith("-") && expression.operator().symbol.startsWith("-") || operand.startsWith("+") && expression.operator().symbol.startsWith("+");
            return new Code(expression.operator().symbol + (merges ? "(" + operand + ")" : operand), PREFIX);
        }

        @Override
        public Code visitBinary(Binary expression) {
            int precedence = precedence(expression.operator());
            String left = AvelShaderEmitter.this.expression(expression.left(), precedence);
            String right = AvelShaderEmitter.this.expression(expression.right(), precedence + 1);
            String operator = expression.operator().symbol;
            return new Code(precedence == SEQUENCE ? left + ", " + right : left + " " + operator + " " + right, precedence);
        }

        @Override
        public Code visitAssign(Assign expression) {
            String target = AvelShaderEmitter.this.expression(expression.target(), POSTFIX);
            String operator = expression.operator() == null ? "=" : expression.operator().symbol + "=";
            return new Code(target + " " + operator + " " + AvelShaderEmitter.this.expression(expression.value(), ASSIGNMENT), ASSIGNMENT);
        }

        @Override
        public Code visitConditional(Conditional expression) {
            String condition = AvelShaderEmitter.this.expression(expression.condition(), LOGICAL_OR);
            String whenTrue = AvelShaderEmitter.this.expression(expression.whenTrue(), ASSIGNMENT);
            String whenFalse = AvelShaderEmitter.this.expression(expression.whenFalse(), ASSIGNMENT);
            return new Code(condition + " ? " + whenTrue + " : " + whenFalse, CONDITIONAL);
        }

        @Override
        public Code visitCall(Call expression) {
            return new Code(AvelShaderEmitter.this.shader.name(expression.function()) + this.arguments(expression.arguments()), POSTFIX);
        }

        @Override
        public Code visitBuiltinCall(BuiltinCall expression) {
            List<Expression> arguments = expression.arguments();
            if (expression.name().equals("length") && arguments.size() == 1 && arguments.get(0).type() instanceof Array) {
                return new Code(AvelShaderEmitter.this.expression(arguments.get(0), POSTFIX) + ".length()", POSTFIX);
            }
            return new Code(expression.name() + this.arguments(arguments), POSTFIX);
        }

        @Override
        public Code visitConstruct(Construct expression) {
            return new Code(AvelShaderEmitter.this.typeName(expression.type()) + this.arguments(expression.arguments()), POSTFIX);
        }

        @Override
        public Code visitConvert(Convert expression) {
            return new Code(AvelShaderEmitter.this.typeName(expression.type()) + "(" + AvelShaderEmitter.this.expression(expression.value(), ASSIGNMENT) + ")", POSTFIX);
        }

        @Override
        public Code visitIndex(Index expression) {
            String index = AvelShaderEmitter.this.expression(expression.index(), SEQUENCE);
            if (expression.base() instanceof BuiltinRef builtin && builtin.name().equals(AvelShaderBuiltins.POSITION_IN)) return new Code("gl_in[" + index + "].gl_Position", POSTFIX);
            if (expression.base() instanceof BuiltinRef builtin && builtin.name().equals(AvelShaderBuiltins.POSITION) && builtin.type() instanceof Array) {
                return new Code("gl_out[" + index + "].gl_Position", POSTFIX);
            }
            return new Code(AvelShaderEmitter.this.expression(expression.base(), POSTFIX) + "[" + index + "]", POSTFIX);
        }

        @Override
        public Code visitField(Field expression) {
            return new Code(AvelShaderEmitter.this.expression(expression.base(), POSTFIX) + "." + expression.name(), POSTFIX);
        }

        /* GLSL below 4.20 has no scalar swizzles, so a swizzle of a scalar becomes the scalar or a vector constructor. */
        @Override
        public Code visitSwizzle(Swizzle expression) {
            if (expression.base().type() instanceof Numeric numeric && numeric.isScalar()) {
                Code base = expression.base().accept(this);
                if (expression.components().length() == 1) return base;
                return new Code(expression.type() + "(" + base.text + ")", POSTFIX);
            }
            return new Code(AvelShaderEmitter.this.expression(expression.base(), POSTFIX) + "." + expression.components(), POSTFIX);
        }

        private String arguments(List<Expression> arguments) {
            List<String> texts = new ArrayList<>(arguments.size());
            for (Expression argument : arguments) texts.add(AvelShaderEmitter.this.expression(argument, ASSIGNMENT));
            return "(" + String.join(", ", texts) + ")";
        }
    }

    private final class StatementWriter implements Statement.Visitor<Void> {
        @Override
        public Void visitBlock(Block statement) {
            AvelShaderEmitter.this.line("{", statement.location());
            AvelShaderEmitter.this.body(statement);
            AvelShaderEmitter.this.line("}", statement.location());
            return null;
        }

        /* An entry output is a stage global, so its declaration in main becomes an assignment. */
        @Override
        public Void visitDeclare(Declare statement) {
            if (AvelShaderEmitter.this.outputSlots.contains(statement.local().slot())) {
                if (statement.initializer() == null) return null;
                String name = AvelShaderEmitter.this.localNames.get(statement.local().slot());
                AvelShaderEmitter.this.line(name + " = " + AvelShaderEmitter.this.expression(statement.initializer(), ASSIGNMENT) + ";", statement.location());
                return null;
            }
            AvelShaderEmitter.this.line(AvelShaderEmitter.this.declare(statement) + ";", statement.location());
            return null;
        }

        @Override
        public Void visitEvaluate(Evaluate statement) {
            AvelShaderEmitter.this.line(AvelShaderEmitter.this.expression(statement.expression(), SEQUENCE) + ";", statement.location());
            return null;
        }

        @Override
        public Void visitIf(If statement) {
            AvelShaderEmitter.this.line("if (" + AvelShaderEmitter.this.expression(statement.condition(), SEQUENCE) + ") {", statement.location());
            AvelShaderEmitter.this.body(statement.then());
            Statement otherwise = statement.otherwise();
            while (otherwise instanceof If chained) {
                AvelShaderEmitter.this.line("} else if (" + AvelShaderEmitter.this.expression(chained.condition(), SEQUENCE) + ") {", chained.location());
                AvelShaderEmitter.this.body(chained.then());
                otherwise = chained.otherwise();
            }
            if (otherwise != null) {
                AvelShaderEmitter.this.line("} else {", otherwise.location());
                AvelShaderEmitter.this.body(otherwise);
            }
            AvelShaderEmitter.this.line("}", statement.location());
            return null;
        }

        /* A GLSL for header holds one init statement, so several go into an enclosing block before the loop. */
        @Override
        public Void visitFor(For statement) {
            boolean isWrapped = statement.init().size() > 1;
            String init = "";
            if (isWrapped) {
                AvelShaderEmitter.this.line("{", statement.location());
                AvelShaderEmitter.this.indent++;
                for (Statement child : statement.init()) child.accept(this);
            } else if (!statement.init().isEmpty()) {
                Statement only = statement.init().get(0);
                if (only instanceof Declare declare) init = AvelShaderEmitter.this.declare(declare);
                else init = AvelShaderEmitter.this.expression(((Evaluate) only).expression(), SEQUENCE);
            }
            String condition = statement.condition() == null ? "" : " " + AvelShaderEmitter.this.expression(statement.condition(), SEQUENCE);
            String update = statement.update() == null ? "" : " " + AvelShaderEmitter.this.expression(statement.update(), SEQUENCE);
            AvelShaderEmitter.this.line("for (" + init + ";" + condition + ";" + update + ") {", statement.location());
            AvelShaderEmitter.this.body(statement.body());
            AvelShaderEmitter.this.line("}", statement.location());
            if (isWrapped) {
                AvelShaderEmitter.this.indent--;
                AvelShaderEmitter.this.line("}", statement.location());
            }
            return null;
        }

        @Override
        public Void visitWhile(While statement) {
            AvelShaderEmitter.this.line("while (" + AvelShaderEmitter.this.expression(statement.condition(), SEQUENCE) + ") {", statement.location());
            AvelShaderEmitter.this.body(statement.body());
            AvelShaderEmitter.this.line("}", statement.location());
            return null;
        }

        @Override
        public Void visitDoWhile(DoWhile statement) {
            AvelShaderEmitter.this.line("do {", statement.location());
            AvelShaderEmitter.this.body(statement.body());
            AvelShaderEmitter.this.line("} while (" + AvelShaderEmitter.this.expression(statement.condition(), SEQUENCE) + ");", statement.location());
            return null;
        }

        @Override
        public Void visitSwitch(Switch statement) {
            AvelShaderEmitter.this.line("switch (" + AvelShaderEmitter.this.expression(statement.selector(), SEQUENCE) + ") {", statement.location());
            AvelShaderEmitter.this.indent++;
            for (Case group : statement.cases()) {
                for (Literal label : group.labels()) AvelShaderEmitter.this.line("case " + literal(label).text + ":", label.location());
                if (group.isDefault()) AvelShaderEmitter.this.line("default:", statement.location());
                AvelShaderEmitter.this.indent++;
                for (Statement child : group.statements()) child.accept(this);
                AvelShaderEmitter.this.indent--;
            }
            AvelShaderEmitter.this.indent--;
            AvelShaderEmitter.this.line("}", statement.location());
            return null;
        }

        @Override
        public Void visitReturn(Return statement) {
            String value = statement.value() == null ? "" : " " + AvelShaderEmitter.this.expression(statement.value(), SEQUENCE);
            AvelShaderEmitter.this.line("return" + value + ";", statement.location());
            return null;
        }

        @Override
        public Void visitDiscard(Discard statement) {
            AvelShaderEmitter.this.line("discard;", statement.location());
            return null;
        }

        @Override
        public Void visitBreak(Break statement) {
            AvelShaderEmitter.this.line("break;", statement.location());
            return null;
        }

        @Override
        public Void visitContinue(Continue statement) {
            AvelShaderEmitter.this.line("continue;", statement.location());
            return null;
        }
    }
}
