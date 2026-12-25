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
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ExprStmt;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.For;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.FunctionItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.If;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Jump;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Note;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Postfix;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Stmt;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Switch;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Ternary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Unary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.While;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Folds code that turned constant once the uniforms Avel does not provide read 0: comparisons and logic over literals,
 * calls of parameterless functions that return a literal, bool locals set once from a literal, and the branches such
 * conditions rule out. Arithmetic over authored literals keeps its spelling; only a product with a zero literal folds.
 */
final class AvelSourceFolder {
    private static final Name TRUE = new Name("true");
    private static final Name FALSE = new Name("false");
    private static final Set<String> COMPARISONS = Set.of("==", "!=", "<", ">", "<=", ">=");

    /** Parameterless functions by name, with the literal they return. */
    private final Map<String, Expr> constantCalls = new HashMap<>();

    /** Folds {@code functions}, again while folding turns another function into one that returns a literal. */
    List<FunctionItem> functions(List<FunctionItem> functions) {
        List<FunctionItem> folded = functions;
        boolean hasNewConstant = true;
        while (hasNewConstant) {
            List<FunctionItem> next = new ArrayList<>(folded.size());
            for (FunctionItem function : folded) next.add(this.function(function));
            folded = next;
            hasNewConstant = false;
            for (FunctionItem function : folded) {
                Expr returned = function.parameters().isEmpty() ? returnedConstant(function.body()) : null;
                if (returned != null && this.constantCalls.putIfAbsent(function.name(), returned) == null) hasNewConstant = true;
            }
        }
        return folded;
    }

    FunctionItem function(FunctionItem function) {
        Set<String> unsafe = new HashSet<>();
        Map<String, Integer> declared = new HashMap<>();
        collectNames(function.body(), unsafe, declared);
        for (Map.Entry<String, Integer> name : declared.entrySet()) {
            if (name.getValue() > 1) unsafe.add(name.getKey());
        }
        return function.withBody((Block) this.statement(function.body(), new HashMap<>(), unsafe));
    }

    Expr expression(Expr expression) {
        return this.expression(expression, Map.of());
    }

    private Expr expression(Expr expression, Map<String, Expr> known) {
        return AvelSourceSyntax.map(expression, node -> this.node(node, known));
    }

    /** The folded statement, or null when nothing of it can run. */
    private Stmt statement(Stmt statement, Map<String, Expr> known, Set<String> unsafe) {
        if (statement instanceof Block block) {
            List<Stmt> statements = new ArrayList<>(block.statements().size());
            for (Stmt child : block.statements()) {
                Stmt folded = this.statement(child, known, unsafe);
                if (folded != null) statements.add(folded);
            }
            return new Block(statements, block.note());
        }
        if (statement instanceof ExprStmt expressionStatement) return new ExprStmt(this.expression(expressionStatement.expression(), known), statement.note());
        if (statement instanceof Declaration declaration) {
            List<Declarator> declarators = new ArrayList<>();
            for (Declarator declarator : declaration.declarators()) {
                Expr initializer = declarator.initializer() == null ? null : this.expression(declarator.initializer(), known);
                boolean isKnown = declaration.type().name().equals("bool") && declarator.arraySizes().isEmpty() && (TRUE.equals(initializer) || FALSE.equals(initializer)) && !unsafe.contains(declarator.name());
                if (isKnown) known.put(declarator.name(), initializer);
                declarators.add(new Declarator(declarator.name(), declarator.arraySizes(), initializer));
            }
            return new Declaration(declaration.qualifiers(), declaration.type(), declarators, statement.note());
        }
        if (statement instanceof If branch) {
            Expr condition = this.expression(branch.condition(), known);
            if (TRUE.equals(condition)) return this.statement(branch.then(), known, unsafe);
            if (FALSE.equals(condition)) return branch.otherwise() == null ? null : this.statement(branch.otherwise(), known, unsafe);
            Stmt then = this.statement(branch.then(), known, unsafe);
            Stmt otherwise = branch.otherwise() == null ? null : this.statement(branch.otherwise(), known, unsafe);
            return new If(condition, then == null ? new Block(List.of(), Note.NONE) : then, otherwise, statement.note());
        }
        if (statement instanceof For loop) {
            Expr condition = loop.condition() == null ? null : this.expression(loop.condition(), known);
            if (FALSE.equals(condition) && (loop.initializer() == null || loop.initializer() instanceof Declaration)) return null;
            Stmt initializer = loop.initializer() == null ? null : this.statement(loop.initializer(), known, unsafe);
            Expr step = loop.step() == null ? null : this.expression(loop.step(), known);
            return new For(initializer, condition, step, this.body(loop.body(), known, unsafe), statement.note());
        }
        if (statement instanceof While loop) {
            Expr condition = this.expression(loop.condition(), known);
            return FALSE.equals(condition) ? null : new While(condition, this.body(loop.body(), known, unsafe), statement.note());
        }
        if (statement instanceof DoWhile loop) return new DoWhile(this.body(loop.body(), known, unsafe), this.expression(loop.condition(), known), statement.note());
        if (statement instanceof Switch choice) {
            List<Stmt> body = new ArrayList<>();
            for (Stmt child : choice.body()) {
                Stmt folded = this.statement(child, known, unsafe);
                if (folded != null) body.add(folded);
            }
            return new Switch(this.expression(choice.value(), known), body, statement.note());
        }
        if (statement instanceof Case label) return label.value() == null ? label : new Case(this.expression(label.value(), known), statement.note());
        if (statement instanceof Jump jump) return jump.value() == null ? jump : new Jump(jump.keyword(), this.expression(jump.value(), known), statement.note());
        if (statement instanceof Choice choice) {
            List<Arm<Stmt>> arms = new ArrayList<>();
            for (Arm<Stmt> arm : choice.arms()) {
                List<Stmt> body = new ArrayList<>();
                for (Stmt child : arm.body()) {
                    Stmt folded = this.statement(child, known, unsafe);
                    if (folded != null) body.add(folded);
                }
                arms.add(new Arm<>(arm.condition(), body));
            }
            return new Choice(arms, statement.note());
        }
        return statement;
    }

    private Stmt body(Stmt body, Map<String, Expr> known, Set<String> unsafe) {
        Stmt folded = this.statement(body, known, unsafe);
        return folded == null ? new Block(List.of(), Note.NONE) : folded;
    }

    private Expr node(Expr node, Map<String, Expr> known) {
        if (node instanceof Name name) return known.getOrDefault(name.name(), node);
        if (node instanceof Paren paren) return isConstant(paren.inner()) ? paren.inner() : node;
        if (node instanceof Call call && call.callee() instanceof Name callee) {
            if (call.arguments().isEmpty() && this.constantCalls.containsKey(callee.name())) return this.constantCalls.get(callee.name());
            if (call.arguments().size() == 1 && call.arguments().get(0) instanceof Literal literal && isZero(literal)) {
                if (callee.name().equals("float")) return new Literal("0.0");
                if (callee.name().equals("int")) return new Literal("0");
            }
            return node;
        }
        if (node instanceof Unary unary && unary.operator().equals("!")) {
            if (TRUE.equals(unary.operand())) return FALSE;
            if (FALSE.equals(unary.operand())) return TRUE;
            return node;
        }
        if (node instanceof Ternary ternary) {
            if (TRUE.equals(ternary.condition())) return ternary.then();
            if (FALSE.equals(ternary.condition())) return ternary.otherwise();
            return node;
        }
        if (node instanceof Binary binary) return binary(binary);
        return node;
    }

    private static Expr binary(Binary binary) {
        Expr left = binary.left();
        Expr right = binary.right();
        switch (binary.operator()) {
            case "&&" -> {
                if (FALSE.equals(left) || FALSE.equals(right) && isPure(left)) return FALSE;
                if (TRUE.equals(left)) return right;
                if (TRUE.equals(right)) return left;
                return binary;
            }
            case "||" -> {
                if (TRUE.equals(left) || TRUE.equals(right) && isPure(left)) return TRUE;
                if (FALSE.equals(left)) return right;
                if (FALSE.equals(right)) return left;
                return binary;
            }
            default -> {
            }
        }
        if (isBool(left) && isBool(right) && (binary.operator().equals("==") || binary.operator().equals("!="))) return left.equals(right) == binary.operator().equals("==") ? TRUE : FALSE;
        if (!(left instanceof Literal leftLiteral) || !(right instanceof Literal rightLiteral)) return binary;
        Double x = number(leftLiteral);
        Double y = number(rightLiteral);
        if (x == null || y == null) return binary;
        if (COMPARISONS.contains(binary.operator())) {
            boolean holds = switch (binary.operator()) {
                case "==" -> x.doubleValue() == y.doubleValue();
                case "!=" -> x.doubleValue() != y.doubleValue();
                case "<" -> x < y;
                case ">" -> x > y;
                case "<=" -> x <= y;
                default -> x >= y;
            };
            return holds ? TRUE : FALSE;
        }
        if (binary.operator().equals("*") && (x == 0 || y == 0)) return isFloat(leftLiteral) || isFloat(rightLiteral) ? new Literal("0.0") : new Literal("0");
        return binary;
    }

    private static Expr returnedConstant(Block body) {
        if (body.statements().size() != 1 || !(body.statements().get(0) instanceof Jump jump) || !jump.keyword().equals("return")) return null;
        return isConstant(jump.value()) ? jump.value() : null;
    }

    private static boolean isConstant(Expr expression) {
        return expression instanceof Literal || isBool(expression);
    }

    private static boolean isBool(Expr expression) {
        return TRUE.equals(expression) || FALSE.equals(expression);
    }

    private static boolean isZero(Literal literal) {
        Double value = number(literal);
        return value != null && value == 0;
    }

    private static boolean isFloat(Literal literal) {
        String text = literal.text().toLowerCase();
        return !text.startsWith("0x") && (text.contains(".") || text.contains("e") || text.endsWith("f"));
    }

    /** The value of a numeric literal, or null for a spelling this folder does not read. */
    private static Double number(Literal literal) {
        String text = literal.text().toLowerCase();
        if (text.startsWith("0x")) return null;
        if (text.endsWith("f") || text.endsWith("u")) text = text.substring(0, text.length() - 1);
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** Whether evaluating {@code expression} can change anything: no assignment, increment or call. */
    private static boolean isPure(Expr expression) {
        boolean[] isPure = {true};
        AvelSourceSyntax.walk(expression, node -> {
            if (node instanceof Assign || node instanceof Postfix || node instanceof Call || node instanceof Unary unary && (unary.operator().equals("++") || unary.operator().equals("--"))) isPure[0] = false;
        });
        return isPure[0];
    }

    /** Collects names a statement may write (assigned, incremented or handed to a call) and how often each is declared. */
    private static void collectNames(Stmt statement, Set<String> written, Map<String, Integer> declared) {
        AvelSourceSyntax.expressions(statement, expression -> AvelSourceSyntax.walk(expression, node -> {
            if (node instanceof Assign assign) written.add(AvelProgramTranslator.rootName(assign.target()));
            else if (node instanceof Postfix postfix) written.add(AvelProgramTranslator.rootName(postfix.operand()));
            else if (node instanceof Unary unary && (unary.operator().equals("++") || unary.operator().equals("--"))) written.add(AvelProgramTranslator.rootName(unary.operand()));
            else if (node instanceof Call call) {
                for (Expr argument : call.arguments()) written.add(AvelProgramTranslator.rootName(argument));
            }
        }));
        collectDeclared(statement, declared);
    }

    private static void collectDeclared(Stmt statement, Map<String, Integer> declared) {
        if (statement instanceof Declaration declaration) {
            for (Declarator declarator : declaration.declarators()) declared.merge(declarator.name(), 1, Integer::sum);
        } else if (statement instanceof Block block) {
            for (Stmt child : block.statements()) collectDeclared(child, declared);
        } else if (statement instanceof If branch) {
            collectDeclared(branch.then(), declared);
            if (branch.otherwise() != null) collectDeclared(branch.otherwise(), declared);
        } else if (statement instanceof For loop) {
            if (loop.initializer() != null) collectDeclared(loop.initializer(), declared);
            collectDeclared(loop.body(), declared);
        } else if (statement instanceof While loop) {
            collectDeclared(loop.body(), declared);
        } else if (statement instanceof DoWhile loop) {
            collectDeclared(loop.body(), declared);
        } else if (statement instanceof Switch choice) {
            for (Stmt child : choice.body()) collectDeclared(child, declared);
        } else if (statement instanceof Choice choice) {
            for (Arm<Stmt> arm : choice.arms()) {
                for (Stmt child : arm.body()) collectDeclared(child, declared);
            }
        }
    }
}
