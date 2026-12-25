package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Assign;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Index;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Member;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Postfix;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Sequence;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Ternary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Type;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Unary;
import dev.elifian.avel.common.shader.check.AvelShaderBuiltins;
import dev.elifian.avel.common.shader.check.AvelShaderBuiltins.Signature;
import dev.elifian.avel.common.shader.check.AvelShaderTypes;
import dev.elifian.avel.common.shader.type.AvelShaderType;
import dev.elifian.avel.common.shader.type.AvelShaderType.Numeric;
import dev.elifian.avel.common.shader.type.AvelShaderType.Scalar;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Types of GLSL expressions, from the checker's own built-in tables, for the rewrites that depend on them. */
final class AvelSourceTypes {
    private static final Set<String> COMPARISONS = Set.of("==", "!=", "<", ">", "<=", ">=", "&&", "||", "^^");
    private static final String SWIZZLE = "xyzwrgbastpq";

    /** A function the pack declares, by its parameter and return types. */
    record Declared(List<AvelShaderType> parameters, AvelShaderType returnType) {
    }

    private final Map<String, AvelShaderType.Struct> structs = new HashMap<>();
    private final Map<String, List<Declared>> functions = new HashMap<>();

    static boolean isTypeName(String name) {
        return AvelShaderTypes.named(name) != null;
    }

    void addStruct(String name, List<AvelShaderType.Field> fields) {
        this.structs.put(name, new AvelShaderType.Struct("", name, fields, List.of()));
    }

    void addFunction(String name, List<AvelShaderType> parameters, AvelShaderType returnType) {
        this.functions.computeIfAbsent(name, key -> new ArrayList<>()).add(new Declared(parameters, returnType));
    }

    List<Declared> declared(String name) {
        return this.functions.getOrDefault(name, List.of());
    }

    boolean isFunction(String name) {
        return this.functions.containsKey(name);
    }

    /** The type a declaration spells, or null for a name that is no type. */
    AvelShaderType resolve(Type type) {
        AvelShaderType base = this.resolve(type.name());
        if (base == null) return null;
        for (int i = type.arraySizes().size() - 1; i >= 0; i--) base = new AvelShaderType.Array(base, length(type.arraySizes().get(i)));
        return base;
    }

    AvelShaderType resolve(String name) {
        AvelShaderType named = AvelShaderTypes.named(name);
        return named != null ? named : this.structs.get(name);
    }

    private static int length(Expr size) {
        if (size instanceof Literal literal && literal.text().matches("\\d+[uU]?")) return Integer.parseInt(literal.text().replaceAll("[uU]", ""));
        return size == null ? 0 : 1;
    }

    static AvelShaderType literalType(String text) {
        if (text.equals("true") || text.equals("false")) return AvelShaderType.BOOL;
        boolean isHex = text.startsWith("0x") || text.startsWith("0X");
        if (text.endsWith("u") || text.endsWith("U")) return AvelShaderType.UINT;
        if (!isHex && (text.contains(".") || text.contains("e") || text.contains("E") || text.endsWith("f") || text.endsWith("F"))) return AvelShaderType.FLOAT;
        return AvelShaderType.INT;
    }

    /** The type of {@code expression}, or null when a name or call in it is unknown. */
    AvelShaderType typeOf(Expr expression, Function<String, AvelShaderType> scope) {
        if (expression instanceof Literal literal) return literalType(literal.text());
        if (expression instanceof Name name) return scope.apply(name.name());
        if (expression instanceof Paren paren) return this.typeOf(paren.inner(), scope);
        if (expression instanceof Sequence sequence) return this.typeOf(sequence.items().get(sequence.items().size() - 1), scope);
        if (expression instanceof Unary unary) return unary.operator().equals("!") ? AvelShaderType.BOOL : this.typeOf(unary.operand(), scope);
        if (expression instanceof Postfix postfix) return this.typeOf(postfix.operand(), scope);
        if (expression instanceof Assign assign) return this.typeOf(assign.target(), scope);
        if (expression instanceof Ternary ternary) {
            AvelShaderType then = this.typeOf(ternary.then(), scope);
            AvelShaderType otherwise = this.typeOf(ternary.otherwise(), scope);
            if (then == null || otherwise == null) return then == null ? otherwise : then;
            return arithmetic("+", then, otherwise);
        }
        if (expression instanceof Binary binary) {
            if (COMPARISONS.contains(binary.operator())) return AvelShaderType.BOOL;
            AvelShaderType left = this.typeOf(binary.left(), scope);
            AvelShaderType right = this.typeOf(binary.right(), scope);
            return left == null || right == null ? null : arithmetic(binary.operator(), left, right);
        }
        if (expression instanceof Member member) return this.member(member, scope);
        if (expression instanceof Index index) {
            AvelShaderType target = this.typeOf(index.target(), scope);
            if (target instanceof AvelShaderType.Array array) return array.element();
            if (target instanceof Numeric numeric && !numeric.isScalar()) return numeric.element();
            return null;
        }
        if (expression instanceof Call call) return this.call(call, scope);
        return null;
    }

    private AvelShaderType member(Member member, Function<String, AvelShaderType> scope) {
        AvelShaderType target = this.typeOf(member.target(), scope);
        if (target instanceof AvelShaderType.Struct struct) {
            AvelShaderType.Field field = struct.field(member.name());
            return field == null ? null : field.type();
        }
        if (target instanceof Numeric numeric && !numeric.isMatrix() && isSwizzle(member.name())) return AvelShaderTypes.vector(numeric.scalar(), member.name().length());
        return null;
    }

    static boolean isSwizzle(String name) {
        if (name.isEmpty() || name.length() > 4) return false;
        for (char c : name.toCharArray()) {
            if (SWIZZLE.indexOf(c) < 0) return false;
        }
        return true;
    }

    private AvelShaderType call(Call call, Function<String, AvelShaderType> scope) {
        if (call.callee() instanceof Index index && index.target() instanceof Name element) {
            AvelShaderType type = this.resolve(element.name());
            return type == null ? null : new AvelShaderType.Array(type, index.index() == null ? call.arguments().size() : length(index.index()));
        }
        if (call.callee() instanceof Member member && member.name().equals("length")) return AvelShaderType.INT;
        if (!(call.callee() instanceof Name name)) return null;
        AvelShaderType constructed = this.resolve(name.name());
        if (constructed != null) return constructed;
        List<AvelShaderType> arguments = new ArrayList<>();
        for (Expr argument : call.arguments()) arguments.add(this.typeOf(argument, scope));
        List<Declared> declared = this.functions.get(name.name());
        if (declared != null) {
            Declared best = null;
            int bestCost = Integer.MAX_VALUE;
            for (Declared signature : declared) {
                int cost = cost(signature.parameters(), arguments);
                if (cost >= 0 && cost < bestCost) {
                    best = signature;
                    bestCost = cost;
                }
            }
            if (best != null) return best.returnType();
            return declared.size() == 1 ? declared.get(0).returnType() : null;
        }
        Signature builtin = builtin(name.name(), arguments);
        return builtin == null ? null : builtin.returnType();
    }

    /** The built-in overload that takes {@code arguments} with the fewest conversions, or null when none does. */
    static Signature builtin(String name, List<AvelShaderType> arguments) {
        Signature best = null;
        int bestCost = Integer.MAX_VALUE;
        for (Signature signature : AvelShaderBuiltins.overloads(name)) {
            int cost = cost(signature.parameters(), arguments);
            if (cost >= 0 && cost < bestCost) {
                best = signature;
                bestCost = cost;
            }
        }
        return best;
    }

    /** The implicit conversions a call needs, -1 when it can't take the arguments; an unknown argument type matches anything. */
    static int cost(List<AvelShaderType> parameters, List<AvelShaderType> arguments) {
        if (parameters.size() != arguments.size()) return -1;
        int total = 0;
        for (int i = 0; i < parameters.size(); i++) {
            if (arguments.get(i) == null) continue;
            int cost = AvelShaderTypes.conversionCost(arguments.get(i), parameters.get(i));
            if (cost < 0) return -1;
            total += cost;
        }
        return total;
    }

    /** The result type of an arithmetic, bitwise or shift operator, following GLSL; null when the operands don't combine. */
    static AvelShaderType arithmetic(String operator, AvelShaderType left, AvelShaderType right) {
        if (!(left instanceof Numeric a) || !(right instanceof Numeric b)) return left.equals(right) ? left : null;
        if (operator.equals("<<") || operator.equals(">>")) return a;
        Scalar scalar = AvelShaderTypes.common(a.scalar(), b.scalar());
        if (scalar == null) return null;
        if (operator.equals("*") && a.isMatrix() && b.isVector()) return AvelShaderTypes.vector(Scalar.FLOAT, a.rows());
        if (operator.equals("*") && a.isVector() && b.isMatrix()) return AvelShaderTypes.vector(Scalar.FLOAT, b.columns());
        if (operator.equals("*") && a.isMatrix() && b.isMatrix()) return Numeric.matrix(b.columns(), a.rows());
        if (a.isScalar()) return b.withScalar(scalar);
        return a.withScalar(scalar);
    }
}
