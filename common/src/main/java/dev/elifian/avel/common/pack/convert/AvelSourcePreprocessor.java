package dev.elifian.avel.common.pack.convert;

import dev.elifian.avel.common.glsl.directive.AvelDirectiveParser;
import dev.elifian.avel.common.glsl.program.AvelShaderStage;
import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Kind;
import dev.elifian.avel.common.pack.convert.AvelSourceLexer.Token;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Binary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Call;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Close;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Code;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Define;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Expr;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Literal;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Macro;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Name;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Next;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Open;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Paren;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Piece;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Ternary;
import dev.elifian.avel.common.pack.convert.AvelSourceSyntax.Unary;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A preprocessor that settles every {@code #if} over the environment and keeps those over pack options as {@link Open}
 * markers, so the parser can turn them into {@code if (OPTION)} or {@code when(...)}. Macros whose body is one expression
 * stay as names and arrive as {@link Define} pieces; only the others are expanded where they are used.
 */
final class AvelSourcePreprocessor {
    static final Expr TRUE = new Literal("true");
    static final Expr FALSE = new Literal("false");
    private static final Set<String> RELATIONAL = Set.of("==", "!=", "<", ">", "<=", ">=");
    /** Words besides {@link AvelSourceParser#QUALIFIERS} that make a macro body text rather than an expression. */
    private static final Set<String> NOT_EXPRESSIONS = Set.of("highp", "mediump", "lowp", "precision", "void", "struct", "return", "if", "else", "for", "while", "do", "break", "continue", "discard");
    private static final String DEFINED_PLACEHOLDER = "defined$";
    private static final Pattern COMMENTED_DEFINE = Pattern.compile("//\\s*#\\s*define\\s+(\\w+)\\s*(?://.*)?$");

    private enum State { UNDEFINED, OPTION, MACRO }

    /** One possible definition of a macro and the option condition under which it holds; a kept macro stays a name in code. */
    private record Alternative(Expr condition, State state, Macro macro, boolean isKept) {
    }

    private static final class Frame {
        final boolean isParentLive;
        final List<Expr> earlier = new ArrayList<>();
        boolean isLive;
        boolean isTaken;
        boolean isOpened;
        Expr condition = TRUE;

        Frame(boolean isParentLive) {
            this.isParentLive = isParentLive;
        }
    }

    /**
     * {@code drawBuffers} lists every DRAWBUFFERS or RENDERTARGETS comment in live code, in source order, with the option
     * condition under which it is reached; as on Iris, the last one reached decides.
     */
    record Result(List<Piece> pieces, List<String> problems, List<DrawBuffers> drawBuffers) {
    }

    record DrawBuffers(Expr condition, int[] buffers) {
    }

    private final Function<String, String> reader;
    private final Map<String, Boolean> options;
    private final Set<String> hostNames;
    private final Map<String, List<Alternative>> macros = new HashMap<>();
    private final Deque<Frame> frames = new ArrayDeque<>();
    private final Deque<String> includes = new ArrayDeque<>();
    private final List<Piece> pieces = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private final Map<String, Expr> definedResults = new HashMap<>();
    /** Words already in code; a macro redefining one of them must expand where it is used, as its name means another thing before. */
    private final Set<String> emittedWords = new HashSet<>();
    private final List<DrawBuffers> drawBuffers = new ArrayList<>();
    private List<String> pendingComments = new ArrayList<>();
    private String pendingFile;
    private int braceDepth;

    /**
     * @param options every pack option the preprocessor keeps symbolic, true for a toggle ({@code #define NAME}) and false
     *                for an option with values
     * @param hostToggles macros the host defines or not when the converted pack compiles; {@code defined(NAME)} becomes the
     *                    host bool {@code NAME}
     * @param hostNames names the host prelude declares, which environment macros keep in code instead of being expanded
     */
    AvelSourcePreprocessor(Function<String, String> reader, Map<String, String> environment, Map<String, Boolean> options, Set<String> hostToggles, Set<String> hostNames) {
        this.reader = reader;
        this.options = new HashMap<>(options);
        this.hostNames = hostNames;
        for (String toggle : hostToggles) {
            this.options.put(toggle, true);
            this.macros.put(toggle, List.of(new Alternative(TRUE, State.OPTION, null, true)));
        }
        for (Map.Entry<String, String> macro : environment.entrySet()) {
            List<Token> body = AvelSourceLexer.tokenize(macro.getValue(), "<environment>");
            this.macros.put(macro.getKey(), List.of(new Alternative(TRUE, State.MACRO, new Macro(macro.getKey(), null, body, "<environment>", 0, List.of()), hostNames.contains(macro.getKey()))));
        }
    }

    Result run(String file) {
        this.include(file, null);
        return new Result(this.pieces, this.problems, this.drawBuffers);
    }

    private boolean isLive() {
        return this.frames.isEmpty() || this.frames.peek().isLive;
    }

    /** The option condition under which the current line is reached. */
    private Expr path() {
        Expr path = TRUE;
        for (Frame frame : this.frames) {
            if (frame.isOpened) path = and(frame.condition, path);
        }
        return path;
    }

    private void include(String file, Token from) {
        String text = this.reader.apply(file);
        if (text == null) {
            this.problem(from, "include " + AvelIncludePaths.displayName(file) + " does not exist");
            return;
        }
        if (this.includes.contains(file)) {
            this.problem(from, "include " + AvelIncludePaths.displayName(file) + " includes itself");
            return;
        }
        this.includes.push(file);
        List<Token> tokens = AvelSourceLexer.tokenize(text, file);
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (this.isLive()) this.defineDisabledToggles(token.comments());
            if (token.kind() == Kind.DIRECTIVE) this.directive(token);
            else if (this.isLive()) i = this.code(tokens, i);
        }
        this.includes.pop();
    }

    private void problem(Token at, String message) {
        this.problems.add(at == null ? message : AvelIncludePaths.displayName(at.file()) + ":" + at.line() + ": " + message);
    }

    private void directive(Token token) {
        String text = token.text();
        int split = 0;
        while (split < text.length() && Character.isLetter(text.charAt(split))) split++;
        String keyword = text.substring(0, split);
        String rest = text.substring(split).strip();
        switch (keyword) {
            case "if" -> this.openIf(token, this.isLive() ? this.condition(rest, token) : FALSE);
            case "ifdef" -> this.openIf(token, this.isLive() ? this.defined(rest.split("\\s+")[0]) : FALSE);
            case "ifndef" -> this.openIf(token, this.isLive() ? not(this.defined(rest.split("\\s+")[0])) : FALSE);
            case "elif" -> this.elseIf(token, rest);
            case "else" -> this.elseIf(token, null);
            case "endif" -> this.endIf(token);
            default -> {
                if (!this.isLive()) return;
                switch (keyword) {
                    case "define" -> this.define(token, rest);
                    case "undef" -> this.undefine(rest.split("\\s+")[0]);
                    case "include" -> this.includeDirective(token, rest);
                    default -> this.carryComments(token);
                }
            }
        }
    }

    /** A toggle turned off by default is a commented-out {@code //#define NAME}; turned on, it defines where that line is. */
    private void defineDisabledToggles(List<String> comments) {
        for (String comment : comments) {
            Matcher matcher = COMMENTED_DEFINE.matcher(comment);
            if (matcher.lookingAt() && Boolean.TRUE.equals(this.options.get(matcher.group(1)))) this.assign(matcher.group(1), new Alternative(this.path(), State.OPTION, null, true));
        }
    }

    private void carryComments(Token directive) {
        if (this.isLive()) this.readDrawBuffers(directive.comments());
        if (!directive.file().equals(this.pendingFile)) this.pendingComments = new ArrayList<>();
        this.pendingFile = directive.file();
        this.pendingComments.addAll(directive.comments());
    }

    /**
     * The comments of directives before a token of {@code file}, followed by its own. Comments stay in their file: a
     * section header in front of an {@code #include} would otherwise lead the first declaration of every file it
     * includes, and identical helpers would differ by the file that included them.
     */
    private List<String> takeComments(String file, List<String> own) {
        List<String> comments = file.equals(this.pendingFile) ? new ArrayList<>(this.pendingComments) : new ArrayList<>();
        comments.addAll(own);
        this.pendingComments = new ArrayList<>();
        return comments;
    }

    private void readDrawBuffers(List<String> comments) {
        for (String comment : comments) {
            if (!comment.contains("DRAWBUFFERS:") && !comment.contains("RENDERTARGETS:")) continue;
            int[] buffers = AvelDirectiveParser.parse(Map.of(AvelShaderStage.FRAGMENT, comment)).drawBuffers();
            if (buffers != null) this.drawBuffers.add(new DrawBuffers(this.path(), buffers));
        }
    }

    private void includeDirective(Token token, String rest) {
        this.carryComments(token);
        Optional<String> target = AvelIncludePaths.parseIncludeTarget(rest);
        if (target.isEmpty()) {
            this.problem(token, "#include needs a quoted path");
            return;
        }
        this.include(AvelIncludePaths.resolveIncludeTarget(token.file(), target.get()), token);
    }

    private void openIf(Token token, Expr written) {
        this.carryComments(token);
        Frame frame = new Frame(this.isLive());
        this.frames.push(frame);
        if (!frame.isParentLive) return;
        Expr condition = this.onPath(written);
        if (condition instanceof Literal literal) {
            frame.isLive = isTrue(literal);
            frame.isTaken = frame.isLive;
            return;
        }
        this.pieces.add(new Open(condition, token.file(), token.line()));
        frame.isOpened = true;
        frame.isLive = true;
        frame.condition = condition;
        frame.earlier.add(condition);
    }

    private void elseIf(Token token, String rest) {
        if (this.frames.isEmpty()) {
            this.problem(token, "#" + (rest == null ? "else" : "elif") + " without #if");
            return;
        }
        this.carryComments(token);
        Frame frame = this.frames.peek();
        if (!frame.isParentLive) return;
        if (frame.isTaken) {
            frame.isLive = false;
            return;
        }
        frame.isLive = false;
        Expr condition = rest == null ? TRUE : this.onPath(this.condition(rest, token));
        Expr otherwise = TRUE;
        for (Expr earlier : frame.earlier) otherwise = and(not(earlier), otherwise);
        if (condition instanceof Literal literal) {
            if (!isTrue(literal)) return;
            frame.isLive = true;
            frame.isTaken = true;
            if (frame.isOpened) this.pieces.add(new Next(null));
            frame.condition = otherwise;
            return;
        }
        if (frame.isOpened) {
            this.pieces.add(new Next(condition));
        } else {
            this.pieces.add(new Open(condition, token.file(), token.line()));
            frame.isOpened = true;
        }
        frame.isLive = true;
        frame.condition = and(condition, otherwise);
        frame.earlier.add(condition);
    }

    private void endIf(Token token) {
        if (this.frames.isEmpty()) {
            this.problem(token, "#endif without #if");
            return;
        }
        this.carryComments(token);
        Frame frame = this.frames.pop();
        if (frame.isParentLive && frame.isOpened) this.pieces.add(new Close());
    }

    private void define(Token token, String rest) {
        int nameEnd = 0;
        while (nameEnd < rest.length() && (Character.isLetterOrDigit(rest.charAt(nameEnd)) || rest.charAt(nameEnd) == '_')) nameEnd++;
        String name = rest.substring(0, nameEnd);
        if (name.isEmpty()) {
            this.problem(token, "#define needs a name");
            return;
        }
        if (this.options.containsKey(name)) {
            // As on Iris, an option exists only where its #define line runs, so one inside "#if A" is off wherever A fails.
            this.assign(name, new Alternative(this.path(), State.OPTION, null, true));
            this.carryComments(token);
            return;
        }
        List<String> parameters = null;
        String body = rest.substring(nameEnd);
        if (body.startsWith("(")) {
            int close = body.indexOf(')');
            if (close < 0) {
                this.problem(token, "#define " + name + " has no closing parenthesis");
                return;
            }
            parameters = new ArrayList<>();
            for (String parameter : body.substring(1, close).split(",")) {
                if (!parameter.isBlank()) parameters.add(parameter.strip());
            }
            body = body.substring(close + 1);
        }
        List<Token> bodyTokens = AvelSourceLexer.tokenize(body.strip(), token.file()).stream().map(bodyToken -> new Token(bodyToken.kind(), bodyToken.text(), token.file(), token.line(), List.of(), List.of())).toList();
        List<String> comments = this.takeComments(token.file(), token.comments());
        Macro macro = new Macro(name, parameters, bodyTokens, token.file(), token.line(), withTrailing(comments, token.trailing()));
        boolean isKept = this.braceDepth == 0 && !this.emittedWords.contains(name) && isExpressible(macro);
        this.assign(name, new Alternative(this.path(), State.MACRO, macro, isKept));
        if (isKept) this.pieces.add(new Define(macro));
    }

    private static List<String> withTrailing(List<String> leading, List<String> trailing) {
        List<String> all = new ArrayList<>(leading);
        all.addAll(trailing);
        return all;
    }

    /** A macro can become a constant or a function when its body is one expression made of names, not of keywords or types. */
    private static boolean isExpressible(Macro macro) {
        if (macro.body().isEmpty()) return false;
        for (Token token : macro.body()) {
            if (token.is("#") || token.is("##") || token.isWord() && (NOT_EXPRESSIONS.contains(token.text()) || AvelSourceParser.QUALIFIERS.contains(token.text()))) return false;
        }
        if (macro.body().size() == 1 && macro.body().get(0).isWord() && AvelSourceTypes.isTypeName(macro.body().get(0).text())) return false;
        return AvelSourceParser.expression(macro.body()) != null;
    }

    private void undefine(String name) {
        if (this.options.containsKey(name) && !this.macros.containsKey(name)) return;
        this.assign(name, new Alternative(this.path(), State.UNDEFINED, null, false));
    }

    /** Puts {@code alternative} in front of the macro's current definitions, which still hold where its condition does not. */
    private void assign(String name, Alternative alternative) {
        List<Alternative> merged = new ArrayList<>();
        merged.add(alternative);
        if (!alternative.condition().equals(TRUE)) {
            for (Alternative earlier : this.macros.getOrDefault(name, List.of(new Alternative(TRUE, State.UNDEFINED, null, false)))) {
                Expr condition = and(not(alternative.condition()), earlier.condition());
                if (!condition.equals(FALSE)) merged.add(new Alternative(condition, earlier.state(), earlier.macro(), earlier.isKept()));
            }
        }
        this.macros.put(name, merged);
    }

    /* Code tokens. */

    private int code(List<Token> tokens, int index) {
        Token token = tokens.get(index);
        List<Alternative> alternatives = token.isWord() ? this.reachable(this.macros.get(token.text())) : null;
        if (alternatives == null || alternatives.stream().noneMatch(AvelSourcePreprocessor::isExpanded)) {
            this.emit(token);
            return index;
        }
        int end = index;
        List<List<Token>> arguments = null;
        boolean isCall = alternatives.stream().anyMatch(alternative -> isExpanded(alternative) && alternative.macro().isFunctionLike());
        if (isCall) {
            if (index + 1 >= tokens.size() || !tokens.get(index + 1).is("(")) {
                this.emit(token);
                return index;
            }
            arguments = new ArrayList<>();
            end = collectArguments(tokens, index + 1, arguments);
        }
        if (alternatives.size() == 1) {
            this.emitAll(this.expansion(token, alternatives.get(0), arguments, new HashSet<>()));
            return end;
        }
        for (int i = 0; i < alternatives.size(); i++) {
            Alternative alternative = alternatives.get(i);
            if (i == 0) this.pieces.add(new Open(alternative.condition(), token.file(), token.line()));
            else this.pieces.add(new Next(i == alternatives.size() - 1 ? null : alternative.condition()));
            this.emitAll(this.expansion(token, alternative, arguments, new HashSet<>()));
        }
        this.pieces.add(new Close());
        return end;
    }

    /** The alternatives that can hold where the current line is reached, as a macro defined inside the {@code #if} it is used in. */
    private List<Alternative> reachable(List<Alternative> alternatives) {
        if (alternatives == null || alternatives.size() == 1) return alternatives;
        Set<Expr> path = conjuncts(this.path());
        // a part is ruled out when the path holds its negation, so "!(A && B)" is ruled out inside "#if A" "#if B"
        return alternatives.stream().filter(alternative -> conjuncts(alternative.condition()).stream().noneMatch(part -> implies(path, not(part)))).toList();
    }

    /**
     * {@code condition} of the conditional on top of the stack, folded to a literal where the conditionals around it
     * decide it, such as an option the code {@code #undef}s inside {@code #if A} tested again there as {@code !A && OPTION}.
     */
    private Expr onPath(Expr condition) {
        if (condition instanceof Literal) return condition;
        Expr enclosing = TRUE;
        for (Frame frame : this.frames) {
            if (frame != this.frames.peek() && frame.isOpened) enclosing = and(frame.condition, enclosing);
        }
        Set<Expr> path = conjuncts(enclosing);
        if (implies(path, condition)) return TRUE;
        return refutes(path, condition) ? FALSE : condition;
    }

    private static boolean refutes(Set<Expr> path, Expr condition) {
        Expr bare = condition instanceof Paren paren ? paren.inner() : condition;
        if (bare instanceof Binary binary && binary.operator().equals("&&")) return refutes(path, binary.left()) || refutes(path, binary.right());
        if (bare instanceof Binary binary && binary.operator().equals("||")) return refutes(path, binary.left()) && refutes(path, binary.right());
        return implies(path, not(bare));
    }

    /** Whether conjuncts {@code path} hold {@code condition}: every conjunct of it, or one side of an {@code ||}. */
    private static boolean implies(Set<Expr> path, Expr condition) {
        Expr bare = condition instanceof Paren paren ? paren.inner() : condition;
        if (path.contains(bare)) return true;
        if (!(bare instanceof Binary binary)) return false;
        if (binary.operator().equals("||")) return implies(path, binary.left()) || implies(path, binary.right());
        return binary.operator().equals("&&") && implies(path, binary.left()) && implies(path, binary.right());
    }

    private static Set<Expr> conjuncts(Expr condition) {
        Set<Expr> parts = new HashSet<>();
        Expr bare = condition instanceof Paren paren ? paren.inner() : condition;
        if (bare instanceof Binary binary && binary.operator().equals("&&")) {
            parts.addAll(conjuncts(binary.left()));
            parts.addAll(conjuncts(binary.right()));
        } else {
            parts.add(bare);
        }
        return parts;
    }

    private static boolean isExpanded(Alternative alternative) {
        return alternative.state() == State.MACRO && !alternative.isKept();
    }

    private List<Token> expansion(Token use, Alternative alternative, List<List<Token>> arguments, Set<String> hidden) {
        if (!isExpanded(alternative)) return List.of(use);
        Macro macro = alternative.macro();
        if (macro.isFunctionLike() && arguments == null) return List.of(use);
        List<Token> substituted = macro.isFunctionLike() ? substitute(macro, arguments, hidden) : macro.body();
        Set<String> inner = new HashSet<>(hidden);
        inner.add(macro.name());
        List<Token> expanded = this.expandConcrete(substituted, inner, false);
        if (expanded.isEmpty()) return expanded;
        List<Token> result = new ArrayList<>(expanded);
        result.set(0, new Token(result.get(0).kind(), result.get(0).text(), use.file(), use.line(), use.comments(), use.trailing()));
        return result;
    }

    private List<Token> substitute(Macro macro, List<List<Token>> arguments, Set<String> hidden) {
        List<Token> result = new ArrayList<>();
        List<Token> body = macro.body();
        for (int i = 0; i < body.size(); i++) {
            Token token = body.get(i);
            if (token.is("#") && i + 1 < body.size() && macro.parameters().contains(body.get(i + 1).text())) {
                StringBuilder text = new StringBuilder();
                for (Token argument : arguments.get(macro.parameters().indexOf(body.get(++i).text()))) text.append(argument.text());
                result.add(token.withText("\"" + text + "\""));
                continue;
            }
            if (token.is("##") && !result.isEmpty() && i + 1 < body.size()) {
                Token next = body.get(++i);
                int parameter = macro.parameters().indexOf(next.text());
                String right = parameter < 0 ? next.text() : String.join("", arguments.get(parameter).stream().map(Token::text).toList());
                Token left = result.remove(result.size() - 1);
                result.add(new Token(Kind.WORD, left.text() + right, left.file(), left.line(), List.of(), List.of()));
                continue;
            }
            int parameter = token.isWord() ? macro.parameters().indexOf(token.text()) : -1;
            boolean isPasted = i + 1 < body.size() && body.get(i + 1).is("##");
            if (parameter < 0 || parameter >= arguments.size()) result.add(token);
            else result.addAll(isPasted ? arguments.get(parameter) : this.expandConcrete(arguments.get(parameter), hidden, false));
        }
        return result;
    }

    /**
     * Expands every macro with one unconditional definition in {@code tokens}; {@code isCondition} expands kept macros too,
     * as a {@code #if} needs their values.
     */
    private List<Token> expandConcrete(List<Token> tokens, Set<String> hidden, boolean isCondition) {
        List<Token> result = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            List<Alternative> alternatives = token.isWord() && !hidden.contains(token.text()) ? this.reachable(this.macros.get(token.text())) : null;
            Alternative only = alternatives != null && alternatives.size() == 1 ? alternatives.get(0) : null;
            boolean isExpandable = only != null && only.state() == State.MACRO && (isCondition || !only.isKept());
            if (!isExpandable) {
                result.add(token);
                continue;
            }
            List<List<Token>> arguments = null;
            if (only.macro().isFunctionLike()) {
                if (i + 1 >= tokens.size() || !tokens.get(i + 1).is("(")) {
                    result.add(token);
                    continue;
                }
                arguments = new ArrayList<>();
                i = collectArguments(tokens, i + 1, arguments);
            }
            List<Token> substituted = only.macro().isFunctionLike() ? this.substitute(only.macro(), arguments, hidden) : only.macro().body();
            Set<String> inner = new HashSet<>(hidden);
            inner.add(token.text());
            result.addAll(this.expandConcrete(substituted, inner, isCondition));
        }
        return result;
    }

    /** Reads the arguments of a call whose {@code (} is at {@code open}; returns the index of its {@code )}. */
    private static int collectArguments(List<Token> tokens, int open, List<List<Token>> arguments) {
        int depth = 0;
        List<Token> current = new ArrayList<>();
        for (int i = open; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.is("(")) {
                if (depth++ == 0) continue;
            } else if (token.is(")")) {
                if (--depth == 0) {
                    if (!current.isEmpty() || !arguments.isEmpty()) arguments.add(current);
                    return i;
                }
            } else if (token.is(",") && depth == 1) {
                arguments.add(current);
                current = new ArrayList<>();
                continue;
            }
            current.add(token.bare());
        }
        arguments.add(current);
        return tokens.size() - 1;
    }

    private void emitAll(List<Token> tokens) {
        for (Token token : tokens) this.emit(token);
    }

    private void emit(Token token) {
        if (token.is("{")) this.braceDepth++;
        else if (token.is("}")) this.braceDepth--;
        else if (token.isWord()) this.emittedWords.add(token.text());
        this.readDrawBuffers(token.comments());
        this.readDrawBuffers(token.trailing());
        if (!this.pendingComments.isEmpty()) token = new Token(token.kind(), token.text(), token.file(), token.line(), this.takeComments(token.file(), token.comments()), token.trailing());
        this.pieces.add(new Code(token));
    }

    /* Conditions. */

    private Expr defined(String name) {
        List<Alternative> alternatives = this.macros.get(name);
        if (alternatives == null) return FALSE;
        Expr result = FALSE;
        for (int i = alternatives.size() - 1; i >= 0; i--) {
            Alternative alternative = alternatives.get(i);
            Expr holds = switch (alternative.state()) {
                case UNDEFINED -> FALSE;
                case MACRO -> TRUE;
                case OPTION -> this.options.get(name) ? new Name(name) : TRUE;
            };
            result = alternative.condition().equals(TRUE) ? holds : or(and(alternative.condition(), holds), and(not(alternative.condition()), result));
        }
        return result;
    }

    /** Folds a {@code #if} expression to a literal when the environment decides it, or to an AvelSL condition over options. */
    private Expr condition(String text, Token at) {
        List<Token> tokens = AvelSourceLexer.tokenize(text, at.file());
        List<Token> resolved = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (!token.is("defined")) {
                resolved.add(token);
                continue;
            }
            boolean isParenthesized = i + 1 < tokens.size() && tokens.get(i + 1).is("(");
            int nameIndex = isParenthesized ? i + 2 : i + 1;
            if (nameIndex >= tokens.size()) break;
            String placeholder = DEFINED_PLACEHOLDER + this.definedResults.size();
            this.definedResults.put(placeholder, this.defined(tokens.get(nameIndex).text()));
            resolved.add(new Token(Kind.WORD, placeholder, at.file(), at.line(), List.of(), List.of()));
            i = isParenthesized ? nameIndex + 1 : nameIndex;
        }
        List<Token> expanded = this.expandConcrete(resolved, new HashSet<>(), true);
        Expr parsed = AvelSourceParser.expression(expanded);
        // The NVIDIA driver reads the leading expression of #if A B and packs tested only there ship such typos.
        for (int end = expanded.size() - 1; parsed == null && end > 0; end--) {
            parsed = AvelSourceParser.expression(expanded.subList(0, end));
            if (parsed != null) this.problem(at, "#if " + text + " has tokens after its expression; it reads as #if " + AvelSourcePrinter.expression(parsed) + ", as the NVIDIA driver does");
        }
        if (parsed == null) {
            this.problem(at, "#if " + text + " is not an expression; it is taken as false");
            return FALSE;
        }
        return this.truth(this.fold(parsed, 0));
    }

    private Expr fold(Expr expression, int depth) {
        if (depth > 64) return new Literal("0");
        if (expression instanceof Literal literal) return number(literal.text());
        if (expression instanceof Name name) return this.foldName(name.name(), depth);
        if (expression instanceof Paren paren) {
            Expr inner = this.fold(paren.inner(), depth + 1);
            return inner instanceof Literal ? inner : new Paren(inner);
        }
        if (expression instanceof Unary unary) return this.foldUnary(unary.operator(), this.fold(unary.operand(), depth + 1));
        if (expression instanceof Binary binary) return this.foldBinary(binary.operator(), this.fold(binary.left(), depth + 1), this.fold(binary.right(), depth + 1));
        if (expression instanceof Ternary ternary) {
            Expr condition = this.truth(this.fold(ternary.condition(), depth + 1));
            Expr then = this.fold(ternary.then(), depth + 1);
            Expr otherwise = this.fold(ternary.otherwise(), depth + 1);
            if (condition instanceof Literal literal) return isTrue(literal) ? then : otherwise;
            return new Ternary(condition, then, otherwise);
        }
        if (expression instanceof Call call && call.callee() instanceof Name name && name.name().equals("defined") && call.arguments().size() == 1 && call.arguments().get(0) instanceof Name argument) {
            return this.defined(argument.name());
        }
        return new Literal("0");
    }

    private Expr foldName(String name, int depth) {
        Expr defined = this.definedResults.get(name);
        if (defined != null) return defined;
        List<Alternative> alternatives = this.macros.get(name);
        if (alternatives == null) return new Literal("0");
        Expr result = new Literal("0");
        for (int i = alternatives.size() - 1; i >= 0; i--) {
            Alternative alternative = alternatives.get(i);
            Expr value = switch (alternative.state()) {
                case UNDEFINED -> new Literal("0");
                case OPTION -> new Name(name);
                case MACRO -> {
                    Expr parsed = alternative.macro().isFunctionLike() ? null : AvelSourceParser.expression(this.expandConcrete(alternative.macro().body(), new HashSet<>(Set.of(name)), true));
                    yield parsed == null ? new Literal("0") : this.fold(parsed, depth + 1);
                }
            };
            if (alternative.condition().equals(TRUE)) {
                result = value;
            } else if (!value.equals(result)) {
                result = new Ternary(alternative.condition(), value, result);
            }
        }
        return result;
    }

    private Expr foldUnary(String operator, Expr operand) {
        if (operator.equals("!")) return not(this.truth(operand));
        if (!(operand instanceof Literal literal) || isBoolean(literal)) return new Unary(operator, operand);
        double value = Double.parseDouble(literal.text());
        return switch (operator) {
            case "-" -> number(-value, isWhole(literal));
            case "~" -> new Literal(Long.toString(~(long) value));
            default -> literal;
        };
    }

    private Expr foldBinary(String operator, Expr left, Expr right) {
        if (operator.equals("&&")) return and(this.truth(left), this.truth(right));
        if (operator.equals("||")) return or(this.truth(left), this.truth(right));
        if (left instanceof Literal a && right instanceof Literal b) {
            double x = numeric(a);
            double y = numeric(b);
            boolean isWhole = isWhole(a) && isWhole(b);
            return switch (operator) {
                case "+" -> number(x + y, isWhole);
                case "-" -> number(x - y, isWhole);
                case "*" -> number(x * y, isWhole);
                case "/" -> y == 0 ? new Literal("0") : number(isWhole ? (double) ((long) x / (long) y) : x / y, isWhole);
                case "%" -> y == 0 ? new Literal("0") : number(x % y, isWhole);
                case "==" -> bool(x == y);
                case "!=" -> bool(x != y);
                case "<" -> bool(x < y);
                case ">" -> bool(x > y);
                case "<=" -> bool(x <= y);
                case ">=" -> bool(x >= y);
                case "&" -> new Literal(Long.toString((long) x & (long) y));
                case "|" -> new Literal(Long.toString((long) x | (long) y));
                case "^" -> new Literal(Long.toString((long) x ^ (long) y));
                case "<<" -> new Literal(Long.toString((long) x << (long) y));
                case ">>" -> new Literal(Long.toString((long) x >> (long) y));
                default -> new Literal("0");
            };
        }
        if (RELATIONAL.contains(operator)) return new Binary(operator, numericSide(left), numericSide(right));
        return new Binary(operator, left, right);
    }

    /** A toggle compared with a number, as in {@code #if SHADOWS == 1}, compares its int value. */
    private static Expr numericSide(Expr side) {
        if (side instanceof Literal literal && isBoolean(literal)) return new Literal(isTrue(literal) ? "1" : "0");
        return isBooleanExpression(side) ? new Call(new Name("int"), List.of(side)) : side;
    }

    static boolean isBooleanExpression(Expr expression) {
        if (expression instanceof Literal literal) return isBoolean(literal);
        if (expression instanceof Unary unary) return unary.operator().equals("!");
        if (expression instanceof Binary binary) return RELATIONAL.contains(binary.operator()) || binary.operator().equals("&&") || binary.operator().equals("||");
        if (expression instanceof Paren paren) return isBooleanExpression(paren.inner());
        if (expression instanceof Ternary ternary) return isBooleanExpression(ternary.then()) && isBooleanExpression(ternary.otherwise());
        return false;
    }

    /** Turns a folded value into a condition: a number tests against zero, a toggle option stays as it is. */
    private Expr truth(Expr value) {
        if (value instanceof Literal literal) return isBoolean(literal) ? literal : bool(numeric(literal) != 0);
        if (isBooleanExpression(value) || value instanceof Name name && Boolean.TRUE.equals(this.options.get(name.name()))) return value;
        return new Binary("!=", value, new Literal("0"));
    }

    static Expr and(Expr left, Expr right) {
        if (left.equals(FALSE) || right.equals(FALSE)) return FALSE;
        if (left.equals(TRUE)) return right;
        if (right.equals(TRUE) || left.equals(right)) return left;
        return new Binary("&&", group(left, "&&"), group(right, "&&"));
    }

    static Expr or(Expr left, Expr right) {
        if (left.equals(TRUE) || right.equals(TRUE)) return TRUE;
        if (left.equals(FALSE)) return right;
        if (right.equals(FALSE) || left.equals(right)) return left;
        return new Binary("||", group(left, "||"), group(right, "||"));
    }

    static Expr not(Expr value) {
        if (value.equals(TRUE)) return FALSE;
        if (value.equals(FALSE)) return TRUE;
        if (value instanceof Unary unary && unary.operator().equals("!")) return unary.operand() instanceof Paren paren ? paren.inner() : unary.operand();
        if (value instanceof Binary binary && RELATIONAL.contains(binary.operator())) {
            String inverse = switch (binary.operator()) {
                case "==" -> "!=";
                case "!=" -> "==";
                case "<" -> ">=";
                case ">" -> "<=";
                case "<=" -> ">";
                default -> "<";
            };
            return new Binary(inverse, binary.left(), binary.right());
        }
        boolean isAtom = value instanceof Name || value instanceof Paren || value instanceof Call;
        return new Unary("!", isAtom ? value : new Paren(value));
    }

    private static Expr group(Expr operand, String operator) {
        if (operand instanceof Binary binary && !binary.operator().equals(operator) && (binary.operator().equals("&&") || binary.operator().equals("||"))) return new Paren(operand);
        if (operand instanceof Ternary) return new Paren(operand);
        return operand;
    }

    private static boolean isBoolean(Literal literal) {
        return literal.text().equals("true") || literal.text().equals("false");
    }

    static boolean isTrue(Literal literal) {
        return isBoolean(literal) ? literal.text().equals("true") : numeric(literal) != 0;
    }

    private static Literal bool(boolean value) {
        return value ? (Literal) TRUE : (Literal) FALSE;
    }

    private static double numeric(Literal literal) {
        if (isBoolean(literal)) return isTrue(literal) ? 1 : 0;
        return Double.parseDouble(literal.text());
    }

    private static boolean isWhole(Literal literal) {
        return !literal.text().contains(".") && !literal.text().contains("e") && !literal.text().contains("E");
    }

    private static Literal number(String text) {
        if (text.equals("true") || text.equals("false")) return new Literal(text);
        String stripped = text.replaceAll("[uUfF]$|[lL][fF]$", "");
        if (stripped.startsWith("0x") || stripped.startsWith("0X")) return new Literal(Long.toString(Long.parseLong(stripped.substring(2), 16)));
        try {
            Double.parseDouble(stripped);
            return new Literal(stripped);
        } catch (NumberFormatException exception) {
            return new Literal("0");
        }
    }

    private static Literal number(double value, boolean isWhole) {
        return new Literal(isWhole ? Long.toString((long) value) : Double.toString(value));
    }
}
