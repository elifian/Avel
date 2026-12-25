package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Kind;
import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Token;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Arm;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Assign;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Block;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.BlockItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Case;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Choice;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.ChoiceItem;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Close;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Code;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declaration;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Declarator;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Define;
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
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Member;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Next;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Note;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Open;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Parameter;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Piece;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses preprocessed GLSL into {@link AvelSourceSyntax}. An option conditional that adds an operand or an else branch is
 * folded into a ternary or the if condition; one that otherwise does not wrap whole declarations or statements is lifted:
 * the declaration or statement around it is repeated in every branch.
 */
final class AvelSourceParser {
    /** The parameter qualifiers AvelSL keeps; {@code const} and memory qualifiers add nothing a checked function needs. */
    private static final Set<String> DIRECTIONS = Set.of("in", "out", "inout");
    static final Set<String> QUALIFIERS = Set.of("const", "uniform", "varying", "attribute", "in", "out", "inout", "flat", "smooth", "noperspective", "centroid", "invariant", "buffer", "shared", "readonly", "writeonly", "coherent", "restrict", "volatile", "precise", "patch", "sample");
    private static final Set<String> PRECISIONS = Set.of("highp", "mediump", "lowp");
    private static final List<Set<String>> BINARY_LEVELS = List.of(Set.of("||"), Set.of("^^"), Set.of("&&"), Set.of("|"), Set.of("^"), Set.of("&"), Set.of("==", "!="), Set.of("<", ">", "<=", ">="), Set.of("<<", ">>"), Set.of("+", "-"), Set.of("*", "/", "%"));
    private static final Set<String> ASSIGNMENTS = Set.of("=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=");
    private static final int LIFT_LIMIT = 400;
    private static final Set<String> OPERAND_OPERATORS = Set.of("+", "-", "||", "&&");
    private static final Set<String> SEPARATORS = Set.of("(", ")", "[", "]", ",", ";", "?", ":", "return");
    /** Stands for the zero of the other branch's type in a ternary built from an optional operand; the translator types it. */
    static final String ZERO = "$zero";

    /** A parse failure at a token; {@code token} is null at the end of the input. */
    static final class Failure extends RuntimeException {
        final Token token;

        Failure(String message, Token token) {
            super(message);
            this.token = token;
        }

        String where() {
            return this.token == null ? "" : AvelIncludePaths.displayName(this.token.file()) + ":" + this.token.line() + ": ";
        }
    }

    /** An option conditional met where neither a declaration nor a statement can start or end; {@code marker} is its index. */
    private static final class Misaligned extends RuntimeException {
        final int marker;

        Misaligned(int marker) {
            super(null, null, false, false);
            this.marker = marker;
        }
    }

    record Result(List<Item> items, List<String> notes) {
    }

    /** What the parser asks about option conditions. */
    interface Options {
        /** Whether {@code condition} holds at the default option values. */
        boolean holdsByDefault(Expr condition);

        /** TRUE or FALSE when {@code condition} is settled wherever all of {@code path} holds, else null. */
        Boolean decided(Expr condition, List<Expr> path);
    }

    private final List<Piece> pieces;
    private final Set<String> structs = new HashSet<>();
    private int position;

    private AvelSourceParser(List<Piece> pieces) {
        this.pieces = pieces;
    }

    /**
     * Parses a translation unit. Branches the enclosing conditions and the option values settle fold first, so a chain
     * covering every value of an option keeps its last branch as the else. A conditional whose surrounding statement can't be lifted gets the code after it, up to
     * the end of its enclosing branch, repeated in each of its branches, where the conditionals the branch settles fold;
     * failing that it, or a conditional around it, moves to the start of its block with the rest of the block repeated in
     * each branch. One that can't be moved either keeps only the branch the default options take, with a note.
     */
    static Result parse(List<Piece> input, Options options) {
        List<Piece> settled = new ArrayList<>(input.size());
        fold(input, new ArrayList<>(), options, settled);
        List<Piece> pieces = foldElses(inlineOperands(settled));
        int liftLimit = 4 * pieces.size() + 10000;
        List<String> notes = new ArrayList<>();
        for (int attempt = 0; ; attempt++) {
            try {
                return new Result(new AvelSourceParser(pieces).items(false), notes);
            } catch (Misaligned misaligned) {
                int open = openOf(pieces, misaligned.marker);
                List<Piece> lifted = attempt < LIFT_LIMIT ? lift(pieces, open) : null;
                if (lifted == null) lifted = distribute(pieces, open, options);
                for (int at = open; lifted == null && at >= 0; at = enclosingOpen(pieces, at)) lifted = hoist(pieces, at, options);
                if (lifted != null && lifted.size() > liftLimit) lifted = null;
                if (lifted == null) {
                    Open marker = (Open) pieces.get(open);
                    notes.add(AvelIncludePaths.displayName(marker.file()) + ":" + marker.line() + ": #if over options splits code in a way AvelSL can't express; kept the branch of the default options");
                    lifted = settle(pieces, open, options);
                }
                pieces = lifted;
            }
        }
    }

    /** Parses {@code tokens} as one expression without assignment or comma; null when they are not exactly that. */
    static Expr expression(List<Token> tokens) {
        List<Piece> pieces = new ArrayList<>();
        for (Token token : tokens) pieces.add(new Code(token));
        AvelSourceParser parser = new AvelSourceParser(pieces);
        try {
            Expr expression = parser.conditional();
            return parser.position == pieces.size() ? expression : null;
        } catch (Failure | Misaligned failure) {
            return null;
        }
    }

    /* Cursor. */

    private Token peek() {
        return this.peek(0);
    }

    private Token peek(int offset) {
        int index = this.position + offset;
        if (index >= this.pieces.size()) return null;
        Piece piece = this.pieces.get(index);
        if (piece instanceof Code code) return code.token();
        if (offset == 0) throw new Misaligned(index);
        return null;
    }

    private boolean isMarker() {
        return this.position < this.pieces.size() && !(this.pieces.get(this.position) instanceof Code);
    }

    private boolean isEnd() {
        return this.position >= this.pieces.size();
    }

    private boolean at(String text) {
        Token token = this.peek();
        return token != null && token.is(text);
    }

    private boolean accept(String text) {
        if (!this.at(text)) return false;
        this.position++;
        return true;
    }

    private Token next() {
        Token token = this.peek();
        if (token == null) throw new Failure("unexpected end of file", null);
        this.position++;
        return token;
    }

    private Token expect(String text) {
        Token token = this.peek();
        if (token == null || !token.is(text)) throw new Failure("expected " + text + (token == null ? " at the end" : ", found " + token.text()), token);
        this.position++;
        return token;
    }

    private String word() {
        Token token = this.next();
        if (!token.isWord()) throw new Failure("expected a name, found " + token.text(), token);
        return token.text();
    }

    private boolean isTypeName(Token token) {
        return token != null && token.isWord() && (AvelSourceTypes.isTypeName(token.text()) || this.structs.contains(token.text()));
    }

    /** Comments of the tokens from {@code start} to the cursor: those of the first lead the node, those of the last trail it. */
    private Note note(int start) {
        List<String> leading = new ArrayList<>();
        List<String> trailing = new ArrayList<>();
        for (int i = start; i < this.position; i++) {
            if (!(this.pieces.get(i) instanceof Code code)) continue;
            leading.addAll(code.token().comments());
            if (i == this.position - 1) trailing.addAll(code.token().trailing());
            else leading.addAll(code.token().trailing());
        }
        return leading.isEmpty() && trailing.isEmpty() ? Note.NONE : new Note(leading, trailing);
    }

    /* Declarations. */

    private List<Item> items(boolean isNested) {
        List<Item> items = new ArrayList<>();
        while (!this.isEnd()) {
            Piece piece = this.pieces.get(this.position);
            if (piece instanceof Open open) {
                items.add(this.choiceItem(open));
            } else if (piece instanceof Next || piece instanceof Close) {
                if (isNested) return items;
                throw new Failure("unbalanced option conditional", null);
            } else if (piece instanceof Define define) {
                this.position++;
                items.add(new DefineItem(define.macro(), define.macro().file(), define.macro().line(), new Note(define.macro().comments(), List.of())));
            } else {
                this.item(items);
            }
        }
        if (isNested) throw new Failure("option conditional is not closed", null);
        return items;
    }

    private ChoiceItem choiceItem(Open open) {
        int start = this.position++;
        List<Arm<Item>> arms = new ArrayList<>();
        Expr condition = open.condition();
        while (true) {
            List<Item> body;
            try {
                body = this.items(true);
            } catch (Failure failure) {
                throw new Misaligned(start);
            }
            arms.add(new Arm<>(condition, body));
            Piece piece = this.pieces.get(this.position++);
            if (piece instanceof Close) break;
            condition = ((Next) piece).condition();
        }
        return new ChoiceItem(arms, open.file(), open.line(), Note.NONE);
    }

    private void item(List<Item> items) {
        int start = this.position;
        Token first = this.peek();
        if (first.is(";")) {
            this.position++;
            return;
        }
        if (first.is("precision")) {
            while (!this.accept(";")) this.next();
            return;
        }
        String layout = null;
        List<String> qualifiers = new ArrayList<>();
        while (true) {
            Token token = this.peek();
            if (token.is("layout")) {
                this.position++;
                layout = this.balancedText();
            } else if (token.isWord() && QUALIFIERS.contains(token.text())) {
                qualifiers.add(token.text());
                this.position++;
            } else if (token.isWord() && PRECISIONS.contains(token.text())) {
                this.position++;
            } else {
                break;
            }
        }
        if (this.accept(";")) {
            items.add(new LayoutItem(layout, first.file(), first.line(), this.note(start)));
            return;
        }
        if (this.at("struct")) {
            this.struct(start, first, qualifiers, layout, items);
            return;
        }
        Token typeToken = this.peek();
        if (typeToken.isWord() && !this.isTypeName(typeToken) && this.peek(1) != null && this.peek(1).is("{")) {
            String blockName = this.word();
            List<Declaration> fields = this.fields();
            String instance = null;
            if (!this.at(";")) instance = this.word();
            while (this.accept("[")) {
                while (!this.accept("]")) this.next();
            }
            this.expect(";");
            items.add(new BlockItem(qualifiers, layout, blockName, fields, instance, first.file(), first.line(), this.note(start)));
            return;
        }
        Type type = this.type();
        String name = this.word();
        if (this.at("(")) {
            items.add(this.function(type, name, start, first));
            return;
        }
        List<Declarator> declarators = this.declarators(name);
        this.expect(";");
        items.add(new VariableItem(qualifiers, layout, type, declarators, first.file(), first.line(), this.note(start)));
    }

    private String balancedText() {
        this.expect("(");
        StringBuilder text = new StringBuilder();
        int depth = 1;
        while (true) {
            Token token = this.next();
            if (token.is("(")) depth++;
            if (token.is(")") && --depth == 0) return text.toString().strip();
            if (!text.isEmpty() && token.isWord() && Character.isLetterOrDigit(text.charAt(text.length() - 1))) text.append(' ');
            text.append(token.text());
            if (token.is(",")) text.append(' ');
        }
    }

    /** A struct; variables declared along with it become a separate declaration of the struct type. */
    private void struct(int start, Token first, List<String> qualifiers, String layout, List<Item> items) {
        this.expect("struct");
        String name = this.word();
        this.structs.add(name);
        List<Declaration> fields = this.fields();
        items.add(new StructItem(name, fields, first.file(), first.line(), this.note(start)));
        if (this.accept(";")) return;
        List<Declarator> declarators = this.declarators(this.word());
        this.expect(";");
        items.add(new VariableItem(qualifiers, layout, new Type(name, List.of()), declarators, first.file(), first.line(), Note.NONE));
    }

    private List<Declaration> fields() {
        this.expect("{");
        List<Declaration> fields = new ArrayList<>();
        while (!this.accept("}")) {
            int start = this.position;
            List<String> qualifiers = new ArrayList<>();
            while (this.peek().isWord() && (QUALIFIERS.contains(this.peek().text()) || PRECISIONS.contains(this.peek().text()))) {
                if (QUALIFIERS.contains(this.peek().text())) qualifiers.add(this.peek().text());
                this.position++;
            }
            Type type = this.type();
            List<Declarator> declarators = this.declarators(this.word());
            this.expect(";");
            fields.add(new Declaration(qualifiers, type, declarators, this.note(start)));
        }
        return fields;
    }

    private Type type() {
        Token token = this.next();
        if (!token.isWord()) throw new Failure("expected a type, found " + token.text(), token);
        return new Type(token.text(), this.arraySizes());
    }

    private List<Expr> arraySizes() {
        List<Expr> sizes = new ArrayList<>();
        while (this.accept("[")) {
            if (this.accept("]")) {
                sizes.add(null);
                continue;
            }
            sizes.add(this.conditional());
            this.expect("]");
        }
        return sizes;
    }

    private List<Declarator> declarators(String firstName) {
        List<Declarator> declarators = new ArrayList<>();
        String name = firstName;
        while (true) {
            List<Expr> sizes = this.arraySizes();
            Expr initializer = this.accept("=") ? this.assignment() : null;
            declarators.add(new Declarator(name, sizes, initializer));
            if (!this.accept(",")) return declarators;
            name = this.word();
        }
    }

    private Item function(Type returnType, String name, int start, Token first) {
        this.expect("(");
        List<Parameter> parameters = new ArrayList<>();
        if (this.at("void") && this.peek(1) != null && this.peek(1).is(")")) this.position++;
        while (!this.accept(")")) {
            List<String> qualifiers = new ArrayList<>();
            while (this.peek().isWord() && (QUALIFIERS.contains(this.peek().text()) || PRECISIONS.contains(this.peek().text()))) {
                if (DIRECTIONS.contains(this.peek().text())) qualifiers.add(this.peek().text());
                this.position++;
            }
            Type type = this.type();
            String parameterName = this.peek().isWord() ? this.word() : null;
            parameters.add(new Parameter(qualifiers, type, parameterName, this.arraySizes()));
            if (!this.at(")")) this.expect(",");
        }
        if (this.accept(";")) return null;
        Note note = this.note(start);
        Block body = this.block();
        return new FunctionItem(returnType, name, parameters, body, first.file(), first.line(), note);
    }

    /* Statements. */

    private Block block() {
        int start = this.position;
        this.expect("{");
        Note opening = this.note(start);
        List<Stmt> statements = this.statements();
        this.expect("}");
        return new Block(statements, opening);
    }

    private List<Stmt> statements() {
        List<Stmt> statements = new ArrayList<>();
        while (!this.isEnd()) {
            Piece piece = this.pieces.get(this.position);
            if (piece instanceof Next || piece instanceof Close) return statements;
            if (piece instanceof Open open) {
                statements.add(this.choice(open));
                continue;
            }
            if (piece instanceof Define) throw new Misaligned(this.position);
            if (((Code) piece).token().is("}")) return statements;
            // an else after a marker belongs to an if before the conditional, which only settling can join again
            if (((Code) piece).token().is("else") && this.position > 0 && !(this.pieces.get(this.position - 1) instanceof Code)) throw new Misaligned(this.position - 1);
            statements.add(this.statement());
        }
        return statements;
    }

    private Choice choice(Open open) {
        int start = this.position++;
        List<Arm<Stmt>> arms = new ArrayList<>();
        Expr condition = open.condition();
        while (true) {
            List<Stmt> body;
            try {
                body = this.statements();
            } catch (Failure failure) {
                throw new Misaligned(start);
            }
            if (this.isEnd() || this.pieces.get(this.position) instanceof Code) throw new Misaligned(start);
            // case labels exist only directly in a switch body, so lifting repeats the whole switch per branch
            if (body.stream().anyMatch(Case.class::isInstance)) throw new Misaligned(start);
            arms.add(new Arm<>(condition, body));
            Piece piece = this.pieces.get(this.position++);
            if (piece instanceof Close) break;
            if (!(piece instanceof Next next)) throw new Misaligned(start);
            condition = next.condition();
        }
        return new Choice(arms, Note.NONE);
    }

    private Stmt statement() {
        int start = this.position;
        Token token = this.peek();
        if (token.is("{")) return this.block();
        if (token.is(";")) {
            this.position++;
            return new Empty(this.note(start));
        }
        if (token.isWord()) {
            switch (token.text()) {
                case "if" -> {
                    this.position++;
                    this.expect("(");
                    Expr condition = this.sequence();
                    this.expect(")");
                    Note note = this.note(start);
                    Stmt then = this.statement();
                    Stmt otherwise = !this.isMarker() && this.accept("else") ? this.statement() : null;
                    return new If(condition, then, otherwise, note);
                }
                case "for" -> {
                    this.position++;
                    this.expect("(");
                    Stmt initializer = this.at(";") ? null : this.simpleStatement();
                    if (initializer == null) this.expect(";");
                    Expr condition = this.at(";") ? null : this.sequence();
                    this.expect(";");
                    Expr step = this.at(")") ? null : this.sequence();
                    this.expect(")");
                    Note note = this.note(start);
                    return new For(initializer, condition, step, this.statement(), note);
                }
                case "while" -> {
                    this.position++;
                    this.expect("(");
                    Expr condition = this.sequence();
                    this.expect(")");
                    Note note = this.note(start);
                    return new While(condition, this.statement(), note);
                }
                case "do" -> {
                    this.position++;
                    Stmt body = this.statement();
                    this.expect("while");
                    this.expect("(");
                    Expr condition = this.sequence();
                    this.expect(")");
                    this.expect(";");
                    return new DoWhile(body, condition, this.note(start));
                }
                case "switch" -> {
                    this.position++;
                    this.expect("(");
                    Expr value = this.sequence();
                    this.expect(")");
                    Note note = this.note(start);
                    this.expect("{");
                    List<Stmt> body = this.statements();
                    this.expect("}");
                    return new Switch(value, body, note);
                }
                case "case" -> {
                    this.position++;
                    Expr value = this.conditional();
                    this.expect(":");
                    return new Case(value, this.note(start));
                }
                case "default" -> {
                    this.position++;
                    this.expect(":");
                    return new Case(null, this.note(start));
                }
                case "return" -> {
                    this.position++;
                    Expr value = this.at(";") ? null : this.sequence();
                    this.expect(";");
                    return new Jump("return", value, this.note(start));
                }
                case "break", "continue", "discard" -> {
                    this.position++;
                    this.expect(";");
                    return new Jump(token.text(), null, this.note(start));
                }
                default -> {
                }
            }
        }
        return this.simpleStatement();
    }

    /** A declaration or an expression statement, with its semicolon. */
    private Stmt simpleStatement() {
        int start = this.position;
        if (this.isDeclarationStart()) {
            List<String> qualifiers = new ArrayList<>();
            while (this.peek().isWord() && (QUALIFIERS.contains(this.peek().text()) || PRECISIONS.contains(this.peek().text()))) {
                if (QUALIFIERS.contains(this.peek().text())) qualifiers.add(this.peek().text());
                this.position++;
            }
            Type type = this.type();
            List<Declarator> declarators = this.declarators(this.word());
            this.expect(";");
            return new Declaration(qualifiers, type, declarators, this.note(start));
        }
        Expr expression = this.sequence();
        this.expect(";");
        return new ExprStmt(expression, this.note(start));
    }

    private boolean isDeclarationStart() {
        int offset = 0;
        while (this.peek(offset) != null && this.peek(offset).isWord() && (QUALIFIERS.contains(this.peek(offset).text()) || PRECISIONS.contains(this.peek(offset).text()))) offset++;
        if (offset > 0) return true;
        Token type = this.peek(0);
        if (!this.isTypeName(type)) return false;
        offset = 1;
        while (this.peek(offset) != null && this.peek(offset).is("[")) {
            while (this.peek(offset) != null && !this.peek(offset).is("]")) offset++;
            offset++;
        }
        Token after = this.peek(offset);
        return after != null && after.isWord();
    }

    /* Expressions. */

    private Expr sequence() {
        Expr first = this.assignment();
        if (!this.at(",")) return first;
        List<Expr> items = new ArrayList<>();
        items.add(first);
        while (this.accept(",")) items.add(this.assignment());
        return new Sequence(items);
    }

    private Expr assignment() {
        Expr target = this.conditional();
        Token token = this.peek();
        if (token != null && token.kind() == Kind.SYMBOL && ASSIGNMENTS.contains(token.text())) {
            this.position++;
            return new Assign(token.text(), target, this.assignment());
        }
        return target;
    }

    private Expr conditional() {
        Expr condition = this.binary(0);
        if (!this.isEnd() && !this.isMarker() && this.accept("?")) {
            Expr then = this.sequence();
            this.expect(":");
            return new Ternary(condition, then, this.assignment());
        }
        return condition;
    }

    private Expr binary(int level) {
        if (level == BINARY_LEVELS.size()) return this.unary();
        Expr left = this.binary(level + 1);
        while (!this.isEnd()) {
            Token token = this.peek();
            if (token.kind() != Kind.SYMBOL || !BINARY_LEVELS.get(level).contains(token.text())) break;
            this.position++;
            left = new Binary(token.text(), left, this.binary(level + 1));
        }
        return left;
    }

    private Expr unary() {
        Token token = this.peek();
        if (token == null) throw new Failure("expected an expression at the end", null);
        if (token.kind() == Kind.SYMBOL && (token.is("-") || token.is("+") || token.is("!") || token.is("~") || token.is("++") || token.is("--"))) {
            this.position++;
            return new Unary(token.text(), this.unary());
        }
        return this.postfix(this.primary());
    }

    private Expr postfix(Expr expression) {
        while (!this.isEnd() && !this.isMarker()) {
            if (this.accept("(")) {
                List<Expr> arguments = new ArrayList<>();
                if (this.at("void") && this.peek(1) != null && this.peek(1).is(")")) this.position++;
                while (!this.accept(")")) {
                    arguments.add(this.assignment());
                    if (!this.at(")")) this.expect(",");
                }
                expression = new Call(expression, arguments);
            } else if (this.accept("[")) {
                if (this.accept("]")) {
                    expression = new Index(expression, null);
                    continue;
                }
                Expr index = this.sequence();
                this.expect("]");
                expression = new Index(expression, index);
            } else if (this.accept(".")) {
                expression = new Member(expression, this.word());
            } else if (this.at("++") || this.at("--")) {
                expression = new Postfix(this.next().text(), expression);
            } else {
                break;
            }
        }
        return expression;
    }

    private Expr primary() {
        Token token = this.next();
        if (token.kind() == Kind.NUMBER) return new Literal(token.text());
        if (token.isWord()) return new Name(token.text());
        if (token.is("(")) {
            Expr inner = this.sequence();
            this.expect(")");
            return new Paren(inner);
        }
        throw new Failure("unexpected " + token.text(), token);
    }

    /* Folding conditionals into expressions and if-else chains. */

    /**
     * Turns an option conditional that adds an operand to an expression, like {@code #ifdef RING1 ring(1.0) + #endif}, into a
     * ternary over the option whose missing side is the operator's neutral value. Lifting would repeat the statement for
     * every such conditional, so a chain of them doubles it each time.
     */
    private static List<Piece> inlineOperands(List<Piece> input) {
        List<Piece> pieces = new ArrayList<>(input);
        boolean isChanged = true;
        while (isChanged) {
            isChanged = false;
            for (int open = 0; open < pieces.size(); open++) {
                if (!(pieces.get(open) instanceof Open)) continue;
                int close = closeOf(pieces, open);
                List<Piece> operand = operand(pieces, open, close);
                if (operand == null) continue;
                pieces.subList(open, close + 1).clear();
                pieces.addAll(open, operand);
                isChanged = true;
            }
        }
        return pieces;
    }

    /**
     * The conditional at {@code open} as an operand with its operator, or null when its branches are not that. The side of
     * the operator must border code that binds looser; the other side may border the next optional operand.
     */
    private static List<Piece> operand(List<Piece> pieces, int open, int close) {
        if (open == 0 || close + 1 >= pieces.size()) return null;
        Piece before = pieces.get(open - 1);
        Piece after = pieces.get(close + 1);
        List<int[]> ranges = branches(pieces, open, close);
        Token operator = null;
        boolean isLeading = false;
        List<List<Token>> terms = new ArrayList<>();
        for (int[] range : ranges) {
            List<Token> tokens = new ArrayList<>();
            for (int i = range[0]; i < range[1]; i++) {
                if (!(pieces.get(i) instanceof Code code)) return null;
                tokens.add(code.token());
            }
            if (tokens.isEmpty()) {
                terms.add(null);
                continue;
            }
            boolean isArmLeading = isOperandOperator(tokens.get(0));
            Token sign = isArmLeading ? tokens.get(0) : tokens.get(tokens.size() - 1);
            if (!isOperandOperator(sign) || operator != null && (!operator.text().equals(sign.text()) || isLeading != isArmLeading)) return null;
            operator = operator == null ? sign : operator;
            isLeading = isArmLeading;
            List<Token> term = isLeading ? tokens.subList(1, tokens.size()) : tokens.subList(0, tokens.size() - 1);
            if (expression(term) == null) return null;
            terms.add(term);
        }
        if (operator == null) return null;
        int level = binaryLevel(operator.text());
        Piece operatorSide = isLeading ? after : before;
        Piece operandSide = isLeading ? before : after;
        boolean isOperandSideOpen = isLeading ? operandSide instanceof Close || operandSide instanceof Code code && isOperandEnd(code.token()) : operandSide instanceof Open || operandSide instanceof Code code && isOperandStart(code.token());
        if (!isOperandSideOpen || !(operatorSide instanceof Code border) || !isLooser(border.token(), level)) return null;
        List<Piece> neutral = new ArrayList<>();
        neutral.add(new Code(synthetic(Kind.WORD, operator.is("||") ? "false" : operator.is("&&") ? "true" : ZERO, operator)));
        boolean hasElse = ranges.size() > 1 && ((Next) pieces.get(ranges.get(ranges.size() - 1)[0] - 1)).condition() == null;
        List<Piece> value = hasElse ? codes(terms.get(terms.size() - 1), neutral) : neutral;
        for (int b = hasElse ? ranges.size() - 2 : ranges.size() - 1; b >= 0; b--) {
            Expr condition = b == 0 ? ((Open) pieces.get(open)).condition() : ((Next) pieces.get(ranges.get(b)[0] - 1)).condition();
            List<Piece> ternary = new ArrayList<>();
            ternary.add(new Code(synthetic(Kind.SYMBOL, "(", operator)));
            ternary.addAll(condition(condition, operator));
            ternary.add(new Code(synthetic(Kind.SYMBOL, "?", operator)));
            ternary.add(new Code(synthetic(Kind.SYMBOL, "(", operator)));
            ternary.addAll(codes(terms.get(b), neutral));
            ternary.add(new Code(synthetic(Kind.SYMBOL, ")", operator)));
            ternary.add(new Code(synthetic(Kind.SYMBOL, ":", operator)));
            ternary.addAll(value);
            ternary.add(new Code(synthetic(Kind.SYMBOL, ")", operator)));
            value = ternary;
        }
        List<Piece> operand = new ArrayList<>();
        if (isLeading) operand.add(new Code(operator));
        operand.addAll(value);
        if (!isLeading) operand.add(new Code(operator));
        return operand;
    }

    private static boolean isOperandOperator(Token token) {
        return token.kind() == Kind.SYMBOL && OPERAND_OPERATORS.contains(token.text());
    }

    private static int binaryLevel(String operator) {
        for (int level = 0; level < BINARY_LEVELS.size(); level++) {
            if (BINARY_LEVELS.get(level).contains(operator)) return level;
        }
        return -1;
    }

    private static boolean isOperandEnd(Token token) {
        return token.kind() == Kind.NUMBER || token.isWord() && !SEPARATORS.contains(token.text()) || token.is(")") || token.is("]");
    }

    private static boolean isOperandStart(Token token) {
        return token.kind() == Kind.NUMBER || token.isWord() && !SEPARATORS.contains(token.text()) || token.is("(") || token.is("!") || token.is("-");
    }

    /** Whether {@code token} next to an operand binds it no tighter than an operator of {@code level}, so the operand can be replaced. */
    private static boolean isLooser(Token token, int level) {
        if (token.kind() == Kind.DIRECTIVE) return false;
        int tokenLevel = binaryLevel(token.text());
        return SEPARATORS.contains(token.text()) || ASSIGNMENTS.contains(token.text()) || tokenLevel >= 0 && tokenLevel <= level;
    }

    private static List<Piece> codes(List<Token> tokens, List<Piece> otherwise) {
        if (tokens == null) return otherwise;
        List<Piece> pieces = new ArrayList<>();
        for (Token token : tokens) pieces.add(new Code(token));
        return pieces;
    }

    private static Token synthetic(Kind kind, String text, Token at) {
        return new Token(kind, text, at.file(), at.line(), List.of(), List.of());
    }

    /** {@code condition} as parenthesized code at the place of {@code at}. */
    private static List<Piece> condition(Expr condition, Token at) {
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Code(synthetic(Kind.SYMBOL, "(", at)));
        for (Token token : AvelSourceLexer.tokenize(AvelSourcePrinter.expression(condition), at.file())) pieces.add(new Code(synthetic(token.kind(), token.text(), at)));
        pieces.add(new Code(synthetic(Kind.SYMBOL, ")", at)));
        return pieces;
    }

    /**
     * Moves an {@code else} that starts a branch of an option conditional, like {@code #ifdef X else if (b) s; #endif}, in
     * front of the conditional as {@code else if ((X) && (b)) s;}, so the if-else chain stays one statement.
     */
    private static List<Piece> foldElses(List<Piece> input) {
        List<Piece> pieces = new ArrayList<>(input);
        boolean isChanged = true;
        // inner conditionals first, so an outer branch holds one statement; another pass joins conditionals that follow each other
        while (isChanged) {
            isChanged = false;
            for (int open = pieces.size() - 1; open >= 0; open--) {
                if (pieces.get(open) instanceof Open) isChanged |= foldElse(pieces, open);
            }
        }
        return pieces;
    }

    private static boolean foldElse(List<Piece> pieces, int open) {
        int close = closeOf(pieces, open);
        if (isEmpty(pieces, open, close)) {
            pieces.subList(open, close + 1).clear();
            return true;
        }
        List<int[]> ranges = branches(pieces, open, close);
        List<Expr> path = new ArrayList<>();
        int end = open - 1;
        while (end >= 0 && pieces.get(end) instanceof Open outer) {
            path.add(outer.condition());
            end--;
        }
        Expr previousCondition = null;
        if (end >= 0 && pieces.get(end) instanceof Close) {
            int previous = openOf(pieces, end);
            if (branches(pieces, previous, end).size() > 1) return false;
            previousCondition = ((Open) pieces.get(previous)).condition();
            end--;
        }
        if (end < 0 || !(pieces.get(end) instanceof Code) || !endsIf(pieces, end)) return false;
        List<Piece> folded = new ArrayList<>();
        List<int[]> emptied = new ArrayList<>();
        Expr earlier = null;
        for (int b = 0; b < ranges.size(); b++) {
            int[] range = ranges.get(b);
            Expr armCondition = b == 0 ? ((Open) pieces.get(open)).condition() : ((Next) pieces.get(range[0] - 1)).condition();
            Expr condition = armCondition == null ? earlier : earlier == null ? armCondition : AvelSourcePreprocessor.and(earlier, armCondition);
            if (armCondition != null) earlier = earlier == null ? AvelSourcePreprocessor.not(armCondition) : AvelSourcePreprocessor.and(earlier, AvelSourcePreprocessor.not(armCondition));
            if (range[0] == range[1] || !(pieces.get(range[0]) instanceof Code first) || !first.token().is("else")) continue;
            List<Piece> rest = pieces.subList(range[0] + 1, range[1]);
            Stmt statement = onlyStatement(rest);
            if (statement == null || previousCondition != null && !path.contains(previousCondition) && !previousCondition.equals(armCondition)) continue;
            Expr guard = condition;
            for (Expr outer : path) guard = AvelSourcePreprocessor.and(outer, guard);
            folded.addAll(guarded(first.token(), guard, rest, statement));
            emptied.add(new int[] {range[0], range[1]});
        }
        if (emptied.isEmpty()) return false;
        for (int i = emptied.size() - 1; i >= 0; i--) pieces.subList(emptied.get(i)[0], emptied.get(i)[1]).clear();
        int newClose = closeOf(pieces, open);
        if (isEmpty(pieces, open, newClose)) pieces.subList(open, newClose + 1).clear();
        pieces.addAll(end + 1, folded);
        return true;
    }

    private static boolean isEmpty(List<Piece> pieces, int open, int close) {
        for (int i = open + 1; i < close; i++) {
            if (!(pieces.get(i) instanceof Next)) return false;
        }
        return true;
    }

    /** The statement {@code pieces} hold, or null when they hold something else. */
    private static Stmt onlyStatement(List<Piece> pieces) {
        if (pieces.isEmpty() || !(pieces.get(0) instanceof Code)) return null;
        AvelSourceParser parser = new AvelSourceParser(pieces);
        try {
            Stmt statement = parser.statement();
            return parser.position == pieces.size() ? statement : null;
        } catch (Failure | Misaligned failure) {
            return null;
        }
    }

    /** {@code else statement} that runs only under {@code guard}; an if without else takes the guard into its condition. */
    private static List<Piece> guarded(Token elseToken, Expr guard, List<Piece> rest, Stmt statement) {
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Code(elseToken));
        pieces.add(new Code(synthetic(Kind.WORD, "if", elseToken)));
        pieces.add(new Code(synthetic(Kind.SYMBOL, "(", elseToken)));
        pieces.addAll(condition(guard, elseToken));
        if (statement instanceof If branch && branch.otherwise() == null) {
            int conditionEnd = matchForward(rest, 1);
            pieces.add(new Code(synthetic(Kind.SYMBOL, "&&", elseToken)));
            pieces.add(new Code(synthetic(Kind.SYMBOL, "(", elseToken)));
            pieces.addAll(rest.subList(2, conditionEnd));
            pieces.add(new Code(synthetic(Kind.SYMBOL, ")", elseToken)));
            pieces.addAll(rest.subList(conditionEnd, rest.size()));
            return pieces;
        }
        pieces.add(new Code(synthetic(Kind.SYMBOL, ")", elseToken)));
        pieces.add(new Code(synthetic(Kind.SYMBOL, "{", elseToken)));
        pieces.addAll(rest);
        pieces.add(new Code(synthetic(Kind.SYMBOL, "}", elseToken)));
        return pieces;
    }

    /** Whether the code token at {@code end} ends the then-branch of an if, reading code tokens of every branch alike. */
    private static boolean endsIf(List<Piece> pieces, int end) {
        if (((Code) pieces.get(end)).token().is("}")) {
            int block = matchBack(pieces, end);
            int conditionEnd = block < 0 ? -1 : previousCode(pieces, block - 1);
            if (conditionEnd < 0 || !((Code) pieces.get(conditionEnd)).token().is(")")) return false;
            int keyword = previousCode(pieces, matchBack(pieces, conditionEnd) - 1);
            return keyword >= 0 && ((Code) pieces.get(keyword)).token().is("if");
        }
        if (!((Code) pieces.get(end)).token().is(";")) return false;
        for (int i = end - 1; i >= 0; i--) {
            if (!(pieces.get(i) instanceof Code code)) continue;
            Token token = code.token();
            if (token.is(";") || token.is("{") || token.is("}") || token.is("else")) return false;
            if (token.is(")") || token.is("]")) {
                i = matchBack(pieces, i);
                if (i < 0) return false;
                int keyword = previousCode(pieces, i - 1);
                if (token.is(")") && keyword >= 0 && ((Code) pieces.get(keyword)).token().is("if")) return true;
            }
        }
        return false;
    }

    /** The opening bracket of the closing one at {@code close}, counting code tokens only; -1 when there is none. */
    private static int matchBack(List<Piece> pieces, int close) {
        int depth = 0;
        for (int i = close; i >= 0; i--) {
            if (!(pieces.get(i) instanceof Code code)) continue;
            Token token = code.token();
            if (token.is(")") || token.is("]") || token.is("}")) depth++;
            else if ((token.is("(") || token.is("[") || token.is("{")) && --depth == 0) return i;
        }
        return -1;
    }

    /** The closing bracket of the opening one at {@code open}, counting code tokens only. */
    private static int matchForward(List<Piece> pieces, int open) {
        int depth = 0;
        for (int i = open; i < pieces.size(); i++) {
            if (!(pieces.get(i) instanceof Code code)) continue;
            Token token = code.token();
            if (token.is("(") || token.is("[") || token.is("{")) depth++;
            else if ((token.is(")") || token.is("]") || token.is("}")) && --depth == 0) return i;
        }
        throw new IllegalStateException("unbalanced brackets in a parsed statement");
    }

    private static int previousCode(List<Piece> pieces, int from) {
        for (int i = from; i >= 0; i--) {
            if (pieces.get(i) instanceof Code) return i;
        }
        return -1;
    }

    /* Lifting. */

    private static int openOf(List<Piece> pieces, int marker) {
        if (pieces.get(marker) instanceof Open) return marker;
        if (pieces.get(marker) instanceof Define) {
            for (int i = marker - 1; i >= 0; i--) {
                if (pieces.get(i) instanceof Open) return i;
            }
            return marker;
        }
        int depth = 0;
        for (int i = marker - 1; i >= 0; i--) {
            Piece piece = pieces.get(i);
            if (piece instanceof Close) depth++;
            else if (piece instanceof Open && depth-- == 0) return i;
        }
        throw new IllegalStateException("marker without an opening");
    }

    private static int closeOf(List<Piece> pieces, int open) {
        int depth = 0;
        for (int i = open + 1; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            if (piece instanceof Open) depth++;
            else if (piece instanceof Close && depth-- == 0) return i;
        }
        throw new IllegalStateException("conditional without an end");
    }

    /** The branches of the conditional opened at {@code open}, each as the range between its markers. */
    private static List<int[]> branches(List<Piece> pieces, int open, int close) {
        List<int[]> ranges = new ArrayList<>();
        int depth = 0;
        int start = open + 1;
        for (int i = open + 1; i < close; i++) {
            Piece piece = pieces.get(i);
            if (piece instanceof Open) depth++;
            else if (piece instanceof Close) depth--;
            else if (piece instanceof Next && depth == 0) {
                ranges.add(new int[] {start, i});
                start = i + 1;
            }
        }
        ranges.add(new int[] {start, close});
        return ranges;
    }

    /**
     * Repeats the declaration or statement around the conditional at {@code open} in every branch, or returns null when
     * its borders can't be found.
     */
    private static List<Piece> lift(List<Piece> pieces, int open) {
        if (!(pieces.get(open) instanceof Open)) return null;
        int close = closeOf(pieces, open);
        if (opensWithElse(pieces, open)) return continueChain(pieces, open, close);
        // else [#if] A [#else] B [#endif] reads as [#if] else A [#else] else B [#endif], and each copy then parses as an else branch.
        if (open > 0 && pieces.get(open - 1) instanceof Code before && before.token().is("else")) return repeat(pieces, open - 1, open, close, close);
        int[] braceBefore = new int[pieces.size() + 1];
        int[] parenBefore = new int[pieces.size() + 1];
        depths(pieces, braceBefore, parenBefore);
        int level = braceBefore[open];
        int start = switchOf(pieces, open, close, braceBefore, parenBefore);
        if (start >= 0) {
            int end = unitEnd(pieces, start, open, close, level - 1);
            return end < 0 ? null : repeat(pieces, start, open, close, end);
        }
        start = open;
        for (int i = open - 1; i >= 0; i--) {
            Piece piece = pieces.get(i);
            if (piece instanceof Close) {
                Token last = i > 0 ? nextToken(pieces, i - 1) : null;
                if (last != null && parenBefore[i - 1] == 0 && (last.is(";") || last.is("}") && braceBefore[i - 1] == level + 1)) break;
                i = openOf(pieces, i);
                start = i;
                continue;
            }
            if (!(piece instanceof Code code)) break;
            Token token = code.token();
            boolean isBorder = parenBefore[i] == 0 && (token.is(";") && braceBefore[i] == level || token.is("{") && braceBefore[i] == level - 1 || token.is("}") && braceBefore[i] == level + 1);
            if (isBorder) break;
            start = i;
        }
        int end = unitEnd(pieces, start, open, close, level);
        if (end < 0) return null;
        boolean doesCoverAll = start == open && end == close;
        if (doesCoverAll) return null;
        return repeat(pieces, start, open, close, end);
    }

    private static boolean opensWithElse(List<Piece> pieces, int open) {
        for (int[] range : branches(pieces, open, closeOf(pieces, open))) {
            if (range[0] < range[1] && pieces.get(range[0]) instanceof Code code && code.token().is("else")) return true;
        }
        return false;
    }

    /**
     * Repeats the braced if chain right before the conditional at {@code open} in every branch, so a branch that opens with
     * {@code else} continues it. Null while such a branch holds nothing after the {@code else}: the code it takes is still
     * outside the conditional and has to be distributed in first.
     */
    private static List<Piece> continueChain(List<Piece> pieces, int open, int close) {
        for (int[] range : branches(pieces, open, close)) {
            boolean opensWithElse = range[0] < range[1] && pieces.get(range[0]) instanceof Code code && code.token().is("else");
            if (opensWithElse && previousCode(pieces, range[1] - 1) == range[0]) return null;
        }
        int start = chainStart(pieces, open - 1);
        if (start < 0) return null;
        for (int i = start, depth = 0; i < open; i++) {
            if (pieces.get(i) instanceof Open) depth++;
            else if (pieces.get(i) instanceof Close && --depth < 0) return null;
            else if (pieces.get(i) instanceof Next && depth == 0) return null;
        }
        return repeat(pieces, start, open, close, close);
    }

    /** The {@code if} that starts the chain of braced arms whose last block ends at {@code end}, or -1 when the code there is not one. */
    private static int chainStart(List<Piece> pieces, int end) {
        if (end < 0 || !(pieces.get(end) instanceof Code last) || !last.token().is("}")) return -1;
        int block = matchBack(pieces, end);
        int header = block < 1 ? -1 : block - 1;
        if (header < 0 || !(pieces.get(header) instanceof Code before)) return -1;
        if (before.token().is("else")) return chainStart(pieces, header - 1);
        if (!before.token().is(")")) return -1;
        int keyword = matchBack(pieces, header) - 1;
        if (keyword < 0 || !(pieces.get(keyword) instanceof Code code) || !code.token().is("if")) return -1;
        boolean continuesElse = keyword > 0 && pieces.get(keyword - 1) instanceof Code previous && previous.token().is("else");
        return continuesElse ? chainStart(pieces, keyword - 2) : keyword;
    }

    /** The {@code switch} keyword of the switch whose body holds a branch of the conditional with a case label, or -1. */
    private static int switchOf(List<Piece> pieces, int open, int close, int[] braceBefore, int[] parenBefore) {
        int level = braceBefore[open];
        boolean hasLabel = false;
        for (int i = open + 1; i < close && !hasLabel; i++) {
            hasLabel = pieces.get(i) instanceof Code code && braceBefore[i] == level && parenBefore[i] == 0 && (code.token().is("case") || code.token().is("default"));
        }
        if (!hasLabel) return -1;
        for (int i = open - 1; i >= 0; i--) {
            if (!(pieces.get(i) instanceof Code code) || !code.token().is("{") || braceBefore[i] != level - 1) continue;
            int paren = previousCode(pieces, i - 1);
            if (paren < 0 || !((Code) pieces.get(paren)).token().is(")")) return -1;
            int keyword = previousCode(pieces, matchBack(pieces, paren) - 1);
            return keyword >= 0 && ((Code) pieces.get(keyword)).token().is("switch") ? keyword : -1;
        }
        return -1;
    }

    /** Pieces with the unit from {@code start} to {@code end} repeated in every branch of the conditional it holds. */
    private static List<Piece> repeat(List<Piece> pieces, int start, int open, int close, int end) {
        List<Piece> prefix = pieces.subList(start, open);
        List<Piece> suffix = pieces.subList(close + 1, end + 1);
        List<Piece> lifted = new ArrayList<>(pieces.subList(0, start));
        Open marker = (Open) pieces.get(open);
        List<int[]> ranges = branches(pieces, open, close);
        boolean hasElse = false;
        for (int b = 0; b < ranges.size(); b++) {
            int[] range = ranges.get(b);
            if (b == 0) {
                lifted.add(marker);
            } else {
                Next next = (Next) pieces.get(range[0] - 1);
                hasElse |= next.condition() == null;
                lifted.add(next);
            }
            lifted.addAll(prefix);
            lifted.addAll(pieces.subList(range[0], range[1]));
            lifted.addAll(suffix);
        }
        if (!hasElse) {
            lifted.add(new Next(null));
            lifted.addAll(prefix);
            lifted.addAll(suffix);
        }
        lifted.add(new Close());
        lifted.addAll(pieces.subList(end + 1, pieces.size()));
        return lifted;
    }

    /** Brace and parenthesis depth before every piece, following the first branch of every conditional. */
    private static void depths(List<Piece> pieces, int[] braces, int[] parens) {
        int brace = 0;
        int paren = 0;
        List<int[]> saved = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            braces[i] = brace;
            parens[i] = paren;
            Piece piece = pieces.get(i);
            if (piece instanceof Open) {
                saved.add(new int[] {brace, paren, Integer.MIN_VALUE, 0});
            } else if (piece instanceof Next && !saved.isEmpty()) {
                int[] state = saved.get(saved.size() - 1);
                if (state[2] == Integer.MIN_VALUE) {
                    state[2] = brace;
                    state[3] = paren;
                }
                brace = state[0];
                paren = state[1];
            } else if (piece instanceof Close && !saved.isEmpty()) {
                int[] state = saved.remove(saved.size() - 1);
                if (state[2] != Integer.MIN_VALUE) {
                    brace = state[2];
                    paren = state[3];
                }
            } else if (piece instanceof Code code) {
                Token token = code.token();
                if (token.is("{")) brace++;
                else if (token.is("}")) brace--;
                else if (token.is("(") || token.is("[")) paren++;
                else if (token.is(")") || token.is("]")) paren--;
            }
        }
        braces[pieces.size()] = brace;
        parens[pieces.size()] = paren;
    }

    /** The last piece of the unit that starts at {@code start} and holds the conditional, or -1 when it does not end inside its block. */
    private static int unitEnd(List<Piece> pieces, int start, int open, int close, int level) {
        int brace = level;
        int paren = 0;
        boolean isDo = pieces.get(start) instanceof Code code && code.token().is("do");
        List<int[]> skip = new ArrayList<>();
        int i = start;
        while (i < pieces.size()) {
            Piece piece = pieces.get(i);
            if (piece instanceof Open) {
                int groupClose = closeOf(pieces, i);
                int firstEnd = branches(pieces, i, groupClose).get(0)[1];
                skip.add(new int[] {firstEnd, groupClose});
                i++;
                continue;
            }
            if (!skip.isEmpty() && i == skip.get(skip.size() - 1)[0]) {
                i = skip.remove(skip.size() - 1)[1] + 1;
                continue;
            }
            if (piece instanceof Next || piece instanceof Close) return -1;
            if (piece instanceof Code code) {
                Token token = code.token();
                if (token.is("(") || token.is("[")) paren++;
                else if (token.is(")") || token.is("]")) paren--;
                else if (token.is("{")) brace++;
                else if (token.is("}")) brace--;
                if (brace < level) return -1;
                boolean isPastConditional = i > close;
                if (isPastConditional && paren == 0 && brace == level && (token.is(";") || token.is("}"))) {
                    Token following = nextToken(pieces, i + 1);
                    boolean continues = following != null && (following.is("else") || token.is("}") && (following.is(";") || isDo && following.is("while")));
                    if (token.is(";") && isDo) isDo = false;
                    else if (!continues) return skip.isEmpty() ? i : -1;
                }
            }
            i++;
        }
        return -1;
    }

    private static Token nextToken(List<Piece> pieces, int from) {
        return from < pieces.size() && pieces.get(from) instanceof Code code ? code.token() : null;
    }

    /**
     * Pieces with the code after the conditional at {@code open}, up to the end of the branch or block that holds it, repeated in
     * each of its branches, then the conditionals in each copy that the branch settles folded. That realigns a brace
     * one branch opens and a later conditional closes ({@code #else if (x) { #endif ... #if A } #endif}). Null when
     * the conditional ends its enclosing branch, so there is nothing to repeat.
     */
    private static List<Piece> distribute(List<Piece> pieces, int open, Options options) {
        if (!(pieces.get(open) instanceof Open)) return null;
        int close = closeOf(pieces, open);
        int end = close + 1;
        for (int depth = 0, braces = 0; end < pieces.size(); end++) {
            Piece piece = pieces.get(end);
            if (piece instanceof Open) depth++;
            else if (piece instanceof Close && depth-- == 0) break;
            else if (piece instanceof Next && depth == 0) break;
            else if (depth == 0 && piece instanceof Code code && code.token().is("{")) braces++;
            else if (depth == 0 && piece instanceof Code code && code.token().is("}") && braces-- == 0) break;
        }
        return end == close + 1 ? null : spread(pieces, open, open, end, options);
    }

    /**
     * Pieces with the conditional at {@code open} moved to the start of the branch or block that holds it: the code
     * before and after it there repeated in each of its branches. Each copy is then the code one set of options reads in
     * that place, so an {@code else} in one conditional finds the {@code if} another one holds. Null when the conditional
     * already spans what holds it, or that is not a block or a branch.
     */
    private static List<Piece> hoist(List<Piece> pieces, int open, Options options) {
        int close = closeOf(pieces, open);
        int start = -1;
        boolean isBlock = false;
        for (int i = open - 1, markers = 0, braces = 0; i >= 0 && start < 0; i--) {
            Piece piece = pieces.get(i);
            if (piece instanceof Close) markers++;
            else if (piece instanceof Open && markers-- == 0) start = i + 1;
            else if (piece instanceof Next && markers == 0) start = i + 1;
            else if (markers == 0 && piece instanceof Code code && code.token().is("}")) braces++;
            else if (markers == 0 && piece instanceof Code code && code.token().is("{") && braces-- == 0) {
                start = i + 1;
                isBlock = true;
            }
        }
        if (start < 0) return null;
        int end = -1;
        for (int i = close + 1, markers = 0, braces = 0; i < pieces.size() && end < 0; i++) {
            Piece piece = pieces.get(i);
            if (piece instanceof Open) {
                markers++;
            } else if (piece instanceof Close && markers-- == 0 || piece instanceof Next && markers == 0) {
                if (isBlock) return null;
                end = i;
            } else if (markers == 0 && piece instanceof Code code && code.token().is("{")) {
                braces++;
            } else if (markers == 0 && piece instanceof Code code && code.token().is("}") && braces-- == 0) {
                if (!isBlock) return null;
                end = i;
            }
        }
        if (end < 0 || start == open && end == close + 1) return null;
        int[] braceBefore = new int[pieces.size() + 1];
        depths(pieces, braceBefore, new int[pieces.size() + 1]);
        return braceBefore[open] == 0 ? null : spread(pieces, open, start, end, options);
    }

    /**
     * Pieces with the code from {@code start} to the conditional at {@code open} and from its end to {@code end} repeated
     * in each of its branches, the conditionals in each copy that the branch settles folded.
     */
    private static List<Piece> spread(List<Piece> pieces, int open, int start, int end, Options options) {
        int close = closeOf(pieces, open);
        List<Expr> path = pathTo(pieces, open);
        List<Piece> prefix = pieces.subList(start, open);
        List<Piece> suffix = pieces.subList(close + 1, end);
        List<Piece> spread = new ArrayList<>(pieces.subList(0, start));
        List<int[]> ranges = branches(pieces, open, close);
        int outer = path.size();
        boolean hasElse = false;
        for (int b = 0; b < ranges.size(); b++) {
            int[] range = ranges.get(b);
            Piece marker = b == 0 ? pieces.get(open) : pieces.get(range[0] - 1);
            Expr condition = marker instanceof Open opened ? opened.condition() : ((Next) marker).condition();
            hasElse |= condition == null;
            spread.add(marker);
            if (condition != null) path.add(condition);
            List<Piece> copy = new ArrayList<>(prefix);
            copy.addAll(pieces.subList(range[0], range[1]));
            copy.addAll(suffix);
            fold(copy, path, options, spread);
            if (condition != null) path.set(path.size() - 1, AvelSourcePreprocessor.not(condition));
        }
        if (!hasElse) {
            spread.add(new Next(null));
            List<Piece> copy = new ArrayList<>(prefix);
            copy.addAll(suffix);
            fold(copy, path, options, spread);
        }
        path.subList(outer, path.size()).clear();
        spread.add(pieces.get(close));
        spread.addAll(pieces.subList(end, pieces.size()));
        return spread;
    }

    /** Index of the {@code #if} of the conditional holding the piece at {@code index}, or -1 at top level. */
    private static int enclosingOpen(List<Piece> pieces, int index) {
        for (int i = index - 1, depth = 0; i >= 0; i--) {
            Piece piece = pieces.get(i);
            if (piece instanceof Close) depth++;
            else if (piece instanceof Open && depth-- == 0) return i;
        }
        return -1;
    }

    /** The conditions of the branches that hold the piece at {@code index}, with the negations of the branches before each. */
    private static List<Expr> pathTo(List<Piece> pieces, int index) {
        List<List<Expr>> frames = new ArrayList<>();
        for (int i = 0; i < index; i++) {
            Piece piece = pieces.get(i);
            if (piece instanceof Open opened) {
                frames.add(new ArrayList<>(List.of(opened.condition())));
            } else if (piece instanceof Next next) {
                List<Expr> frame = frames.get(frames.size() - 1);
                frame.set(frame.size() - 1, AvelSourcePreprocessor.not(frame.get(frame.size() - 1)));
                if (next.condition() != null) frame.add(next.condition());
            } else if (piece instanceof Close) {
                frames.remove(frames.size() - 1);
            }
        }
        List<Expr> path = new ArrayList<>();
        for (List<Expr> frame : frames) path.addAll(frame);
        return path;
    }

    /** Appends {@code pieces} to {@code folded}, keeping of each conditional only the branches {@code path} leaves open. */
    private static void fold(List<Piece> pieces, List<Expr> path, Options options, List<Piece> folded) {
        for (int i = 0; i < pieces.size(); i++) {
            if (!(pieces.get(i) instanceof Open opened)) {
                folded.add(pieces.get(i));
                continue;
            }
            int close = closeOf(pieces, i);
            int outer = path.size();
            boolean isOpen = false;
            for (int[] range : branches(pieces, i, close)) {
                Piece marker = range[0] - 1 == i ? opened : pieces.get(range[0] - 1);
                Expr condition = marker instanceof Open ? opened.condition() : ((Next) marker).condition();
                Boolean decided = condition == null ? Boolean.TRUE : options.decided(condition, path);
                if (Boolean.FALSE.equals(decided)) {
                    path.add(AvelSourcePreprocessor.not(condition));
                    continue;
                }
                if (Boolean.TRUE.equals(decided) && isOpen) folded.add(new Next(null));
                else if (!Boolean.TRUE.equals(decided)) folded.add(isOpen ? new Next(condition) : new Open(condition, opened.file(), opened.line()));
                if (!Boolean.TRUE.equals(decided)) path.add(condition);
                fold(pieces.subList(range[0], range[1]), path, options, folded);
                if (Boolean.TRUE.equals(decided)) break;
                path.set(path.size() - 1, AvelSourcePreprocessor.not(condition));
                isOpen = true;
            }
            if (isOpen) folded.add(pieces.get(close));
            path.subList(outer, path.size()).clear();
            i = close;
        }
    }

    /** Keeps only the branch of the conditional at {@code open} that the default options take. */
    private static List<Piece> settle(List<Piece> pieces, int open, Options options) {
        int close = closeOf(pieces, open);
        List<int[]> ranges = branches(pieces, open, close);
        int[] chosen = null;
        for (int b = 0; b < ranges.size() && chosen == null; b++) {
            Expr condition = b == 0 ? ((Open) pieces.get(open)).condition() : ((Next) pieces.get(ranges.get(b)[0] - 1)).condition();
            if (condition == null || options.holdsByDefault(condition)) chosen = ranges.get(b);
        }
        List<Piece> settled = new ArrayList<>(pieces.subList(0, open));
        if (chosen != null) settled.addAll(pieces.subList(chosen[0], chosen[1]));
        settled.addAll(pieces.subList(close + 1, pieces.size()));
        return settled;
    }
}
