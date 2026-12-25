package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Arm;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Assign;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Block;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Case;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Choice;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declaration;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declarator;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.DoWhile;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Empty;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ExprStmt;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.For;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.FunctionItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.If;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Index;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Jump;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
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
import java.util.List;
import java.util.Map;

/** Prints converted syntax as AvelSL text with four-space indentation, keeping the comments the source carried. */
final class AvelSourcePrinter {
    private static final Map<String, Integer> BINARY_PRECEDENCE = Map.ofEntries(Map.entry("||", 3), Map.entry("^^", 4), Map.entry("&&", 5), Map.entry("|", 6), Map.entry("^", 7), Map.entry("&", 8), Map.entry("==", 9), Map.entry("!=", 9), Map.entry("<", 10), Map.entry(">", 10), Map.entry("<=", 10), Map.entry(">=", 10), Map.entry("<<", 11), Map.entry(">>", 11), Map.entry("+", 12), Map.entry("-", 12), Map.entry("*", 13), Map.entry("/", 13), Map.entry("%", 13));
    static final String INDENT = "    ";

    private AvelSourcePrinter() {
    }

    static String expression(Expr expression) {
        StringBuilder out = new StringBuilder();
        expression(expression, 0, out);
        return out.toString();
    }

    private static int precedence(Expr expression) {
        if (expression instanceof Sequence) return 0;
        if (expression instanceof Assign) return 1;
        if (expression instanceof Ternary) return 2;
        if (expression instanceof Binary binary) return BINARY_PRECEDENCE.getOrDefault(binary.operator(), 3);
        if (expression instanceof Unary) return 14;
        if (expression instanceof Call || expression instanceof Member || expression instanceof Index || expression instanceof Postfix) return 15;
        return 16;
    }

    /** Prints {@code expression}, in parentheses when it binds looser than {@code minimum}. */
    private static void expression(Expr expression, int minimum, StringBuilder out) {
        int precedence = precedence(expression);
        boolean isWrapped = precedence < minimum;
        if (isWrapped) out.append('(');
        if (expression instanceof Literal literal) {
            out.append(literal(literal.text()));
        } else if (expression instanceof Name name) {
            out.append(name.name());
        } else if (expression instanceof Paren paren) {
            out.append('(');
            expression(paren.inner(), 0, out);
            out.append(')');
        } else if (expression instanceof Sequence sequence) {
            for (int i = 0; i < sequence.items().size(); i++) {
                if (i > 0) out.append(", ");
                expression(sequence.items().get(i), 1, out);
            }
        } else if (expression instanceof Assign assign) {
            expression(assign.target(), 2, out);
            out.append(' ').append(assign.operator()).append(' ');
            expression(assign.value(), 1, out);
        } else if (expression instanceof Ternary ternary) {
            expression(ternary.condition(), 3, out);
            out.append(" ? ");
            expression(ternary.then(), 0, out);
            out.append(" : ");
            expression(ternary.otherwise(), 1, out);
        } else if (expression instanceof Binary binary) {
            expression(binary.left(), precedence, out);
            out.append(' ').append(binary.operator()).append(' ');
            expression(binary.right(), precedence + 1, out);
        } else if (expression instanceof Unary unary) {
            out.append(unary.operator());
            boolean isDoubled = unary.operand() instanceof Unary inner && (inner.operator().startsWith(unary.operator().substring(0, 1)));
            if (isDoubled) out.append(' ');
            expression(unary.operand(), 14, out);
        } else if (expression instanceof Postfix postfix) {
            expression(postfix.operand(), 15, out);
            out.append(postfix.operator());
        } else if (expression instanceof Call call) {
            expression(call.callee(), 15, out);
            out.append('(');
            for (int i = 0; i < call.arguments().size(); i++) {
                if (i > 0) out.append(", ");
                expression(call.arguments().get(i), 1, out);
            }
            out.append(')');
        } else if (expression instanceof Member member) {
            expression(member.target(), 15, out);
            out.append('.').append(member.name());
        } else if (expression instanceof Index index) {
            expression(index.target(), 15, out);
            out.append('[');
            if (index.index() != null) expression(index.index(), 0, out);
            out.append(']');
        }
        if (isWrapped) out.append(')');
    }

    /** GLSL float suffixes and bare dots become plain AvelSL literals: {@code .5f} is {@code 0.5}. */
    static String literal(String text) {
        if (text.startsWith("0x") || text.startsWith("0X")) return text;
        String plain = text.endsWith("f") || text.endsWith("F") ? text.substring(0, text.length() - 1) : text;
        if (plain.endsWith("l") || plain.endsWith("L")) plain = plain.substring(0, plain.length() - 1);
        if (plain.startsWith(".")) plain = "0" + plain;
        if (plain.endsWith(".")) plain = plain + "0";
        plain = plain.replace(".e", ".0e").replace(".E", ".0E");
        if (plain.length() != text.length() && !plain.contains(".") && !plain.contains("e") && !plain.contains("E") && !plain.endsWith("u") && !plain.endsWith("U")) plain = plain + ".0";
        return plain;
    }

    static String type(Type type) {
        StringBuilder out = new StringBuilder(type.name());
        sizes(type.arraySizes(), out);
        return out.toString();
    }

    private static void sizes(List<Expr> sizes, StringBuilder out) {
        for (Expr size : sizes) {
            out.append('[');
            if (size != null) expression(size, 0, out);
            out.append(']');
        }
    }

    static String declarators(List<Declarator> declarators) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < declarators.size(); i++) {
            Declarator declarator = declarators.get(i);
            if (i > 0) out.append(", ");
            out.append(declarator.name());
            sizes(declarator.arraySizes(), out);
            if (declarator.initializer() != null) {
                out.append(" = ");
                expression(declarator.initializer(), 1, out);
            }
        }
        return out.toString();
    }

    static void comments(List<String> comments, String indent, StringBuilder out) {
        for (String comment : comments) {
            String[] lines = comment.split("\n", -1);
            for (int i = 0; i < lines.length; i++) out.append(i == 0 ? indent : "").append(lines[i].stripTrailing()).append('\n');
        }
    }

    private static void trailing(Note note, StringBuilder out) {
        for (String comment : note.trailing()) {
            if (comment.contains("\n")) continue;
            out.append(' ').append(comment);
        }
    }

    static void statement(Stmt statement, String indent, StringBuilder out) {
        comments(statement.note().leading(), indent, out);
        out.append(indent);
        inline(statement, indent, out);
        out.append('\n');
    }

    /** Prints a statement that starts at the current column and may continue on lines indented by {@code indent}. */
    private static void inline(Stmt statement, String indent, StringBuilder out) {
        if (statement instanceof Block block) {
            out.append('{');
            trailing(block.note(), out);
            out.append('\n');
            for (Stmt child : block.statements()) statement(child, indent + INDENT, out);
            out.append(indent).append('}');
        } else if (statement instanceof ExprStmt expressionStatement) {
            out.append(expression(expressionStatement.expression())).append(';');
            trailing(statement.note(), out);
        } else if (statement instanceof Declaration declaration) {
            for (String qualifier : declaration.qualifiers()) out.append(qualifier).append(' ');
            out.append(type(declaration.type())).append(' ').append(declarators(declaration.declarators())).append(';');
            trailing(statement.note(), out);
        } else if (statement instanceof If branch) {
            out.append("if (").append(expression(branch.condition())).append(") ");
            body(branch.then(), indent, out);
            if (branch.otherwise() == null) return;
            out.append(branch.then() instanceof Block ? " " : "\n" + indent).append("else ");
            if (branch.otherwise() instanceof If) inline(branch.otherwise(), indent, out);
            else body(branch.otherwise(), indent, out);
        } else if (statement instanceof For loop) {
            out.append("for (");
            if (loop.initializer() == null) out.append(';');
            else inline(loop.initializer(), indent, out);
            out.append(loop.condition() == null ? " " : " " + expression(loop.condition())).append(';');
            if (loop.step() != null) out.append(' ').append(expression(loop.step()));
            out.append(") ");
            body(loop.body(), indent, out);
        } else if (statement instanceof While loop) {
            out.append("while (").append(expression(loop.condition())).append(") ");
            body(loop.body(), indent, out);
        } else if (statement instanceof DoWhile loop) {
            out.append("do ");
            body(loop.body(), indent, out);
            out.append(" while (").append(expression(loop.condition())).append(");");
        } else if (statement instanceof Switch choice) {
            out.append("switch (").append(expression(choice.value())).append(") {\n");
            for (Stmt child : choice.body()) statement(child, child instanceof Case ? indent + INDENT : indent + INDENT + INDENT, out);
            out.append(indent).append('}');
        } else if (statement instanceof Case label) {
            out.append(label.value() == null ? "default:" : "case " + expression(label.value()) + ":");
        } else if (statement instanceof Jump jump) {
            out.append(jump.keyword());
            if (jump.value() != null) out.append(' ').append(expression(jump.value()));
            out.append(';');
            trailing(statement.note(), out);
        } else if (statement instanceof Empty) {
            out.append(';');
        } else if (statement instanceof Choice choice) {
            for (int i = 0; i < choice.arms().size(); i++) {
                Arm<Stmt> arm = choice.arms().get(i);
                if (i > 0) out.append(" else ");
                if (arm.condition() != null) out.append("if (").append(expression(arm.condition())).append(") ");
                inline(new Block(arm.body(), Note.NONE), indent, out);
            }
        }
    }

    private static void body(Stmt body, String indent, StringBuilder out) {
        if (body instanceof Block) {
            inline(body, indent, out);
            return;
        }
        out.append("{\n");
        statement(body, indent + INDENT, out);
        out.append(indent).append('}');
    }

    static String function(FunctionItem function) {
        StringBuilder out = new StringBuilder();
        comments(function.note().leading(), "", out);
        out.append(type(function.returnType())).append(' ').append(function.name()).append('(');
        for (int i = 0; i < function.parameters().size(); i++) {
            Parameter parameter = function.parameters().get(i);
            if (i > 0) out.append(", ");
            for (String qualifier : parameter.qualifiers()) out.append(qualifier).append(' ');
            out.append(type(parameter.type()));
            if (parameter.name() != null) out.append(' ').append(parameter.name());
            sizes(parameter.arraySizes(), out);
        }
        out.append(") ");
        inline(function.body(), "", out);
        out.append('\n');
        return out.toString();
    }

    static String variable(VariableItem variable) {
        StringBuilder out = new StringBuilder();
        comments(variable.note().leading(), "", out);
        for (String qualifier : variable.qualifiers()) out.append(qualifier).append(' ');
        out.append(type(variable.type())).append(' ').append(declarators(variable.declarators())).append(';');
        trailing(variable.note(), out);
        return out.append('\n').toString();
    }

    static String struct(StructItem struct) {
        StringBuilder out = new StringBuilder();
        comments(struct.note().leading(), "", out);
        out.append("struct ").append(struct.name()).append(" {\n");
        for (Declaration field : struct.fields()) statement(field, INDENT, out);
        return out.append("};\n").toString();
    }
}
