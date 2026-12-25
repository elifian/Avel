package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The GLSL syntax tree the converter rewrites into AvelSL; statements and declarations keep the comments around them. */
final class AvelSourceSyntax {
    private AvelSourceSyntax() {
    }

    /** Comments on the lines before a node and after it on its last line. */
    record Note(List<String> leading, List<String> trailing) {
        static final Note NONE = new Note(List.of(), List.of());
    }

    /** A macro definition; {@code parameters} is null for an object-like macro. */
    record Macro(String name, List<String> parameters, List<Token> body, String file, int line, List<String> comments) {
        boolean isFunctionLike() {
            return this.parameters != null;
        }
    }

    /** Preprocessor output: code tokens, the borders of an {@code #if} over pack options, and macro definitions. */
    sealed interface Piece {
    }

    record Code(Token token) implements Piece {
    }

    /** Opens an option conditional; {@code condition} is an AvelSL boolean over options. */
    record Open(Expr condition, String file, int line) implements Piece {
    }

    /** Starts the next branch; a null condition is {@code #else}. */
    record Next(Expr condition) implements Piece {
    }

    record Close() implements Piece {
    }

    record Define(Macro macro) implements Piece {
    }

    sealed interface Expr {
    }

    record Literal(String text) implements Expr {
    }

    record Name(String name) implements Expr {
    }

    /** A call or constructor; an array constructor has an {@link Index} callee such as {@code vec2[4]}. */
    record Call(Expr callee, List<Expr> arguments) implements Expr {
    }

    record Member(Expr target, String name) implements Expr {
    }

    /** {@code index} is null for an unsized array type such as {@code float[]}. */
    record Index(Expr target, Expr index) implements Expr {
    }

    record Unary(String operator, Expr operand) implements Expr {
    }

    record Postfix(String operator, Expr operand) implements Expr {
    }

    record Binary(String operator, Expr left, Expr right) implements Expr {
    }

    record Assign(String operator, Expr target, Expr value) implements Expr {
    }

    record Ternary(Expr condition, Expr then, Expr otherwise) implements Expr {
    }

    record Paren(Expr inner) implements Expr {
    }

    record Sequence(List<Expr> items) implements Expr {
    }

    /** A type; {@code arraySizes} holds null for {@code []}. */
    record Type(String name, List<Expr> arraySizes) {
        static Type of(String name) {
            return new Type(name, List.of());
        }
    }

    record Declarator(String name, List<Expr> arraySizes, Expr initializer) {
    }

    record Arm<T>(Expr condition, List<T> body) {
    }

    sealed interface Stmt {
        Note note();
    }

    record Block(List<Stmt> statements, Note note) implements Stmt {
    }

    record ExprStmt(Expr expression, Note note) implements Stmt {
    }

    record Declaration(List<String> qualifiers, Type type, List<Declarator> declarators, Note note) implements Stmt {
    }

    record If(Expr condition, Stmt then, Stmt otherwise, Note note) implements Stmt {
    }

    record For(Stmt initializer, Expr condition, Expr step, Stmt body, Note note) implements Stmt {
    }

    record While(Expr condition, Stmt body, Note note) implements Stmt {
    }

    record DoWhile(Stmt body, Expr condition, Note note) implements Stmt {
    }

    record Switch(Expr value, List<Stmt> body, Note note) implements Stmt {
    }

    /** A {@code case} label, or {@code default} when {@code value} is null. */
    record Case(Expr value, Note note) implements Stmt {
    }

    /** {@code return}, {@code break}, {@code continue} or {@code discard}; only a return has a value. */
    record Jump(String keyword, Expr value, Note note) implements Stmt {
    }

    record Empty(Note note) implements Stmt {
    }

    /** Statements under an {@code #if} over options. */
    record Choice(List<Arm<Stmt>> arms, Note note) implements Stmt {
    }

    sealed interface Item {
        String file();

        int line();

        Note note();
    }

    record Parameter(List<String> qualifiers, Type type, String name, List<Expr> arraySizes) {
    }

    record FunctionItem(Type returnType, String name, List<Parameter> parameters, Block body, String file, int line, Note note) implements Item {
        FunctionItem withBody(Block other) {
            return new FunctionItem(this.returnType, this.name, this.parameters, other, this.file, this.line, this.note);
        }

        FunctionItem withNote(Note other) {
            return new FunctionItem(this.returnType, this.name, this.parameters, this.body, this.file, this.line, other);
        }
    }

    /** A global variable, constant, uniform, varying or attribute; {@code layout} is the text inside {@code layout(...)}. */
    record VariableItem(List<String> qualifiers, String layout, Type type, List<Declarator> declarators, String file, int line, Note note) implements Item {
        boolean has(String qualifier) {
            return this.qualifiers.contains(qualifier);
        }
    }

    record StructItem(String name, List<Declaration> fields, String file, int line, Note note) implements Item {
    }

    /** A uniform or storage block. */
    record BlockItem(List<String> qualifiers, String layout, String name, List<Declaration> fields, String instance, String file, int line, Note note) implements Item {
    }

    /** {@code layout(...) in;}, the work group size of a compute shader. */
    record LayoutItem(String layout, String file, int line, Note note) implements Item {
    }

    record DefineItem(Macro macro, String file, int line, Note note) implements Item {
    }

    record ChoiceItem(List<Arm<Item>> arms, String file, int line, Note note) implements Item {
    }

    /** Rebuilds an expression bottom-up, giving every node to {@code rewrite} after its children. */
    static Expr map(Expr expression, UnaryOperator<Expr> rewrite) {
        if (expression == null) return null;
        Expr rebuilt;
        if (expression instanceof Call call) {
            List<Expr> arguments = new ArrayList<>();
            for (Expr argument : call.arguments()) arguments.add(map(argument, rewrite));
            rebuilt = new Call(map(call.callee(), rewrite), arguments);
        } else if (expression instanceof Member member) {
            rebuilt = new Member(map(member.target(), rewrite), member.name());
        } else if (expression instanceof Index index) {
            rebuilt = new Index(map(index.target(), rewrite), map(index.index(), rewrite));
        } else if (expression instanceof Unary unary) {
            rebuilt = new Unary(unary.operator(), map(unary.operand(), rewrite));
        } else if (expression instanceof Postfix postfix) {
            rebuilt = new Postfix(postfix.operator(), map(postfix.operand(), rewrite));
        } else if (expression instanceof Binary binary) {
            rebuilt = new Binary(binary.operator(), map(binary.left(), rewrite), map(binary.right(), rewrite));
        } else if (expression instanceof Assign assign) {
            rebuilt = new Assign(assign.operator(), map(assign.target(), rewrite), map(assign.value(), rewrite));
        } else if (expression instanceof Ternary ternary) {
            rebuilt = new Ternary(map(ternary.condition(), rewrite), map(ternary.then(), rewrite), map(ternary.otherwise(), rewrite));
        } else if (expression instanceof Paren paren) {
            rebuilt = new Paren(map(paren.inner(), rewrite));
        } else if (expression instanceof Sequence sequence) {
            List<Expr> items = new ArrayList<>();
            for (Expr item : sequence.items()) items.add(map(item, rewrite));
            rebuilt = new Sequence(items);
        } else {
            rebuilt = expression;
        }
        return rewrite.apply(rebuilt);
    }

    /** Visits every expression of a statement tree in source order, without descending into the expressions themselves. */
    static void expressions(Stmt statement, Consumer<Expr> visitor) {
        expressions(statement, visitor, true);
    }

    /** Like {@link #expressions(Stmt, Consumer)}; {@code intoChoices} false skips the option branches of {@link Choice}s. */
    static void expressions(Stmt statement, Consumer<Expr> visitor, boolean intoChoices) {
        if (statement instanceof Block block) {
            for (Stmt child : block.statements()) expressions(child, visitor, intoChoices);
        } else if (statement instanceof ExprStmt expressionStatement) {
            visitor.accept(expressionStatement.expression());
        } else if (statement instanceof Declaration declaration) {
            for (Expr size : declaration.type().arraySizes()) {
                if (size != null) visitor.accept(size);
            }
            for (Declarator declarator : declaration.declarators()) {
                for (Expr size : declarator.arraySizes()) {
                    if (size != null) visitor.accept(size);
                }
                if (declarator.initializer() != null) visitor.accept(declarator.initializer());
            }
        } else if (statement instanceof If branch) {
            visitor.accept(branch.condition());
            expressions(branch.then(), visitor, intoChoices);
            if (branch.otherwise() != null) expressions(branch.otherwise(), visitor, intoChoices);
        } else if (statement instanceof For loop) {
            if (loop.initializer() != null) expressions(loop.initializer(), visitor, intoChoices);
            if (loop.condition() != null) visitor.accept(loop.condition());
            if (loop.step() != null) visitor.accept(loop.step());
            expressions(loop.body(), visitor, intoChoices);
        } else if (statement instanceof While loop) {
            visitor.accept(loop.condition());
            expressions(loop.body(), visitor, intoChoices);
        } else if (statement instanceof DoWhile loop) {
            expressions(loop.body(), visitor, intoChoices);
            visitor.accept(loop.condition());
        } else if (statement instanceof Switch choice) {
            visitor.accept(choice.value());
            for (Stmt child : choice.body()) expressions(child, visitor, intoChoices);
        } else if (statement instanceof Case label) {
            if (label.value() != null) visitor.accept(label.value());
        } else if (statement instanceof Jump jump) {
            if (jump.value() != null) visitor.accept(jump.value());
        } else if (statement instanceof Choice choice && intoChoices) {
            for (Arm<Stmt> arm : choice.arms()) {
                if (arm.condition() != null) visitor.accept(arm.condition());
                for (Stmt child : arm.body()) expressions(child, visitor, intoChoices);
            }
        }
    }

    /** Visits every node of an expression, parents first. */
    static void walk(Expr expression, Consumer<Expr> visitor) {
        if (expression == null) return;
        visitor.accept(expression);
        if (expression instanceof Call call) {
            walk(call.callee(), visitor);
            for (Expr argument : call.arguments()) walk(argument, visitor);
        } else if (expression instanceof Member member) {
            walk(member.target(), visitor);
        } else if (expression instanceof Index index) {
            walk(index.target(), visitor);
            walk(index.index(), visitor);
        } else if (expression instanceof Unary unary) {
            walk(unary.operand(), visitor);
        } else if (expression instanceof Postfix postfix) {
            walk(postfix.operand(), visitor);
        } else if (expression instanceof Binary binary) {
            walk(binary.left(), visitor);
            walk(binary.right(), visitor);
        } else if (expression instanceof Assign assign) {
            walk(assign.target(), visitor);
            walk(assign.value(), visitor);
        } else if (expression instanceof Ternary ternary) {
            walk(ternary.condition(), visitor);
            walk(ternary.then(), visitor);
            walk(ternary.otherwise(), visitor);
        } else if (expression instanceof Paren paren) {
            walk(paren.inner(), visitor);
        } else if (expression instanceof Sequence sequence) {
            for (Expr item : sequence.items()) walk(item, visitor);
        }
    }
}
