package dev.elifian.avel.common.shader.syntax;

import dev.elifian.avel.common.shader.ir.AvelShaderIr.BinaryOperator;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.UnaryOperator;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * The syntax tree of one AvelSL file, as written and before any name is resolved. Whether {@code name(...)} constructs a
 * type or calls a function, and whether {@code a.b} is a field, a swizzle, a stage built-in or a name of an imported
 * module, is decided by the checker.
 */
public final class AvelShaderSyntax {
    private AvelShaderSyntax() {
    }

    /** A parsed file; {@code declarations} keep source order, which decides pass and layer order. */
    public record File(String path, List<Declaration> declarations) {
    }

    public sealed interface Declaration {
        AvelShaderLocation location();
    }

    /** A type as written: {@code name} may be qualified by an import alias ({@code sky.Ray}); a null dimension is {@code []}. */
    public record TypeRef(String name, List<Expression> dimensions, AvelShaderLocation location) {
    }

    /** A pack attribute; {@code condition} is the parsed argument of a {@code when(...)} attribute and null for every other one. */
    public record Attribute(String name, List<String> arguments, Expression condition, AvelShaderLocation location) {
    }

    /** {@code alias} is null for an import that brings the exported names in unqualified. */
    public record Import(String path, String alias, AvelShaderLocation location) implements Declaration {
    }

    public record Option(String name, TypeRef type, boolean isLive, Expression value, List<Attribute> attributes, AvelShaderLocation location) implements Declaration {
    }

    public record Target(String name, String format, List<Attribute> attributes, AvelShaderLocation location) implements Declaration {
    }

    public record Image(String name, String format, List<Attribute> attributes, AvelShaderLocation location) implements Declaration {
    }

    public record Field(TypeRef type, String name, AvelShaderLocation location) {
    }

    public record Buffer(String name, List<Field> members, List<Attribute> attributes, AvelShaderLocation location) implements Declaration {
    }

    /**
     * A texture. {@code texture name = "file" ...;} has a path {@code value}, {@code texture name = 3;} a core shader unit;
     * a host-bound texture ({@code texture sampler2DShadow shadowtex0HW;}) has a {@code type} and no value. {@code type} is
     * null when the value decides it, {@code value} null for host-bound textures.
     */
    public record Texture(String name, TypeRef type, String value, List<Attribute> attributes, AvelShaderLocation location) implements Declaration {
    }

    /**
     * A uniform. {@code expression} is the source text after {@code =}, evaluated on the CPU (a custom uniform expression in
     * a pack, a default value in a core shader), and null for a uniform the host provides.
     */
    public record Uniform(TypeRef type, String name, String expression, boolean isExtern, AvelShaderLocation location) implements Declaration {
    }

    /** {@code shared T name[N];}: work group memory of the compute stages that read it. */
    public record Shared(TypeRef type, String name, AvelShaderLocation location) implements Declaration {
    }

    /** A CPU-side variable of the custom uniform expression language; invisible to shader code. */
    public record Variable(TypeRef type, String name, String expression, AvelShaderLocation location) implements Declaration {
    }

    public record Dimension(String name, List<String> ids, AvelShaderLocation location) implements Declaration {
    }

    /**
     * A {@code blocks}, {@code items} or {@code entities} declaration; {@code keyword} is the word it starts with, {@code number}
     * the value written after {@code =}, null when the loader picks it.
     */
    public record Materials(String keyword, String name, List<String> ids, @Nullable String number, AvelShaderLocation location) implements Declaration {
    }

    public record Setting(String key, String value, AvelShaderLocation location) {
    }

    /** A {@code world}, {@code shadow} or {@code menu} block; {@code block} is its keyword. */
    public record Settings(String block, List<Setting> settings, AvelShaderLocation location) implements Declaration {
    }

    /** A profile of the option menu; {@code parent} is the profile it extends, null for none; {@code values} sets options by name. */
    public record Profile(String name, String parent, List<Setting> values, AvelShaderLocation location) implements Declaration {
    }

    /** A screen of the option menu with the words between its braces. */
    public record Screen(String name, List<Attribute> attributes, List<ScreenItem> items, AvelShaderLocation location) implements Declaration {
    }

    public record ScreenItem(String name, AvelShaderLocation location) {
    }

    /** The menu texts of one language; each setting maps a lang key to its unquoted text. */
    public record Text(String language, List<Setting> texts, AvelShaderLocation location) implements Declaration {
    }

    public record Struct(String name, List<String> interfaces, List<Field> fields, List<Function> methods, boolean isPrivate, AvelShaderLocation location) implements Declaration {
    }

    /** An interface; its methods have no body. */
    public record Interface(String name, List<Function> methods, boolean isPrivate, AvelShaderLocation location) implements Declaration {
    }

    public record Constant(TypeRef type, String name, Expression value, boolean isPrivate, AvelShaderLocation location) implements Declaration {
    }

    public record TypeParameter(String name, List<String> bounds, AvelShaderLocation location) {
    }

    /** {@code qualifier} is {@code in}, {@code out}, {@code inout}, {@code const} or empty. */
    public record Parameter(String qualifier, TypeRef type, String name, AvelShaderLocation location) {
    }

    /** A function or method; {@code body} is null for an interface requirement. */
    public record Function(TypeRef returnType, String name, List<TypeParameter> typeParameters, List<Parameter> parameters, Block body, boolean isPrivate, AvelShaderLocation location) implements Declaration {
    }

    /** A stage block such as {@code compute(8, 8) { ... }}; {@code layout} holds the words in its parentheses. */
    public record StageBlock(String stage, List<String> layout, Block body, AvelShaderLocation location) {
    }

    public record Pass(String name, List<Attribute> attributes, List<StageBlock> stages, AvelShaderLocation location) implements Declaration {
    }

    /** A menu layer; {@code body} is null for a colour or texture layer. */
    public record Layer(String name, List<Attribute> attributes, Block body, AvelShaderLocation location) implements Declaration {
    }

    /** A core shader block of a mod shader. */
    public record Shader(List<Attribute> attributes, List<StageBlock> stages, AvelShaderLocation location) implements Declaration {
    }

    public sealed interface Expression {
        AvelShaderLocation location();
    }

    public enum LiteralKind { BOOL, INT, UINT, FLOAT }

    public record Literal(LiteralKind kind, String text, AvelShaderLocation location) implements Expression {
    }

    public record Name(String name, AvelShaderLocation location) implements Expression {
    }

    public record Member(Expression base, String name, AvelShaderLocation location) implements Expression {
    }

    /** {@code index} is null only for the {@code []} of an unsized array constructor, {@code float[](...)}. */
    public record Index(Expression base, Expression index, AvelShaderLocation location) implements Expression {
    }

    public record Call(Expression callee, List<Expression> arguments, AvelShaderLocation location) implements Expression {
    }

    public record Unary(UnaryOperator operator, Expression operand, AvelShaderLocation location) implements Expression {
    }

    public record Binary(BinaryOperator operator, Expression left, Expression right, AvelShaderLocation location) implements Expression {
    }

    /** {@code operator} is null for plain {@code =}. */
    public record Assign(BinaryOperator operator, Expression target, Expression value, AvelShaderLocation location) implements Expression {
    }

    public record Conditional(Expression condition, Expression whenTrue, Expression whenFalse, AvelShaderLocation location) implements Expression {
    }

    public sealed interface Statement {
        AvelShaderLocation location();
    }

    public record Block(List<Statement> statements, AvelShaderLocation location) implements Statement {
    }

    /** {@code dimensions} of a declarator are the C-style array sizes after its name; {@code initializer} may be null. */
    public record Declarator(String name, List<Expression> dimensions, Expression initializer, AvelShaderLocation location) {
    }

    /** A local declaration; {@code qualifiers} hold {@code const}, {@code out}, {@code flat}, {@code noperspective}, {@code smooth} and {@code patch} as written. */
    public record VariableDeclaration(List<String> qualifiers, TypeRef type, List<Declarator> declarators, AvelShaderLocation location) implements Statement {
    }

    public record ExpressionStatement(Expression expression, AvelShaderLocation location) implements Statement {
    }

    /** {@code otherwise} is null without an {@code else}. */
    public record If(Expression condition, Statement then, Statement otherwise, AvelShaderLocation location) implements Statement {
    }

    /** {@code init}, {@code condition} and {@code update} are null when omitted. */
    public record For(Statement init, Expression condition, Expression update, Statement body, AvelShaderLocation location) implements Statement {
    }

    public record While(Expression condition, Statement body, AvelShaderLocation location) implements Statement {
    }

    public record DoWhile(Statement body, Expression condition, AvelShaderLocation location) implements Statement {
    }

    public record Case(List<Expression> labels, boolean isDefault, List<Statement> statements, AvelShaderLocation location) {
    }

    public record Switch(Expression selector, List<Case> cases, AvelShaderLocation location) implements Statement {
    }

    /** {@code value} is null for a bare {@code return;}. */
    public record Return(Expression value, AvelShaderLocation location) implements Statement {
    }

    public record Discard(AvelShaderLocation location) implements Statement {
    }

    public record Break(AvelShaderLocation location) implements Statement {
    }

    public record Continue(AvelShaderLocation location) implements Statement {
    }
}
