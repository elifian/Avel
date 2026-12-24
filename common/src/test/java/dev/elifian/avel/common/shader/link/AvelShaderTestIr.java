package dev.elifian.avel.common.shader.link;

import dev.elifian.avel.common.graph.AvelGraphBlend;
import dev.elifian.avel.common.graph.AvelGraphClear;
import dev.elifian.avel.common.graph.AvelGraphDepthTest;
import dev.elifian.avel.common.graph.AvelGraphViewport;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Assign;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Binary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Block;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinCall;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Call;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Conditional;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Constant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.CoreShader;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Declare;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Evaluate;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Field;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Function;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.If;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Index;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Layer;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerBlend;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFill;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerPlace;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Menu;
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
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Unary;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Builds checked IR by hand for backend tests, in the shape the front end produces. */
public final class AvelShaderTestIr {
    public static final String FILE = "test.avsl";
    public static final AvelShaderLocation AT = at(1);
    public static final Numeric FLOAT = Numeric.scalar(Scalar.FLOAT);
    public static final Numeric INT = Numeric.scalar(Scalar.INT);
    public static final Numeric UINT = Numeric.scalar(Scalar.UINT);
    public static final Numeric BOOL = Numeric.scalar(Scalar.BOOL);
    public static final Numeric VEC2 = Numeric.vector(Scalar.FLOAT, 2);
    public static final Numeric VEC3 = Numeric.vector(Scalar.FLOAT, 3);
    public static final Numeric VEC4 = Numeric.vector(Scalar.FLOAT, 4);

    private AvelShaderTestIr() {
    }

    public static AvelShaderLocation at(int line) {
        return new AvelShaderLocation(FILE, line);
    }

    public static Literal number(double value) {
        return new Literal(FLOAT, value, AT);
    }

    public static Literal integer(long value) {
        return new Literal(INT, value, AT);
    }

    public static Literal bool(boolean value) {
        return new Literal(BOOL, value ? 1 : 0, AT);
    }

    public static Literal unsigned(long value) {
        return new Literal(UINT, value, AT);
    }

    public static Construct construct(AvelShaderType type, Expression... arguments) {
        return new Construct(type, List.of(arguments), AT);
    }

    public static Unary unary(UnaryOperator operator, Expression operand) {
        return new Unary(operator, operand, operand.type(), AT);
    }

    public static Conditional conditional(Expression condition, Expression whenTrue, Expression whenFalse) {
        return new Conditional(condition, whenTrue, whenFalse, whenTrue.type(), AT);
    }

    public static Assign compound(BinaryOperator operator, Expression target, Expression value) {
        return new Assign(operator, target, value, target.type(), AT);
    }

    public static Local local(int slot, String name, AvelShaderType type) {
        return new Local(slot, name, type, Qualifier.NONE);
    }

    public static Local parameter(int slot, String name, AvelShaderType type, Qualifier qualifier) {
        return new Local(slot, name, type, qualifier);
    }

    public static LocalRef ref(Local local) {
        return new LocalRef(local, AT);
    }

    public static GlobalRef global(SymbolId id, AvelShaderType type) {
        return new GlobalRef(id, type, 0, AT);
    }

    public static BuiltinRef builtin(String name, AvelShaderType type) {
        return new BuiltinRef(name, type, AT);
    }

    public static Binary binary(BinaryOperator operator, Expression left, Expression right, AvelShaderType type) {
        return new Binary(operator, left, right, type, AT);
    }

    public static Assign assign(Expression target, Expression value) {
        return new Assign(null, target, value, target.type(), AT);
    }

    public static Call call(Function function, Expression... arguments) {
        return new Call(function.id(), List.of(), List.of(arguments), function.returnType(), AT);
    }

    public static BuiltinCall builtinCall(String name, AvelShaderType type, Expression... arguments) {
        return new BuiltinCall(name, List.of(arguments), type, AT);
    }

    public static Field field(Expression base, String name, AvelShaderType type) {
        return new Field(base, name, type, AT);
    }

    public static Index index(Expression base, Expression index, AvelShaderType type) {
        return new Index(base, index, type, AT);
    }

    public static Swizzle swizzle(Expression base, String components, AvelShaderType type) {
        return new Swizzle(base, components, type, AT);
    }

    public static Evaluate evaluate(Expression expression) {
        return new Evaluate(expression, AT);
    }

    public static Evaluate evaluate(Expression expression, int line) {
        return new Evaluate(expression, at(line));
    }

    public static Declare declare(Local local, Expression initializer) {
        return new Declare(local, initializer, AT);
    }

    public static Return ret(Expression value) {
        return new Return(value, AT);
    }

    public static If branch(Expression condition, Statement then, Statement otherwise) {
        return new If(condition, then, otherwise, AT);
    }

    public static Block block(Statement... statements) {
        return new Block(List.of(statements), AT);
    }

    public static Function function(String module, String name, AvelShaderType returnType, List<Local> parameters, Statement... body) {
        return generic(module, name, List.of(), returnType, parameters, body);
    }

    public static Function generic(String module, String name, List<AvelShaderType.Parameter> typeParameters, AvelShaderType returnType, List<Local> parameters, Statement... body) {
        return new Function(functionId(module, name, typeParameters, parameters), name, typeParameters, parameters, returnType, block(body), AT);
    }

    /** The front end's function id: the plain name and the parameter types without {@code this}, type parameters as {@code #index}. */
    public static SymbolId functionId(String module, String name, List<AvelShaderType.Parameter> typeParameters, List<Local> parameters) {
        List<String> types = new ArrayList<>();
        for (Local parameter : parameters) {
            if (!parameter.name().equals("this")) types.add(signatureName(parameter.type(), typeParameters));
        }
        return new SymbolId(module, name + "(" + String.join(",", types) + ")");
    }

    private static String signatureName(AvelShaderType type, List<AvelShaderType.Parameter> typeParameters) {
        if (type instanceof AvelShaderType.Parameter parameter) return "#" + typeParameters.indexOf(parameter);
        if (type instanceof AvelShaderType.Array array) return signatureName(array.element(), typeParameters) + "[" + (array.isRuntimeSized() ? "" : array.length()) + "]";
        return type.toString();
    }

    public static Function main(String module, Statement... body) {
        return function(module, "main", AvelShaderType.VOID, List.of(), body);
    }

    public static Function main(String module, List<Statement> body) {
        return main(module, body.toArray(new Statement[0]));
    }

    public static Interpolant interpolant(Local local) {
        return new Interpolant(local, Interpolation.SMOOTH, false);
    }

    public static Entry entry(String name, Stage stage, List<Interpolant> inputs, List<Interpolant> outputs, List<Output> targets, Function main) {
        int[] localSize = stage == Stage.COMPUTE ? new int[] {8, 8, 1} : new int[0];
        return new Entry(name, stage, inputs, outputs, targets, localSize, main, List.of());
    }

    public static Option option(String module, String name, Literal defaultValue, boolean isLive, Literal... values) {
        return new Option(new SymbolId(module, name), defaultValue.type(), defaultValue, List.of(values), isLive, false, null, AT);
    }

    public static Resource resource(String module, String name, ResourceKind kind, AvelShaderType type, String format) {
        return new Resource(new SymbolId(module, name), kind, type, format, List.of(), AvelGraphClear.DONT_CARE, false, false, 0, "", null, false, List.of(), AT);
    }

    public static Struct struct(String module, String name, AvelShaderType.Field... fields) {
        return new Struct(module, name, List.of(fields), List.of());
    }

    public static AvelShaderType.Field member(String name, AvelShaderType type) {
        return new AvelShaderType.Field(name, type);
    }

    public static ModuleBuilder module(String name) {
        return new ModuleBuilder(name);
    }

    public static final class ModuleBuilder {
        private final String name;
        private final List<Struct> structs = new ArrayList<>();
        private final List<Interface> interfaces = new ArrayList<>();
        private final List<Constant> constants = new ArrayList<>();
        private final List<Option> options = new ArrayList<>();
        private final List<Resource> resources = new ArrayList<>();
        private final List<Function> functions = new ArrayList<>();
        private final List<Entry> entries = new ArrayList<>();

        private ModuleBuilder(String name) {
            this.name = name;
        }

        public ModuleBuilder structs(Struct... structs) {
            this.structs.addAll(Arrays.asList(structs));
            return this;
        }

        public ModuleBuilder interfaces(Interface... interfaces) {
            this.interfaces.addAll(Arrays.asList(interfaces));
            return this;
        }

        public ModuleBuilder constants(Constant... constants) {
            this.constants.addAll(Arrays.asList(constants));
            return this;
        }

        public ModuleBuilder options(Option... options) {
            this.options.addAll(Arrays.asList(options));
            return this;
        }

        public ModuleBuilder resources(Resource... resources) {
            this.resources.addAll(Arrays.asList(resources));
            return this;
        }

        public ModuleBuilder functions(Function... functions) {
            this.functions.addAll(Arrays.asList(functions));
            return this;
        }

        public ModuleBuilder entries(Entry... entries) {
            this.entries.addAll(Arrays.asList(entries));
            return this;
        }

        /**
         * Entries named {@code block/name/stage} share one block, chosen by the prefix as the front end writes it; a pass
         * without a vertex entry is fullscreen.
         */
        public AvelShaderModule build() {
            Map<String, List<Entry>> grouped = new LinkedHashMap<>();
            for (Entry entry : this.entries) grouped.computeIfAbsent(entry.name().substring(0, entry.name().lastIndexOf('/')), key -> new ArrayList<>()).add(entry);
            List<Pass> passes = new ArrayList<>();
            List<Layer> layers = new ArrayList<>();
            List<CoreShader> shaders = new ArrayList<>();
            grouped.forEach((name, members) -> {
                List<String> entryNames = members.stream().map(Entry::name).toList();
                if (name.startsWith("layer/")) layers.add(new Layer(name, entryNames, new LayerFill.Code(), LayerPlace.BACKGROUND, LayerBlend.ALPHA, 1.0f, List.of(), AT));
                else if (name.equals("shader")) shaders.add(new CoreShader(entryNames, List.of(), AT));
                else passes.add(pass(name, members));
            });
            return new AvelShaderModule(this.name, "hash-" + this.name, List.of(), this.structs, this.interfaces, this.constants, this.options, List.of(), List.of(), this.resources, this.functions, this.entries, passes, layers, shaders, List.of(), Menu.EMPTY);
        }

        private static Pass pass(String name, List<Entry> members) {
            boolean isScene = members.stream().anyMatch(entry -> entry.stage() == Stage.VERTEX);
            boolean isCompute = members.stream().anyMatch(entry -> entry.stage() == Stage.COMPUTE);
            PassKind kind = isCompute ? PassKind.COMPUTE : isScene ? PassKind.SCENE : PassKind.FULLSCREEN;
            AvelGraphDepthTest depthTest = isScene ? AvelGraphDepthTest.HOST : AvelGraphDepthTest.OFF;
            return new Pass(name, kind, null, members.stream().map(Entry::name).toList(), Set.of(), false, "main", null, false, AvelGraphViewport.FULL, AvelGraphBlend.OFF, Map.of(), depthTest, List.of(), false, AT);
        }
    }
}
