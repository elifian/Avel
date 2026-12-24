package dev.elifian.avel.common.shader.check;

import dev.elifian.avel.common.shader.check.AvelShaderBuiltins.Signature;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.AliasSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.ConstantSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.DimensionSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.FunctionSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.InterfaceSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.MaterialSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.MemberSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.OptionSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.ResourceSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.Symbol;
import dev.elifian.avel.common.shader.check.AvelShaderChecker.TypeSymbol;
import dev.elifian.avel.common.shader.check.AvelShaderExports.Footprint;
import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins.Block;
import dev.elifian.avel.common.shader.check.AvelShaderStageBuiltins.Builtin;
import dev.elifian.avel.common.shader.ir.AvelShaderIr;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinCall;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.BuiltinRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Construct;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Convert;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Entry;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Expression;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.GlobalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interface;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolant;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Interpolation;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Literal;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Local;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LocalRef;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Output;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Qualifier;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Requirement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Resource;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.ResourceKind;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Stage;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.Statement;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.SymbolId;
import dev.elifian.avel.common.shader.syntax.AvelShaderLocation;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax;
import dev.elifian.avel.common.shader.syntax.AvelShaderSyntax.TypeRef;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Kind;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Opaque;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import dev.elifian.avel.common.shader.type.AvelShaderType.Struct;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * Checks the code of one function, one stage entry, or one constant expression and lowers it to typed IR, recording what
 * the code reaches. An error is reported and aborts only the statement it is in.
 */
final class AvelShaderBodyChecker {
    /** The stage an entry runs in, inside {@code block}, with the built-ins it may use. */
    record StageContext(Stage stage, Block block, Map<String, Builtin> builtins) {
    }

    private enum Mode { CONSTANT, FUNCTION, ENTRY }

    private static final class CheckError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private CheckError() {
            super(null, null, false, false);
        }
    }

    private record Candidate(Object source, List<AvelShaderType> parameters, List<Qualifier> qualifiers, AvelShaderType returnType, String description) {
    }

    private record Chosen(Candidate candidate, List<AvelShaderType> parameters, AvelShaderType returnType, Map<String, AvelShaderType> bindings, int[] costs) {
    }

    private record Operands(Expression left, Expression right, AvelShaderType type) {
    }

    private static final List<String> SWIZZLE_SETS = List.of("xyzw", "rgba", "stpq");
    private static final Set<String> INTERPOLATION_QUALIFIERS = Set.of("flat", "smooth", "noperspective", "patch");

    private final AvelShaderChecker module;
    private final Mode mode;
    private final StageContext stage;
    private final String entryName;
    private final AvelShaderExports.Function signature;
    private final Map<String, AvelShaderType> typeParameters = new HashMap<>();
    private final Deque<Map<String, Local>> scopes = new ArrayDeque<>();
    private final Set<Local> readOnly = new HashSet<>();
    private final Map<Local, Expression> constantLocals = new HashMap<>();
    private final Map<SymbolId, Resource> targets = new LinkedHashMap<>();
    private final Set<String> builtins = new TreeSet<>();
    private final Set<String> builtinWrites = new TreeSet<>();
    private final Set<String> operations = new TreeSet<>();
    private final Map<String, AvelShaderExports.Function> calls = new LinkedHashMap<>();
    private List<Interpolant> outputs;
    private Local self;
    private int nextSlot;
    private int loopDepth;
    private int switchDepth;
    private int problems;

    private AvelShaderBodyChecker(AvelShaderChecker module, Mode mode, StageContext stage, String entryName, AvelShaderExports.Function signature) {
        this.module = module;
        this.mode = mode;
        this.stage = stage;
        this.entryName = entryName;
        this.signature = signature;
        if (signature != null) {
            for (AvelShaderType.Parameter parameter : signature.typeParameters()) this.typeParameters.put(parameter.name(), parameter);
        }
    }

    static AvelShaderBodyChecker constant(AvelShaderChecker module) {
        return new AvelShaderBodyChecker(module, Mode.CONSTANT, null, null, null);
    }

    static AvelShaderBodyChecker function(AvelShaderChecker module, AvelShaderExports.Function signature) {
        return new AvelShaderBodyChecker(module, Mode.FUNCTION, null, null, signature);
    }

    static AvelShaderBodyChecker entry(AvelShaderChecker module, StageContext stage, String entryName) {
        return new AvelShaderBodyChecker(module, Mode.ENTRY, stage, entryName, null);
    }

    AvelShaderConstants.Lookup lookup() {
        return new AvelShaderConstants.Lookup() {
            @Override
            public Expression global(SymbolId id) {
                return AvelShaderBodyChecker.this.module.constantValue(id);
            }

            @Override
            public Expression local(Local local) {
                return AvelShaderBodyChecker.this.constantLocals.get(local);
            }
        };
    }

    /** Checks a constant initializer, converted to {@code target} when it is not null; null after reporting an error. */
    Expression constantInitializer(AvelShaderSyntax.Expression syntax, AvelShaderType target) {
        try {
            Expression value = this.expression(syntax);
            return target == null ? value : this.convert(value, target, syntax.location());
        } catch (CheckError error) {
            return null;
        }
    }

    /** Checks a {@code when(...)} condition over options and constants; null after reporting an error. */
    Expression condition(AvelShaderSyntax.Expression syntax) {
        try {
            return this.booleanCondition(syntax);
        } catch (CheckError error) {
            return null;
        }
    }

    List<AvelShaderExports.Function> calls() {
        return List.copyOf(this.calls.values());
    }

    Footprint directFootprint() {
        return AvelShaderChecker.union(List.of(new Footprint(List.copyOf(this.builtins), List.copyOf(this.builtinWrites), List.copyOf(this.operations), List.copyOf(this.targets.values()))));
    }

    AvelShaderIr.Function function(AvelShaderSyntax.Function syntax) {
        Map<String, Local> parameters = new HashMap<>();
        for (Local parameter : this.signature.parameters()) {
            parameters.put(parameter.name(), parameter);
            if (parameter.name().equals("this")) {
                this.self = parameter;
                this.readOnly.add(parameter);
            }
        }
        this.nextSlot = this.signature.parameters().size();
        AvelShaderIr.Block body = this.block(syntax.body(), parameters);
        if (this.problems == 0 && !(this.signature.returnType() instanceof AvelShaderType.Void) && !alwaysReturns(body.statements())) {
            this.report(syntax.location(), "function " + syntax.name() + " can end without returning a " + this.signature.returnType());
        }
        return new AvelShaderIr.Function(this.signature.id(), AvelShaderChecker.plainName(this.signature.id().name()), this.signature.typeParameters(), this.signature.parameters(), this.signature.returnType(), body, syntax.location());
    }

    Entry entry(AvelShaderSyntax.StageBlock block, List<Interpolant> inputs, int[] localSize, List<String> layout) {
        boolean hasOutputs = this.stage.stage() != Stage.FRAGMENT && this.stage.stage() != Stage.COMPUTE;
        this.outputs = hasOutputs ? new ArrayList<>() : null;
        Map<String, Local> inputScope = new HashMap<>();
        for (Interpolant input : inputs) {
            inputScope.put(input.local().name(), input.local());
            this.readOnly.add(input.local());
        }
        this.nextSlot = inputs.size();
        this.scopes.push(inputScope);
        this.scopes.push(new HashMap<>());
        List<Statement> statements = new ArrayList<>();
        for (AvelShaderSyntax.Statement statement : block.body().statements()) {
            try {
                if (statement instanceof AvelShaderSyntax.VariableDeclaration declaration) this.declaration(declaration, statements, true);
                else this.statement(statement, statements);
            } catch (CheckError error) {
                continue;
            }
        }
        AvelShaderIr.Block body = new AvelShaderIr.Block(List.copyOf(statements), block.body().location());
        AvelShaderIr.Function main = new AvelShaderIr.Function(new SymbolId(this.module.module(), this.entryName), this.entryName, List.of(), List.of(), AvelShaderType.VOID, body, block.location());
        List<Output> targetOutputs = new ArrayList<>();
        for (Resource target : this.targets.values()) targetOutputs.add(new Output(target.id(), outputType(target), targetOutputs.size()));
        List<Interpolant> declaredOutputs = this.outputs == null ? List.of() : List.copyOf(this.outputs);
        return new Entry(this.entryName, this.stage.stage(), List.copyOf(inputs), declaredOutputs, List.copyOf(targetOutputs), localSize, main, List.copyOf(layout));
    }

    /** The value a fragment entry writes to a target: four components of the format's sampled scalar. */
    static Numeric outputType(Resource target) {
        return Numeric.vector(AvelShaderTypes.formatScalar(target.format()), 4);
    }

    // Statements.

    private AvelShaderIr.Block block(AvelShaderSyntax.Block syntax) {
        return this.block(syntax, new HashMap<>());
    }

    /* A function body shares its outer scope with the parameters, as GLSL says; drivers disagree on accepting a redeclaration. */
    private AvelShaderIr.Block block(AvelShaderSyntax.Block syntax, Map<String, Local> scope) {
        this.scopes.push(scope);
        List<Statement> statements = new ArrayList<>();
        for (AvelShaderSyntax.Statement statement : syntax.statements()) {
            try {
                this.statement(statement, statements);
            } catch (CheckError error) {
                continue;
            }
        }
        this.scopes.pop();
        return new AvelShaderIr.Block(List.copyOf(statements), syntax.location());
    }

    /* A nested statement body; a lone declaration there gets its own scope. */
    private Statement nested(AvelShaderSyntax.Statement syntax) {
        if (syntax instanceof AvelShaderSyntax.Block block) return this.block(block);
        this.scopes.push(new HashMap<>());
        List<Statement> statements = new ArrayList<>();
        try {
            this.statement(syntax, statements);
        } catch (CheckError error) {
            statements.clear();
        } finally {
            this.scopes.pop();
        }
        return statements.size() == 1 ? statements.get(0) : new AvelShaderIr.Block(List.copyOf(statements), syntax.location());
    }

    private void statement(AvelShaderSyntax.Statement syntax, List<Statement> out) {
        AvelShaderLocation location = syntax.location();
        if (syntax instanceof AvelShaderSyntax.Block block) {
            out.add(this.block(block));
        } else if (syntax instanceof AvelShaderSyntax.VariableDeclaration declaration) {
            this.declaration(declaration, out, false);
        } else if (syntax instanceof AvelShaderSyntax.ExpressionStatement statement) {
            out.add(new AvelShaderIr.Evaluate(this.expression(statement.expression()), location));
        } else if (syntax instanceof AvelShaderSyntax.If statement) {
            Expression condition = this.guarded(() -> this.booleanCondition(statement.condition()));
            Statement then = this.nested(statement.then());
            Statement otherwise = statement.otherwise() == null ? null : this.nested(statement.otherwise());
            if (condition == null) throw new CheckError();
            out.add(new AvelShaderIr.If(condition, then, otherwise, location));
        } else if (syntax instanceof AvelShaderSyntax.For statement) {
            out.add(this.forStatement(statement));
        } else if (syntax instanceof AvelShaderSyntax.While statement) {
            Expression condition = this.guarded(() -> this.booleanCondition(statement.condition()));
            this.loopDepth++;
            Statement body = this.nested(statement.body());
            this.loopDepth--;
            if (condition == null) throw new CheckError();
            out.add(new AvelShaderIr.While(condition, body, location));
        } else if (syntax instanceof AvelShaderSyntax.DoWhile statement) {
            this.loopDepth++;
            Statement body = this.nested(statement.body());
            this.loopDepth--;
            out.add(new AvelShaderIr.DoWhile(body, this.booleanCondition(statement.condition()), location));
        } else if (syntax instanceof AvelShaderSyntax.Switch statement) {
            out.add(this.switchStatement(statement));
        } else if (syntax instanceof AvelShaderSyntax.Return statement) {
            out.add(this.returnStatement(statement));
        } else if (syntax instanceof AvelShaderSyntax.Discard) {
            this.operations.add("discard");
            if (this.mode == Mode.ENTRY && this.stage.stage() != Stage.FRAGMENT) throw this.error(location, "discard is only allowed in fragment stages");
            out.add(new AvelShaderIr.Discard(location));
        } else if (syntax instanceof AvelShaderSyntax.Break) {
            if (this.loopDepth == 0 && this.switchDepth == 0) throw this.error(location, "break outside of a loop or switch");
            out.add(new AvelShaderIr.Break(location));
        } else {
            if (this.loopDepth == 0) throw this.error(location, "continue outside of a loop");
            out.add(new AvelShaderIr.Continue(location));
        }
    }

    private Expression guarded(Supplier<Expression> check) {
        try {
            return check.get();
        } catch (CheckError error) {
            return null;
        }
    }

    private Expression booleanCondition(AvelShaderSyntax.Expression syntax) {
        Expression condition = this.expression(syntax);
        if (!AvelShaderTypes.isBoolScalar(condition.type())) throw this.error(syntax.location(), "condition must be a bool, not " + condition.type());
        return condition;
    }

    private Statement forStatement(AvelShaderSyntax.For syntax) {
        this.scopes.push(new HashMap<>());
        try {
            List<Statement> init = new ArrayList<>();
            boolean isValid = true;
            if (syntax.init() != null) {
                try {
                    this.statement(syntax.init(), init);
                } catch (CheckError error) {
                    isValid = false;
                }
            }
            Expression condition = syntax.condition() == null ? null : this.guarded(() -> this.booleanCondition(syntax.condition()));
            Expression update = syntax.update() == null ? null : this.guarded(() -> this.expression(syntax.update()));
            this.loopDepth++;
            Statement body = this.nested(syntax.body());
            this.loopDepth--;
            if (!isValid || syntax.condition() != null && condition == null || syntax.update() != null && update == null) throw new CheckError();
            return new AvelShaderIr.For(List.copyOf(init), condition, update, body, syntax.location());
        } finally {
            this.scopes.pop();
        }
    }

    private Statement switchStatement(AvelShaderSyntax.Switch syntax) {
        Expression selector = this.expression(syntax.selector());
        if (!AvelShaderTypes.isIntegral(selector.type()) || !AvelShaderTypes.isScalar(selector.type())) throw this.error(syntax.location(), "switch needs an int or uint, not " + selector.type());
        Set<Double> seen = new HashSet<>();
        boolean hasDefault = false;
        List<AvelShaderIr.Case> cases = new ArrayList<>();
        this.switchDepth++;
        this.scopes.push(new HashMap<>());
        for (AvelShaderSyntax.Case written : syntax.cases()) {
            List<Literal> labels = new ArrayList<>();
            for (AvelShaderSyntax.Expression label : written.labels()) {
                Expression value = this.guarded(() -> this.convert(this.expression(label), selector.type(), label.location()));
                Expression folded = value == null ? null : AvelShaderConstants.fold(value, this.lookup());
                if (!(folded instanceof Literal literal)) {
                    if (value != null) this.report(label.location(), "case label must be a constant " + selector.type());
                    continue;
                }
                if (!seen.add(literal.value())) this.report(label.location(), "case " + (long) literal.value() + " appears twice");
                labels.add(literal);
            }
            if (written.isDefault()) {
                if (hasDefault) this.report(written.location(), "switch has two default labels");
                hasDefault = true;
            }
            List<Statement> statements = new ArrayList<>();
            for (AvelShaderSyntax.Statement statement : written.statements()) {
                try {
                    this.statement(statement, statements);
                } catch (CheckError error) {
                    continue;
                }
            }
            cases.add(new AvelShaderIr.Case(List.copyOf(labels), written.isDefault(), List.copyOf(statements)));
        }
        this.scopes.pop();
        this.switchDepth--;
        return new AvelShaderIr.Switch(selector, List.copyOf(cases), syntax.location());
    }

    private Statement returnStatement(AvelShaderSyntax.Return syntax) {
        AvelShaderType expected = this.mode == Mode.FUNCTION ? this.signature.returnType() : AvelShaderType.VOID;
        if (syntax.value() == null) {
            if (!(expected instanceof AvelShaderType.Void)) throw this.error(syntax.location(), "return needs a " + expected + " value");
            return new AvelShaderIr.Return(null, syntax.location());
        }
        Expression value = this.expression(syntax.value());
        if (expected instanceof AvelShaderType.Void) throw this.error(syntax.location(), this.mode == Mode.ENTRY ? "a stage block returns no value" : "a void function returns no value");
        return new AvelShaderIr.Return(this.convert(value, expected, syntax.location()), syntax.location());
    }

    private static boolean alwaysReturns(List<Statement> statements) {
        for (Statement statement : statements) {
            if (alwaysReturns(statement)) return true;
        }
        return false;
    }

    private static boolean alwaysReturns(Statement statement) {
        if (statement instanceof AvelShaderIr.Return || statement instanceof AvelShaderIr.Discard) return true;
        if (statement instanceof AvelShaderIr.Block block) return alwaysReturns(block.statements());
        if (statement instanceof AvelShaderIr.If branch) return branch.otherwise() != null && alwaysReturns(branch.then()) && alwaysReturns(branch.otherwise());
        if (statement instanceof AvelShaderIr.Switch choice) {
            boolean hasDefault = false;
            for (AvelShaderIr.Case written : choice.cases()) {
                hasDefault |= written.isDefault();
                if (!alwaysReturns(written.statements())) return false;
            }
            return hasDefault;
        }
        if (statement instanceof AvelShaderIr.DoWhile loop) return alwaysReturns(loop.body());
        return false;
    }

    private void declaration(AvelShaderSyntax.VariableDeclaration syntax, List<Statement> out, boolean isStageTop) {
        boolean isConst = syntax.qualifiers().contains("const");
        boolean isOut = syntax.qualifiers().contains("out");
        boolean isPatch = syntax.qualifiers().contains("patch");
        Interpolation interpolation = syntax.qualifiers().contains("flat") ? Interpolation.FLAT : syntax.qualifiers().contains("noperspective") ? Interpolation.NO_PERSPECTIVE : Interpolation.SMOOTH;
        AvelShaderLocation location = syntax.location();
        for (String qualifier : syntax.qualifiers()) {
            if (INTERPOLATION_QUALIFIERS.contains(qualifier) && !isOut) throw this.error(location, qualifier + " only qualifies out interpolants");
        }
        if (isOut && isConst) throw this.error(location, "an out interpolant cannot be const");
        if (isOut && (this.mode != Mode.ENTRY || !isStageTop)) throw this.error(location, "out interpolants are declared at the top level of a vertex, tessellation or geometry block");
        if (isOut && this.outputs == null) throw this.error(location, "a " + stageName(this.stage.stage()) + " block has no out interpolants" + (this.stage.stage() == Stage.FRAGMENT ? "; write targets instead" : ""));
        if (isPatch && this.stage.stage() != Stage.TESS_CONTROL) throw this.error(location, "patch interpolants are declared in tessControl");
        boolean hasError = false;
        for (AvelShaderSyntax.Declarator declarator : syntax.declarators()) {
            List<AvelShaderSyntax.Expression> dimensions = new ArrayList<>(declarator.dimensions());
            dimensions.addAll(syntax.type().dimensions());
            TypeRef ref = new TypeRef(syntax.type().name(), dimensions, syntax.type().location());
            AvelShaderType type = this.module.type(ref, this.typeParameters, true);
            if (type == null) {
                hasError = true;
                continue;
            }
            Expression initializer = null;
            try {
                if (declarator.initializer() != null) initializer = this.expression(declarator.initializer());
                type = this.sized(type, initializer, isOut && !isPatch && this.stage.stage() == Stage.TESS_CONTROL, declarator.location());
                if (!AvelShaderTypes.isStorable(type)) throw this.error(declarator.location(), "a variable cannot hold " + type);
                if (initializer != null) initializer = this.convert(initializer, type, declarator.initializer().location());
                if (isConst && initializer == null) throw this.error(declarator.location(), "const " + declarator.name() + " needs a value");
                if (isOut && interpolation != Interpolation.FLAT && hasIntegers(type)) throw this.error(declarator.location(), "integer interpolant " + declarator.name() + " must be flat");
            } catch (CheckError error) {
                hasError = true;
                Local local = this.declare(declarator.name(), type, isConst ? Qualifier.CONST : Qualifier.NONE, declarator.location());
                if (isOut) this.outputs.add(new Interpolant(local, interpolation, isPatch));
                continue;
            }
            Local local = this.declare(declarator.name(), type, isConst ? Qualifier.CONST : Qualifier.NONE, declarator.location());
            if (isConst) {
                Expression folded = AvelShaderConstants.fold(initializer, this.lookup());
                if (folded != null) this.constantLocals.put(local, folded);
            }
            if (isOut) this.outputs.add(new Interpolant(local, interpolation, isPatch));
            out.add(new AvelShaderIr.Declare(local, initializer, declarator.location()));
        }
        if (hasError) throw new CheckError();
    }

    /* Gives an unsized array declaration the length of its initializer; tessControl per-vertex outputs stay unsized. */
    private AvelShaderType sized(AvelShaderType type, Expression initializer, boolean isPerVertexOutput, AvelShaderLocation location) {
        if (!(type instanceof AvelShaderType.Array array) || !array.isRuntimeSized()) return type;
        if (initializer != null && initializer.type() instanceof AvelShaderType.Array value && value.element().equals(array.element())) return value;
        if (isPerVertexOutput && initializer == null) return type;
        throw this.error(location, "array size missing");
    }

    private static boolean hasIntegers(AvelShaderType type) {
        if (type instanceof AvelShaderType.Array array) return hasIntegers(array.element());
        if (type instanceof Struct struct) {
            for (AvelShaderType.Field field : struct.fields()) {
                if (hasIntegers(field.type())) return true;
            }
            return false;
        }
        return type instanceof Numeric numeric && numeric.scalar() != Scalar.FLOAT;
    }

    private Local declare(String name, AvelShaderType type, Qualifier qualifier, AvelShaderLocation location) {
        Local local = new Local(this.nextSlot++, name, type, qualifier);
        Map<String, Local> scope = this.scopes.peek();
        Local existing = scope.get(name);
        if (existing != null && this.signature != null && this.signature.parameters().contains(existing)) this.report(location, "'" + name + "' is already a parameter of this function");
        else if (existing != null) this.report(location, "'" + name + "' is already declared in this scope");
        if (name.startsWith("gl_")) this.report(location, "names starting with gl_ are reserved");
        scope.put(name, local);
        return local;
    }

    private Local local(String name) {
        for (Map<String, Local> scope : this.scopes) {
            Local local = scope.get(name);
            if (local != null) return local;
        }
        return null;
    }

    // Expressions.

    private Expression expression(AvelShaderSyntax.Expression syntax) {
        if (syntax instanceof AvelShaderSyntax.Literal literal) return this.literal(literal);
        if (syntax instanceof AvelShaderSyntax.Name name) return this.name(name, true);
        if (syntax instanceof AvelShaderSyntax.Member member) return this.member(member, true);
        if (syntax instanceof AvelShaderSyntax.Index index) return this.index(index, true);
        if (syntax instanceof AvelShaderSyntax.Call call) return this.call(call);
        if (syntax instanceof AvelShaderSyntax.Unary unary) return this.unary(unary);
        if (syntax instanceof AvelShaderSyntax.Binary binary) return this.binary(binary);
        if (syntax instanceof AvelShaderSyntax.Assign assign) return this.assign(assign);
        return this.conditional((AvelShaderSyntax.Conditional) syntax);
    }

    private Expression literal(AvelShaderSyntax.Literal literal) {
        AvelShaderLocation location = literal.location();
        String text = literal.text();
        switch (literal.kind()) {
            case BOOL -> {
                return new Literal(AvelShaderType.BOOL, text.equals("true") ? 1 : 0, location);
            }
            case FLOAT -> {
                String digits = text.endsWith("f") || text.endsWith("F") ? text.substring(0, text.length() - 1) : text;
                return new Literal(AvelShaderType.FLOAT, (float) Double.parseDouble(digits), location);
            }
            default -> {
                boolean isUnsigned = literal.kind() == AvelShaderSyntax.LiteralKind.UINT;
                String digits = isUnsigned ? text.substring(0, text.length() - 1) : text;
                boolean isHex = digits.startsWith("0x") || digits.startsWith("0X");
                boolean isOctal = !isHex && digits.length() > 1 && digits.startsWith("0");
                long value;
                try {
                    value = isHex ? Long.parseLong(digits.substring(2), 16) : isOctal ? Long.parseLong(digits.substring(1), 8) : Long.parseLong(digits);
                } catch (NumberFormatException exception) {
                    throw this.error(location, "malformed integer " + text);
                }
                if (value > 0xffffffffL) throw this.error(location, "integer " + text + " does not fit in 32 bits");
                if (isUnsigned) return new Literal(AvelShaderType.UINT, value, location);
                if (!isHex && !isOctal && value > Integer.MAX_VALUE) throw this.error(location, "integer " + text + " is too large for an int; write " + text + "u for a uint");
                return new Literal(AvelShaderType.INT, (int) value, location);
            }
        }
    }

    private Expression name(AvelShaderSyntax.Name name, boolean isRead) {
        AvelShaderLocation location = name.location();
        Local local = this.local(name.name());
        if (local != null) {
            if (this.mode == Mode.CONSTANT) throw this.error(location, name.name() + " is not a constant");
            return new LocalRef(local, location);
        }
        Expression field = this.selfField(name.name(), location);
        if (field != null) return field;
        if (name.name().startsWith("gl_")) throw this.error(location, name.name() + " does not exist in AvelSL; use position, fragment.coord, compute.id and the other stage built-ins");
        Symbol symbol = this.module.lookup(name.name(), location);
        if (symbol != null) return this.global(symbol, name.name(), location);
        Builtin builtin = this.builtin(name.name(), location);
        if (builtin != null) return this.builtinRef(builtin, isRead, location);
        throw this.error(location, "unknown name " + name.name());
    }

    private Expression selfField(String name, AvelShaderLocation location) {
        if (this.self == null) return null;
        AvelShaderType.Field field = ((Struct) this.self.type()).field(name);
        return field == null ? null : new AvelShaderIr.Field(new LocalRef(this.self, location), name, field.type(), location);
    }

    private Expression global(Symbol symbol, String name, AvelShaderLocation location) {
        if (symbol instanceof ConstantSymbol constant) return new GlobalRef(constant.id(), constant.type(), 0, location);
        if (symbol instanceof OptionSymbol option) return new GlobalRef(option.option().id(), option.option().type(), 0, location);
        if (symbol instanceof DimensionSymbol dimension) return new GlobalRef(dimension.dimension().id(), AvelShaderType.BOOL, 0, location);
        if (symbol instanceof MaterialSymbol material) return new GlobalRef(material.material().id(), AvelShaderType.INT, 0, location);
        if (symbol instanceof ResourceSymbol resource) return this.resourceValue(resource.resource(), location);
        if (symbol instanceof MemberSymbol member) {
            this.requireRuntime(name, location);
            Resource buffer = member.buffer();
            return new AvelShaderIr.Field(new GlobalRef(buffer.id(), buffer.type(), 0, location), member.field().name(), member.field().type(), location);
        }
        if (symbol instanceof FunctionSymbol) throw this.error(location, name + " is a function; call it");
        if (symbol instanceof TypeSymbol || symbol instanceof InterfaceSymbol) throw this.error(location, name + " is a type, not a value");
        throw this.error(location, name + " names an imported module; write " + name + ".name");
    }

    private void requireRuntime(String name, AvelShaderLocation location) {
        if (this.mode == Mode.CONSTANT) throw this.error(location, name + " is not a constant");
    }

    private Expression resourceValue(Resource resource, AvelShaderLocation location) {
        String name = resource.id().name();
        this.requireRuntime(name, location);
        switch (resource.kind()) {
            case UNIFORM, TEXTURE, IMAGE -> {
                return new GlobalRef(resource.id(), resource.type(), 0, location);
            }
            case SHARED -> {
                if (this.mode == Mode.ENTRY && this.stage.stage() != Stage.COMPUTE) throw this.error(location, "shared " + name + " is work group memory, which only compute stages have");
                return new GlobalRef(resource.id(), resource.type(), 0, location);
            }
            case TARGET -> {
                this.writeTarget(resource, location);
                return new GlobalRef(resource.id(), outputType(resource), 0, location);
            }
            default -> throw this.error(location, "buffer " + name + " has no value of its own; use its members");
        }
    }

    private void writeTarget(Resource target, AvelShaderLocation location) {
        if (this.mode == Mode.ENTRY && (this.stage.stage() != Stage.FRAGMENT || this.stage.block() != Block.PASS)) {
            throw this.error(location, "target " + target.id().name() + " is written only in fragment blocks of passes; sample it with texture(" + target.id().name() + ", uv)");
        }
        this.targets.putIfAbsent(target.id(), target);
    }

    private Builtin builtin(String name, AvelShaderLocation location) {
        if (this.mode == Mode.CONSTANT) return null;
        if (this.mode == Mode.ENTRY) return this.stage.builtins().get(name);
        if (name.startsWith("hover.") && this.module.lookup(name.substring("hover.".length()), location) instanceof OptionSymbol) return new Builtin(name, AvelShaderType.FLOAT, false);
        return AvelShaderStageBuiltins.anywhere(name);
    }

    private Expression builtinRef(Builtin builtin, boolean isRead, AvelShaderLocation location) {
        if (isRead) this.builtins.add(builtin.name());
        return new BuiltinRef(builtin.name(), builtin.type(), location);
    }

    private boolean isNamespace(String base, String member) {
        if (base.equals("position")) return member.equals("in");
        return AvelShaderStageBuiltins.NAMESPACES.contains(base) || base.equals("hover");
    }

    private Expression member(AvelShaderSyntax.Member member, boolean isRead) {
        AvelShaderLocation location = member.location();
        if (member.base() instanceof AvelShaderSyntax.Name base && this.local(base.name()) == null && this.selfField(base.name(), location) == null) {
            Symbol symbol = this.module.lookup(base.name(), location);
            if (symbol instanceof AliasSymbol alias) {
                Symbol target = alias.names().get(member.name());
                if (target == null) throw this.error(location, alias.module() + " exports no " + member.name());
                return this.global(target, member.name(), location);
            }
            if (symbol == null && this.isNamespace(base.name(), member.name())) {
                String full = base.name() + "." + member.name();
                Builtin builtin = this.builtin(full, location);
                if (builtin == null) throw this.error(location, this.unavailable(full));
                return this.builtinRef(builtin, isRead, location);
            }
            if (symbol != null) return this.select(this.global(symbol, base.name(), base.location()), member.name(), location);
        }
        Expression base = isRead ? this.expression(member.base()) : this.spine(member.base());
        return this.select(base, member.name(), location);
    }

    private String unavailable(String name) {
        if (this.mode == Mode.CONSTANT) return name + " is not a constant";
        boolean isKnown = AvelShaderStageBuiltins.anywhere(name) != null || name.startsWith("hover.");
        if (!isKnown) return "unknown built-in " + name;
        if (this.mode == Mode.FUNCTION) return name.startsWith("hover.") ? name + " names no option" : name + " is only available in stage blocks";
        return name + " is not available in " + this.where();
    }

    private String where() {
        String block = switch (this.stage.block()) {
            case PASS -> "pass";
            case LAYER -> "menu layer";
            case SHADER -> "core shader";
        };
        return "the " + stageName(this.stage.stage()) + " block of a " + block;
    }

    private static String stageName(Stage stage) {
        return switch (stage) {
            case VERTEX -> "vertex";
            case TESS_CONTROL -> "tessControl";
            case TESS_EVALUATION -> "tessEvaluation";
            case GEOMETRY -> "geometry";
            case FRAGMENT -> "fragment";
            case COMPUTE -> "compute";
        };
    }

    private Expression select(Expression base, String name, AvelShaderLocation location) {
        AvelShaderType type = base.type();
        if (type instanceof Struct struct) {
            AvelShaderType.Field field = struct.field(name);
            if (field != null) return new AvelShaderIr.Field(base, name, field.type(), location);
            if (!this.module.methods(struct, name).isEmpty()) throw this.error(location, "method " + name + " of " + struct.name() + " must be called");
            throw this.error(location, struct.name() + " has no field " + name);
        }
        if (type instanceof Numeric numeric && !numeric.isMatrix()) return this.swizzle(base, name, numeric, location);
        if (type instanceof AvelShaderType.Array && name.equals("length")) throw this.error(location, "call length() as a method: array.length()");
        throw this.error(location, type + " has no member " + name);
    }

    private Expression swizzle(Expression base, String components, Numeric type, AvelShaderLocation location) {
        String set = null;
        for (String candidate : SWIZZLE_SETS) {
            if (candidate.indexOf(components.charAt(0)) >= 0) set = candidate;
        }
        if (set == null || components.length() > 4) throw this.error(location, type + " has no member " + components);
        StringBuilder normalized = new StringBuilder();
        for (char component : components.toCharArray()) {
            int position = set.indexOf(component);
            if (position < 0) throw this.error(location, "swizzle " + components + " mixes component sets; use one of xyzw, rgba or stpq");
            if (position >= type.componentCount()) throw this.error(location, type + " has no component " + component);
            normalized.append("xyzw".charAt(position));
        }
        return new AvelShaderIr.Swizzle(base, normalized.toString(), AvelShaderTypes.vector(type.scalar(), components.length()), location);
    }

    private Expression index(AvelShaderSyntax.Index index, boolean isRead) {
        AvelShaderLocation location = index.location();
        if (index.index() == null) throw this.error(location, "[] without a size only appears in an array constructor like float[](...)");
        Expression base = isRead ? this.expression(index.base()) : this.spine(index.base());
        Expression position = this.expression(index.index());
        if (!AvelShaderTypes.isIntegral(position.type()) || !AvelShaderTypes.isScalar(position.type())) throw this.error(location, "index must be an int or uint, not " + position.type());
        AvelShaderType element;
        int length;
        if (base.type() instanceof AvelShaderType.Array array) {
            element = array.element();
            length = array.length();
        } else if (base.type() instanceof Numeric numeric && numeric.isMatrix()) {
            element = Numeric.vector(Scalar.FLOAT, numeric.rows());
            length = numeric.columns();
        } else if (base.type() instanceof Numeric numeric && numeric.isVector()) {
            element = Numeric.scalar(numeric.scalar());
            length = numeric.componentCount();
        } else {
            throw this.error(location, base.type() + " cannot be indexed");
        }
        Expression folded = AvelShaderConstants.fold(position, this.lookup());
        if (folded instanceof Literal literal && (literal.value() < 0 || length > 0 && literal.value() >= length)) throw this.error(location, "index " + (long) literal.value() + " is out of range for " + base.type());
        return new AvelShaderIr.Index(base, position, element, location);
    }

    private Expression lvalue(AvelShaderSyntax.Expression syntax) {
        Expression target = this.spine(syntax);
        this.checkWritable(target, syntax.location());
        return target;
    }

    /* The assignable path of an lvalue: names, members and indices are resolved without counting the target as a read. */
    private Expression spine(AvelShaderSyntax.Expression syntax) {
        if (syntax instanceof AvelShaderSyntax.Name name) return this.name(name, false);
        if (syntax instanceof AvelShaderSyntax.Member member) return this.member(member, false);
        if (syntax instanceof AvelShaderSyntax.Index index) return this.index(index, false);
        if (isPreviousCall(syntax)) throw this.error(syntax.location(), "previous(...) is last frame's contents and read-only; write the target itself");
        throw this.error(syntax.location(), "cannot assign to this expression");
    }

    private static boolean isPreviousCall(AvelShaderSyntax.Expression syntax) {
        return syntax instanceof AvelShaderSyntax.Call call && call.callee() instanceof AvelShaderSyntax.Name name && name.name().equals("previous");
    }

    private void checkWritable(Expression target, AvelShaderLocation location) {
        if (target instanceof LocalRef reference) {
            Local local = reference.local();
            if (local.name().equals("this") && local == this.self) throw this.error(location, "this is read-only");
            if (local.qualifier() == Qualifier.CONST) throw this.error(location, local.name() + " is const");
            if (this.readOnly.contains(local)) throw this.error(location, local.name() + " is an input of this stage and read-only");
            return;
        }
        if (target instanceof GlobalRef reference) {
            Resource resource = this.module.resource(reference.id());
            if (resource != null && (resource.kind() == ResourceKind.TARGET || resource.kind() == ResourceKind.SHARED)) return;
            throw this.error(location, reference.id().name() + " is read-only");
        }
        if (target instanceof BuiltinRef reference) {
            Builtin builtin = this.builtin(reference.name(), location);
            if (builtin == null || !builtin.isWritable()) throw this.error(location, reference.name() + " is read-only");
            this.builtinWrites.add(reference.name());
            return;
        }
        if (target instanceof AvelShaderIr.Field field) {
            if (field.base() instanceof GlobalRef) return;
            this.checkWritable(field.base(), location);
            return;
        }
        if (target instanceof AvelShaderIr.Swizzle swizzle) {
            Set<Character> seen = new HashSet<>();
            for (char component : swizzle.components().toCharArray()) {
                if (!seen.add(component)) throw this.error(location, "cannot assign to swizzle ." + swizzle.components() + " with a repeated component");
            }
            this.checkWritable(swizzle.base(), location);
            return;
        }
        if (target instanceof AvelShaderIr.Index index) {
            this.checkWritable(index.base(), location);
            return;
        }
        throw this.error(location, "cannot assign to this expression");
    }

    private Expression unary(AvelShaderSyntax.Unary unary) {
        AvelShaderLocation location = unary.location();
        Expression operand = this.expression(unary.operand());
        AvelShaderType type = operand.type();
        boolean isNumber = type instanceof Numeric numeric && numeric.scalar() != Scalar.BOOL;
        switch (unary.operator()) {
            case NEGATE -> {
                if (!isNumber) throw this.error(location, "cannot negate " + type);
            }
            case NOT -> {
                if (!AvelShaderTypes.isBoolScalar(type)) throw this.error(location, "! needs a bool, not " + type + "; use not() for bool vectors");
            }
            case BIT_NOT -> {
                if (!AvelShaderTypes.isIntegral(type)) throw this.error(location, "~ needs an int or uint, not " + type);
            }
            default -> {
                if (!isNumber) throw this.error(location, unary.operator().symbol + " needs a number, not " + type);
                this.requireRuntime(unary.operator().symbol, location);
                return new AvelShaderIr.Unary(unary.operator(), this.lvalue(unary.operand()), type, location);
            }
        }
        return new AvelShaderIr.Unary(unary.operator(), operand, type, location);
    }

    private Expression binary(AvelShaderSyntax.Binary binary) {
        Expression left = this.expression(binary.left());
        Expression right = this.expression(binary.right());
        if (binary.operator() == BinaryOperator.SEQUENCE) return new AvelShaderIr.Binary(BinaryOperator.SEQUENCE, left, right, right.type(), binary.location());
        Operands operands = this.operands(binary.operator(), left, right, binary.location());
        return new AvelShaderIr.Binary(binary.operator(), operands.left(), operands.right(), operands.type(), binary.location());
    }

    /* Types a binary operation by GLSL 4.50 section 5.9, converting the operands to their common scalar type. */
    private Operands operands(BinaryOperator operator, Expression left, Expression right, AvelShaderLocation location) {
        AvelShaderType leftType = left.type();
        AvelShaderType rightType = right.type();
        String symbol = operator.symbol;
        switch (operator) {
            case AND, OR, XOR -> {
                if (!AvelShaderTypes.isBoolScalar(leftType) || !AvelShaderTypes.isBoolScalar(rightType)) throw this.error(location, symbol + " needs two bools, not " + leftType + " and " + rightType);
                return new Operands(left, right, AvelShaderType.BOOL);
            }
            case EQUAL, NOT_EQUAL -> {
                if (leftType instanceof Numeric leftNumber && rightType instanceof Numeric rightNumber) {
                    Scalar common = AvelShaderTypes.common(leftNumber.scalar(), rightNumber.scalar());
                    if (common == null || leftNumber.columns() != rightNumber.columns() || leftNumber.rows() != rightNumber.rows()) throw this.mismatch(symbol, leftType, rightType, location);
                    return new Operands(this.convert(left, leftNumber.withScalar(common), location), this.convert(right, rightNumber.withScalar(common), location), AvelShaderType.BOOL);
                }
                if (!leftType.equals(rightType) || !AvelShaderTypes.isStorable(leftType)) throw this.mismatch(symbol, leftType, rightType, location);
                return new Operands(left, right, AvelShaderType.BOOL);
            }
            case LESS, LESS_EQUAL, GREATER, GREATER_EQUAL -> {
                if (!(leftType instanceof Numeric leftNumber) || !(rightType instanceof Numeric rightNumber) || !leftNumber.isScalar() || !rightNumber.isScalar() || leftNumber.scalar() == Scalar.BOOL || rightNumber.scalar() == Scalar.BOOL) {
                    throw this.error(location, symbol + " compares two scalar numbers, not " + leftType + " and " + rightType + "; use lessThan() and friends for vectors");
                }
                Scalar common = AvelShaderTypes.common(leftNumber.scalar(), rightNumber.scalar());
                if (common == null) throw this.mismatch(symbol, leftType, rightType, location);
                return new Operands(this.convert(left, Numeric.scalar(common), location), this.convert(right, Numeric.scalar(common), location), AvelShaderType.BOOL);
            }
            case SHIFT_LEFT, SHIFT_RIGHT -> {
                if (!AvelShaderTypes.isIntegral(leftType) || !AvelShaderTypes.isIntegral(rightType)) throw this.error(location, symbol + " needs int or uint operands, not " + leftType + " and " + rightType);
                Numeric leftNumber = (Numeric) leftType;
                Numeric rightNumber = (Numeric) rightType;
                if (!rightNumber.isScalar() && rightNumber.componentCount() != leftNumber.componentCount()) throw this.mismatch(symbol, leftType, rightType, location);
                return new Operands(left, right, leftType);
            }
            default -> {
                return this.arithmetic(operator, left, right, location);
            }
        }
    }

    private Operands arithmetic(BinaryOperator operator, Expression left, Expression right, AvelShaderLocation location) {
        AvelShaderType leftType = left.type();
        AvelShaderType rightType = right.type();
        String symbol = operator.symbol;
        if (!(leftType instanceof Numeric leftNumber) || !(rightType instanceof Numeric rightNumber) || leftNumber.scalar() == Scalar.BOOL || rightNumber.scalar() == Scalar.BOOL) {
            throw this.error(location, symbol + " needs numbers, not " + leftType + " and " + rightType);
        }
        boolean isIntegerOperator = operator == BinaryOperator.MODULO || operator == BinaryOperator.BIT_AND || operator == BinaryOperator.BIT_OR || operator == BinaryOperator.BIT_XOR;
        if (isIntegerOperator && (!AvelShaderTypes.isIntegral(leftType) || !AvelShaderTypes.isIntegral(rightType))) {
            throw this.error(location, symbol + " needs int or uint operands, not " + leftType + " and " + rightType + (operator == BinaryOperator.MODULO ? "; use mod() for floats" : ""));
        }
        Scalar common = AvelShaderTypes.common(leftNumber.scalar(), rightNumber.scalar());
        if (common == null) throw this.mismatch(symbol, leftType, rightType, location);
        Numeric leftConverted = leftNumber.withScalar(common);
        Numeric rightConverted = rightNumber.withScalar(common);
        Numeric type = shape(operator, leftConverted, rightConverted);
        if (type == null) throw this.mismatch(symbol, leftType, rightType, location);
        return new Operands(this.convert(left, leftConverted, location), this.convert(right, rightConverted, location), type);
    }

    private static Numeric shape(BinaryOperator operator, Numeric left, Numeric right) {
        boolean isMultiply = operator == BinaryOperator.MULTIPLY;
        if (isMultiply && (left.isMatrix() || right.isMatrix()) && !left.isScalar() && !right.isScalar()) {
            if (left.isMatrix() && right.isVector()) return left.columns() == right.rows() ? Numeric.vector(Scalar.FLOAT, left.rows()) : null;
            if (left.isVector() && right.isMatrix()) return left.rows() == right.rows() ? Numeric.vector(Scalar.FLOAT, right.columns()) : null;
            return left.columns() == right.rows() ? Numeric.matrix(right.columns(), left.rows()) : null;
        }
        if (left.equals(right)) return left;
        if (left.isScalar()) return right;
        if (right.isScalar()) return left;
        return null;
    }

    private CheckError mismatch(String symbol, AvelShaderType left, AvelShaderType right, AvelShaderLocation location) {
        return this.error(location, "no operator " + symbol + " for " + left + " and " + right);
    }

    private Expression assign(AvelShaderSyntax.Assign assign) {
        AvelShaderLocation location = assign.location();
        this.requireRuntime("assignment", location);
        if (assign.operator() == null) {
            Expression target = this.lvalue(assign.target());
            Expression value = this.expression(assign.value());
            if (!AvelShaderTypes.isStorable(target.type())) throw this.error(location, "cannot assign a " + target.type());
            return new AvelShaderIr.Assign(null, target, this.convert(value, target.type(), location), target.type(), location);
        }
        Expression current = this.expression(assign.target());
        Expression target = this.lvalue(assign.target());
        Expression value = this.expression(assign.value());
        Operands operands = this.operands(assign.operator(), current, value, location);
        if (!operands.type().equals(target.type()) || operands.left() != current) {
            throw this.error(location, assign.operator().symbol + "= gives " + operands.type() + ", which " + target.type() + " " + describeTarget(target) + " cannot hold");
        }
        return new AvelShaderIr.Assign(assign.operator(), target, operands.right(), target.type(), location);
    }

    private static String describeTarget(Expression target) {
        if (target instanceof LocalRef reference) return reference.local().name();
        return "target";
    }

    private Expression conditional(AvelShaderSyntax.Conditional conditional) {
        AvelShaderLocation location = conditional.location();
        Expression condition = this.booleanCondition(conditional.condition());
        Expression whenTrue = this.expression(conditional.whenTrue());
        Expression whenFalse = this.expression(conditional.whenFalse());
        AvelShaderType type = whenTrue.type();
        if (!whenTrue.type().equals(whenFalse.type())) {
            if (!(whenTrue.type() instanceof Numeric left) || !(whenFalse.type() instanceof Numeric right) || left.columns() != right.columns() || left.rows() != right.rows()) {
                throw this.error(location, "the branches of ?: have different types, " + whenTrue.type() + " and " + whenFalse.type());
            }
            Scalar common = AvelShaderTypes.common(left.scalar(), right.scalar());
            if (common == null) throw this.error(location, "the branches of ?: have different types, " + whenTrue.type() + " and " + whenFalse.type());
            type = left.withScalar(common);
            whenTrue = this.convert(whenTrue, type, location);
            whenFalse = this.convert(whenFalse, type, location);
        }
        if (type instanceof Opaque || type instanceof AvelShaderType.Void) throw this.error(location, "?: cannot choose between " + type + " values");
        return new AvelShaderIr.Conditional(condition, whenTrue, whenFalse, type, location);
    }

    /** Converts {@code value} to {@code target} implicitly (GLSL 4.50 section 4.1.10), wrapping it in a {@link Convert}. */
    private Expression convert(Expression value, AvelShaderType target, AvelShaderLocation location) {
        if (value.type().equals(target)) return value;
        if (target instanceof AvelShaderType.Array array && array.isRuntimeSized() && value.type() instanceof AvelShaderType.Array actual && actual.element().equals(array.element())) return value;
        if (AvelShaderTypes.conversionCost(value.type(), target) == 1) return new Convert(target, value, value.location());
        throw this.error(location, "cannot use " + value.type() + " as " + target + (value.type() instanceof Numeric && target instanceof Numeric ? "; convert it explicitly, like " + target + "(...)" : ""));
    }

    // Calls and constructors.

    private Expression call(AvelShaderSyntax.Call call) {
        AvelShaderSyntax.Expression callee = call.callee();
        if (callee instanceof AvelShaderSyntax.Name name) return this.namedCall(name.name(), call);
        if (callee instanceof AvelShaderSyntax.Member member) return this.memberCall(member, call);
        if (callee instanceof AvelShaderSyntax.Index index) {
            String typeName = typeName(index.base());
            if (typeName == null) throw this.error(call.location(), "this expression cannot be called");
            List<AvelShaderSyntax.Expression> dimensions = new ArrayList<>();
            dimensions.add(index.index());
            AvelShaderType type = this.module.type(new TypeRef(typeName, dimensions, index.location()), this.typeParameters, true);
            if (type == null) throw new CheckError();
            return this.construct(type, call.arguments(), call.location());
        }
        throw this.error(call.location(), "this expression cannot be called");
    }

    private static String typeName(AvelShaderSyntax.Expression syntax) {
        if (syntax instanceof AvelShaderSyntax.Name name) return name.name();
        if (syntax instanceof AvelShaderSyntax.Member member && member.base() instanceof AvelShaderSyntax.Name base) return base.name() + "." + member.name();
        return null;
    }

    private Expression namedCall(String name, AvelShaderSyntax.Call call) {
        AvelShaderLocation location = call.location();
        if (this.local(name) != null || this.selfField(name, location) != null) throw this.error(location, name + " is a variable, not a function");
        if (this.typeParameters.containsKey(name)) throw this.error(location, "type parameter " + name + " cannot be constructed");
        AvelShaderType builtinType = AvelShaderTypes.named(name);
        if (builtinType != null) return this.construct(builtinType, call.arguments(), location);
        Symbol symbol = this.module.lookup(name, location);
        if (symbol instanceof TypeSymbol struct) return this.construct(struct.type(), call.arguments(), location);
        if (symbol instanceof FunctionSymbol function) return this.userCall(name, function.overloads(), null, call.arguments(), location);
        if (symbol != null) throw this.error(location, name + " is not a function");
        if (name.equals("previous")) return this.previous(call.arguments(), location);
        if (AvelShaderBuiltins.exists(name)) return this.builtinCall(name, call.arguments(), location);
        throw this.error(location, "unknown function " + name);
    }

    /* previous(target) samples what the target held at the end of the last frame, which gives the target one frame of history. */
    private Expression previous(List<AvelShaderSyntax.Expression> syntax, AvelShaderLocation location) {
        this.requireRuntime("previous(...)", location);
        Resource target = syntax.size() == 1 ? this.resourceArgument(syntax.get(0)) : null;
        if (target == null || target.kind() != ResourceKind.TARGET) throw this.error(location, "previous takes one target, like previous(historyTex)");
        return new GlobalRef(target.id(), target.type(), 1, location);
    }

    private Expression memberCall(AvelShaderSyntax.Member member, AvelShaderSyntax.Call call) {
        AvelShaderLocation location = call.location();
        if (member.base() instanceof AvelShaderSyntax.Name base && this.local(base.name()) == null && this.selfField(base.name(), location) == null) {
            Symbol symbol = this.module.lookup(base.name(), location);
            if (symbol instanceof AliasSymbol alias) {
                Symbol target = alias.names().get(member.name());
                if (target instanceof FunctionSymbol function) return this.userCall(member.name(), function.overloads(), null, call.arguments(), location);
                if (target instanceof TypeSymbol struct) return this.construct(struct.type(), call.arguments(), location);
                throw this.error(location, alias.module() + " exports no function " + member.name());
            }
        }
        Expression receiver = this.expression(member.base());
        AvelShaderType type = receiver.type();
        if (type instanceof AvelShaderType.Array array && member.name().equals("length")) {
            if (!call.arguments().isEmpty()) throw this.error(location, "length() takes no arguments");
            if (array.isOptionSized()) return new GlobalRef(new SymbolId(array.lengthOf().substring(0, array.lengthOf().lastIndexOf(':')), array.lengthOf().substring(array.lengthOf().lastIndexOf(':') + 1)), AvelShaderType.INT, 0, location);
            if (!array.isRuntimeSized()) return new Literal(AvelShaderType.INT, array.length(), location);
            return new BuiltinCall("length", List.of(receiver), AvelShaderType.INT, location);
        }
        if (type instanceof Struct struct) {
            List<AvelShaderExports.Function> overloads = this.module.methods(struct, member.name());
            if (overloads.isEmpty()) throw this.error(location, struct.name() + " has no method " + member.name());
            return this.userCall(member.name(), overloads, receiver, call.arguments(), location);
        }
        if (type instanceof AvelShaderType.Parameter parameter) return this.requirementCall(parameter, receiver, member.name(), call.arguments(), location);
        throw this.error(location, type + " has no methods");
    }

    private Expression userCall(String name, List<AvelShaderExports.Function> overloads, Expression receiver, List<AvelShaderSyntax.Expression> syntax, AvelShaderLocation location) {
        this.requireRuntime("a call of " + name, location);
        List<Expression> arguments = new ArrayList<>();
        if (receiver != null) arguments.add(receiver);
        for (AvelShaderSyntax.Expression argument : syntax) arguments.add(this.argument(argument, null));
        List<Candidate> candidates = new ArrayList<>();
        for (AvelShaderExports.Function function : overloads) {
            List<AvelShaderType> types = new ArrayList<>();
            List<Qualifier> qualifiers = new ArrayList<>();
            for (Local parameter : function.parameters()) {
                types.add(parameter.type());
                qualifiers.add(parameter.qualifier());
            }
            String description = function.returnType() + " " + name + "(" + AvelShaderChecker.join(receiver == null ? types : types.subList(1, types.size())) + ")";
            candidates.add(new Candidate(function, types, qualifiers, function.returnType(), description));
        }
        for (int i = 0; i < arguments.size(); i++) {
            if (arguments.get(i) instanceof GlobalRef reference && reference.type() instanceof Opaque image && image.kind() == Kind.IMAGE && takesSamplerOnly(candidates, i)) {
                arguments.set(i, new GlobalRef(reference.id(), Opaque.of(Kind.SAMPLER, image.sampled(), image.dimension(), image.isArrayed(), false), 0, reference.location()));
            }
        }
        Chosen chosen = this.choose(name, candidates, arguments, receiver == null ? 0 : 1, location);
        AvelShaderExports.Function function = (AvelShaderExports.Function) chosen.candidate().source();
        List<Expression> converted = this.converted(chosen, arguments, syntax, receiver == null ? 0 : 1, location);
        this.calls.putIfAbsent(AvelShaderChecker.key(function), function);
        if (this.mode == Mode.ENTRY) this.checkCallee(function, location);
        List<AvelShaderType> typeArguments = new ArrayList<>();
        for (AvelShaderType.Parameter parameter : function.typeParameters()) typeArguments.add(chosen.bindings().get(parameter.name()));
        return new AvelShaderIr.Call(function.id(), List.copyOf(typeArguments), converted, chosen.returnType(), location);
    }

    /** An image passed where every overload takes a sampler is read through that sampler, as in a built-in call. */
    private static boolean takesSamplerOnly(List<Candidate> candidates, int index) {
        boolean takesSampler = false;
        for (Candidate candidate : candidates) {
            if (index >= candidate.parameters().size()) continue;
            if (!(candidate.parameters().get(index) instanceof Opaque opaque) || opaque.kind() != Kind.SAMPLER) return false;
            takesSampler = true;
        }
        return takesSampler;
    }

    private Expression requirementCall(AvelShaderType.Parameter parameter, Expression receiver, String name, List<AvelShaderSyntax.Expression> syntax, AvelShaderLocation location) {
        Interface found = null;
        Requirement requirement = null;
        for (String bound : parameter.bounds()) {
            Interface declared = this.module.interfaceOf(bound);
            Requirement candidate = declared == null ? null : declared.requirement(name);
            if (candidate == null) continue;
            if (found != null) throw this.error(location, "both " + found.id().name() + " and " + declared.id().name() + " require " + name + "; the call on " + parameter.name() + " is ambiguous");
            found = declared;
            requirement = candidate;
        }
        if (found == null) throw this.error(location, "type parameter " + parameter.name() + " has no method " + name + (parameter.bounds().isEmpty() ? "; give it an interface bound like <" + parameter.name() + " : Shape>" : " in its bounds " + parameter.bounds()));
        List<Expression> arguments = new ArrayList<>();
        arguments.add(receiver);
        for (AvelShaderSyntax.Expression argument : syntax) arguments.add(this.argument(argument, null));
        List<AvelShaderType> types = new ArrayList<>();
        types.add(parameter);
        types.addAll(requirement.parameterTypes());
        List<Qualifier> qualifiers = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) qualifiers.add(Qualifier.NONE);
        String description = requirement.returnType() + " " + found.id().name() + "." + name + "(" + AvelShaderChecker.join(requirement.parameterTypes()) + ")";
        Chosen chosen = this.choose(name, List.of(new Candidate(requirement, types, qualifiers, requirement.returnType(), description)), arguments, 1, location);
        List<Expression> converted = this.converted(chosen, arguments, syntax, 1, location);
        SymbolId id = AvelShaderChecker.functionId(found.id().module(), found.id().name() + "." + name, List.of(), requirement.parameterTypes());
        return new AvelShaderIr.Call(id, List.of(parameter), converted, requirement.returnType(), location);
    }

    private Expression builtinCall(String name, List<AvelShaderSyntax.Expression> syntax, AvelShaderLocation location) {
        List<Expression> arguments = new ArrayList<>();
        for (AvelShaderSyntax.Expression argument : syntax) arguments.add(this.argument(argument, name));
        List<Candidate> candidates = new ArrayList<>();
        for (Signature signature : AvelShaderBuiltins.overloads(name)) candidates.add(new Candidate(signature, signature.parameters(), signature.qualifiers(), signature.returnType(), signature.toString()));
        Chosen chosen = this.choose(name, candidates, arguments, 0, location);
        Signature signature = (Signature) chosen.candidate().source();
        if (signature.isRestricted()) {
            this.requireRuntime(name, location);
            this.operations.add(name);
            if (this.mode == Mode.ENTRY && !signature.stages().contains(this.stage.stage())) throw this.error(location, name + " is not available in " + this.where());
        }
        return new BuiltinCall(name, this.converted(chosen, arguments, syntax, 0, location), chosen.returnType(), location);
    }

    /*
     * Types a call argument. A target or image passed to a built-in is the sampler (or, for image functions, the image) it
     * is read through.
     */
    private Expression argument(AvelShaderSyntax.Expression syntax, String builtin) {
        Resource resource = this.resourceArgument(syntax);
        if (resource == null) return this.expression(syntax);
        AvelShaderLocation location = syntax.location();
        this.requireRuntime(resource.id().name(), location);
        if (resource.kind() == ResourceKind.TARGET) {
            return new GlobalRef(resource.id(), resource.type(), 0, location);
        }
        Opaque image = (Opaque) resource.type();
        boolean isImageFunction = builtin == null || builtin.startsWith("image");
        if (!isImageFunction) {
            return new GlobalRef(resource.id(), AvelShaderTypes.samplerOf(resource.format(), image.dimension()), 0, location);
        }
        return new GlobalRef(resource.id(), image, 0, location);
    }

    private Resource resourceArgument(AvelShaderSyntax.Expression syntax) {
        Symbol symbol = null;
        if (syntax instanceof AvelShaderSyntax.Name name && this.local(name.name()) == null && this.selfField(name.name(), name.location()) == null) {
            symbol = this.module.lookup(name.name(), name.location());
        } else if (syntax instanceof AvelShaderSyntax.Member member && member.base() instanceof AvelShaderSyntax.Name base && this.local(base.name()) == null && this.selfField(base.name(), base.location()) == null) {
            if (this.module.lookup(base.name(), base.location()) instanceof AliasSymbol alias) symbol = alias.names().get(member.name());
        }
        if (!(symbol instanceof ResourceSymbol resource)) return null;
        ResourceKind kind = resource.resource().kind();
        return kind == ResourceKind.TARGET || kind == ResourceKind.IMAGE ? resource.resource() : null;
    }

    /* Picks the overload better than every other one in GLSL 4.50 section 6.1 terms: no argument converts worse, one converts better. */
    private Chosen choose(String name, List<Candidate> candidates, List<Expression> arguments, int hidden, AvelShaderLocation location) {
        List<Chosen> viable = new ArrayList<>();
        for (Candidate candidate : candidates) {
            Chosen chosen = match(candidate, arguments);
            if (chosen != null) viable.add(chosen);
        }
        List<AvelShaderType> types = new ArrayList<>();
        for (Expression argument : arguments.subList(hidden, arguments.size())) types.add(argument.type());
        if (viable.isEmpty()) {
            List<String> descriptions = new ArrayList<>();
            for (Candidate candidate : candidates.subList(0, Math.min(candidates.size(), 4))) descriptions.add(candidate.description());
            String more = candidates.size() > 4 ? " and " + (candidates.size() - 4) + " more" : "";
            throw this.error(location, "no overload of " + name + " takes (" + AvelShaderChecker.join(types) + "); there are " + String.join(", ", descriptions) + more);
        }
        Chosen best = null;
        for (Chosen candidate : viable) {
            boolean beatsAll = true;
            for (Chosen other : viable) {
                if (other != candidate && !isBetter(candidate.costs(), other.costs())) beatsAll = false;
            }
            if (beatsAll) best = candidate;
        }
        if (best == null) {
            List<String> descriptions = new ArrayList<>();
            for (Chosen candidate : viable) descriptions.add(candidate.candidate().description());
            throw this.error(location, "call of " + name + "(" + AvelShaderChecker.join(types) + ") is ambiguous between " + String.join(" and ", descriptions));
        }
        return best;
    }

    private static boolean isBetter(int[] costs, int[] other) {
        boolean isStrictlyBetter = false;
        for (int i = 0; i < costs.length; i++) {
            if (costs[i] > other[i]) return false;
            if (costs[i] < other[i]) isStrictlyBetter = true;
        }
        return isStrictlyBetter;
    }

    private static Chosen match(Candidate candidate, List<Expression> arguments) {
        if (candidate.parameters().size() != arguments.size()) return null;
        Map<String, AvelShaderType> bindings = new HashMap<>();
        List<AvelShaderType> parameters = new ArrayList<>();
        int[] costs = new int[arguments.size()];
        for (int i = 0; i < arguments.size(); i++) {
            AvelShaderType parameter = candidate.parameters().get(i);
            AvelShaderType argument = arguments.get(i).type();
            if (parameter instanceof AvelShaderType.Parameter typeParameter) {
                AvelShaderType bound = bindings.get(typeParameter.name());
                if (bound == null) {
                    if (!satisfies(argument, typeParameter)) return null;
                    bindings.put(typeParameter.name(), argument);
                    bound = argument;
                }
                if (!bound.equals(argument)) return null;
                parameters.add(bound);
                continue;
            }
            Qualifier qualifier = candidate.qualifiers().get(i);
            if (qualifier == Qualifier.OUT || qualifier == Qualifier.INOUT) {
                if (!parameter.equals(argument)) return null;
            } else {
                int cost = AvelShaderTypes.conversionCost(argument, parameter);
                if (cost < 0) return null;
                costs[i] = cost;
            }
            parameters.add(parameter);
        }
        AvelShaderType returnType = candidate.returnType();
        if (returnType instanceof AvelShaderType.Parameter typeParameter && bindings.containsKey(typeParameter.name())) returnType = bindings.get(typeParameter.name());
        return new Chosen(candidate, parameters, returnType, bindings, costs);
    }

    /* A type argument must implement every bound: a struct lists the interface, a type parameter has it among its bounds. */
    private static boolean satisfies(AvelShaderType argument, AvelShaderType.Parameter parameter) {
        if (argument instanceof Struct struct) return struct.interfaces().containsAll(parameter.bounds());
        if (argument instanceof AvelShaderType.Parameter other) return other.bounds().containsAll(parameter.bounds());
        return parameter.bounds().isEmpty() && AvelShaderTypes.isStorable(argument);
    }

    private List<Expression> converted(Chosen chosen, List<Expression> arguments, List<AvelShaderSyntax.Expression> syntax, int hidden, AvelShaderLocation location) {
        List<Expression> converted = new ArrayList<>();
        for (int i = 0; i < arguments.size(); i++) {
            Qualifier qualifier = chosen.candidate().qualifiers().get(i);
            if (qualifier == Qualifier.OUT || qualifier == Qualifier.INOUT) {
                converted.add(this.lvalue(syntax.get(i - hidden)));
                continue;
            }
            converted.add(this.convert(arguments.get(i), chosen.parameters().get(i), location));
        }
        return List.copyOf(converted);
    }

    /* At a call from a stage entry, everything the callee reaches must exist in this stage. */
    private void checkCallee(AvelShaderExports.Function function, AvelShaderLocation location) {
        Footprint footprint = this.module.footprint(function);
        String callee = function.id().name();
        for (String name : footprint.builtins()) {
            if (name.startsWith("hover.")) {
                if (this.stage.block() != Block.LAYER) this.report(location, callee + " reads " + name + ", which only menu layers have");
                continue;
            }
            Builtin here = this.stage.builtins().get(name);
            Builtin anywhere = AvelShaderStageBuiltins.anywhere(name);
            if (here == null || anywhere != null && !here.type().equals(anywhere.type())) this.report(location, callee + " reads " + name + ", which " + this.where() + " does not have");
        }
        for (String name : footprint.builtinWrites()) {
            Builtin here = this.stage.builtins().get(name);
            if (here == null || !here.isWritable()) this.report(location, callee + " writes " + name + ", which " + this.where() + " cannot write");
        }
        for (String operation : footprint.operations()) {
            boolean isAllowed = operation.equals("discard") ? this.stage.stage() == Stage.FRAGMENT : AvelShaderBuiltins.overloads(operation).get(0).stages().contains(this.stage.stage());
            if (!isAllowed) this.report(location, callee + " uses " + operation + ", which " + this.where() + " cannot use");
        }
        for (Resource target : footprint.targets()) {
            if (this.stage.stage() != Stage.FRAGMENT || this.stage.block() != Block.PASS) {
                this.report(location, callee + " writes target " + target.id().name() + ", which only fragment blocks of passes can write");
                continue;
            }
            this.targets.putIfAbsent(target.id(), target);
        }
    }

    private Expression construct(AvelShaderType type, List<AvelShaderSyntax.Expression> syntax, AvelShaderLocation location) {
        List<Expression> arguments = new ArrayList<>();
        for (AvelShaderSyntax.Expression argument : syntax) arguments.add(this.expression(argument));
        if (type instanceof Numeric numeric) return this.numericConstruct(numeric, arguments, location);
        if (type instanceof Struct struct) {
            if (arguments.size() != struct.fields().size()) throw this.error(location, struct.name() + " has " + struct.fields().size() + " fields, not " + arguments.size());
            List<Expression> converted = new ArrayList<>();
            for (int i = 0; i < arguments.size(); i++) converted.add(this.convert(arguments.get(i), struct.fields().get(i).type(), location));
            return new Construct(struct, List.copyOf(converted), location);
        }
        if (type instanceof AvelShaderType.Array array) {
            if (arguments.isEmpty()) throw this.error(location, "an array constructor needs elements");
            if (array.isOptionSized()) throw this.error(location, "an array sized by " + array + " has a length per variant and takes no constructor; fill it element by element");
            if (!array.isRuntimeSized() && arguments.size() != array.length()) throw this.error(location, "array of " + array.length() + " gets " + arguments.size() + " elements");
            List<Expression> converted = new ArrayList<>();
            for (Expression argument : arguments) converted.add(this.convert(argument, array.element(), location));
            AvelShaderType sized = array.isRuntimeSized() ? new AvelShaderType.Array(array.element(), arguments.size()) : array;
            return new Construct(sized, List.copyOf(converted), location);
        }
        throw this.error(location, type + " cannot be constructed");
    }

    private Expression numericConstruct(Numeric type, List<Expression> arguments, AvelShaderLocation location) {
        if (arguments.isEmpty()) throw this.error(location, type + "() needs arguments");
        for (Expression argument : arguments) {
            if (!(argument.type() instanceof Numeric)) throw this.error(location, type + " cannot be built from " + argument.type());
        }
        Numeric first = (Numeric) arguments.get(0).type();
        if (type.isScalar()) {
            if (arguments.size() != 1) throw this.error(location, type + "() takes one value");
            return new Construct(type, List.copyOf(arguments), location);
        }
        if (arguments.size() == 1 && (first.isScalar() || type.isMatrix() && first.isMatrix())) return new Construct(type, List.copyOf(arguments), location);
        int total = 0;
        for (Expression argument : arguments) {
            Numeric numeric = (Numeric) argument.type();
            if (type.isMatrix() && numeric.isMatrix()) throw this.error(location, "a matrix argument must be the only argument of " + type + "()");
            if (total >= type.componentCount()) throw this.error(location, "too many arguments for " + type + "()");
            total += numeric.componentCount();
        }
        if (total < type.componentCount()) throw this.error(location, type + "() needs " + type.componentCount() + " components, got " + total);
        return new Construct(type, List.copyOf(arguments), location);
    }

    private CheckError error(AvelShaderLocation location, String message) {
        this.report(location, message);
        return new CheckError();
    }

    private void report(AvelShaderLocation location, String message) {
        this.problems++;
        this.module.problem(location, message);
    }
}
