package dev.elifian.avel.common.avsl.convert;

import dev.elifian.avel.common.avsl.parse.AvslTokens;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslLexer;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AvslClassicPreprocessor {
    static final String SOURCE_MARKER = "avsl_source";
    private static final String UNDEFINED = "";
    private static final Pattern DEFINED = Pattern.compile("\\bdefined\\s*(?:\\(\\s*(\\w+)\\s*\\)|(\\w+))");
    private static final Pattern SINGLE_DEFINED = Pattern.compile("(!?)\\s*defined\\s*\\(\\s*(\\w+)\\s*\\)");
    private static final Pattern DISABLED_OPTION = Pattern.compile("//\\s*#\\s*define\\s+(\\w+)");

    private enum Mode { LIVE, KEPT, SKIPPED }

    private static final class Branch {
        final boolean isParentLive;
        final List<String> emittedConditions = new ArrayList<>();
        Mode mode;
        boolean isTaken;
        boolean isEmitted;
        String condition;

        Branch(boolean isParentLive) {
            this.isParentLive = isParentLive;
        }

        void keep(String kept) {
            this.condition = otherwise() + (kept == null ? "" : (this.emittedConditions.isEmpty() ? "" : " && ") + "(" + kept + ")");
            if (this.condition.isEmpty()) this.condition = null;
            if (kept != null) this.emittedConditions.add(kept);
        }

        private String otherwise() {
            List<String> negated = new ArrayList<>();
            for (String previous : this.emittedConditions) negated.add("!(" + previous + ")");
            return String.join(" && ", negated);
        }
    }

    record DrawBuffers(String guard, String comment) {
    }

    private record Condition(Boolean value, String kept) {
    }

    final List<DrawBuffers> drawBuffers = new ArrayList<>();
    private final AvelPackSource source;
    private final Set<String> optionNames;
    private final List<String> notes;
    private final Set<String> keptMacros = new HashSet<>();
    private final Set<String> topLevelMacros = new HashSet<>();
    private final Set<String> seenOptions = new HashSet<>();
    private final Map<String, String> optionConditions = new HashMap<>();
    private final Map<String, String> bodyMacros = new HashMap<>();
    private final AvelMacroTable macros;
    private final Deque<String> includeStack = new ArrayDeque<>();
    private final Deque<Branch> branches = new ArrayDeque<>();
    private final StringBuilder output = new StringBuilder();
    private final StringBuilder code = new StringBuilder();
    private int braceDepth;
    private boolean isBetweenDeclarations = true;
    private int declarationStart;
    private String guardCandidate;

    AvslClassicPreprocessor(AvelPackSource source, Set<String> optionNames, Map<String, String> macros, Set<String> runtimeMacros, List<String> notes) {
        this.source = source;
        this.optionNames = optionNames;
        this.notes = notes;
        this.macros = new AvelMacroTable(new ArrayList<>());
        macros.forEach(this.macros::define);
        this.keptMacros.addAll(runtimeMacros);
        this.topLevelMacros.addAll(runtimeMacros);
    }

    String run(String path) throws IOException {
        processFile(path);
        return this.output.toString();
    }

    String expanded(String text) {
        return hasMacro(text) ? render(text).strip() : text;
    }

    private String expandMacros(String text) {
        return hasMacro(text) ? render(text) : text;
    }

    private boolean hasMacro(String text) {
        return this.macros.containsMacro(text, 0, text.length());
    }

    private String render(String text) {
        return AvelMacroTable.render(this.macros.expand(AvelMacroTable.tokenize(text, 0, text.length())), text);
    }

    private void processFile(String path) throws IOException {
        String text = this.source.exists(path) ? this.source.read(path) : null;
        if (text == null) {
            this.notes.add(AvelIncludePaths.displayName(path) + ": file not found");
            return;
        }
        this.includeStack.push(path);
        markSource(path);
        for (AvslTokens.Token token : AvslTokens.tokenize(text.replace("\r\n", "\n"))) {
            switch (token.kind()) {
                case PREPROCESSOR -> {
                    flushCode();
                    directive(path, token);
                }
                case COMMENT -> comment(token);
                case END_OF_SOURCE -> {
                }
                default -> code(token);
            }
        }
        flushCode();
        if (!this.output.isEmpty() && this.output.charAt(this.output.length() - 1) != '\n') this.output.append('\n');
        this.includeStack.pop();
        if (!this.includeStack.isEmpty()) markSource(this.includeStack.peek());
    }

    private void comment(AvslTokens.Token token) {
        if (!isLive()) return;
        if (token.text().contains("DRAWBUFFERS") || token.text().contains("RENDERTARGETS")) {
            this.drawBuffers.add(new DrawBuffers(keptGuard(), token.text()));
        }
        Matcher disabledOption = DISABLED_OPTION.matcher(token.text());
        if (disabledOption.lookingAt() && this.optionNames.contains(disabledOption.group(1))) {
            this.seenOptions.add(disabledOption.group(1));
        }
        this.code.append(token.text().contains("\n") ? "\n" : " ");
    }

    private void code(AvslTokens.Token token) {
        if (!isLive()) return;
        this.code.append(token.isIdentifier() ? bodyCodeName(token.text()) : token.text());
        if (token.is("{")) this.braceDepth++;
        else if (token.is("}")) this.braceDepth--;
        if (this.braceDepth == 0 && (token.is(";") || token.is("}"))) {
            flushCode();
            this.bodyMacros.clear();
            this.declarationStart = this.output.length();
            this.isBetweenDeclarations = true;
        } else if (!token.isTrivia()) {
            this.isBetweenDeclarations = false;
        }
    }

    private void markSource(String path) {
        flushCode();
        if (this.braceDepth == 0 && this.isBetweenDeclarations) {
            emitLine("#" + SOURCE_MARKER + " " + AvelIncludePaths.displayName(path));
        }
    }

    private void flushCode() {
        if (this.code.isEmpty()) return;
        String text = this.code.toString();
        if (text.startsWith("\n") && (this.output.isEmpty() || this.output.charAt(this.output.length() - 1) == '\n')) {
            text = text.substring(1);
        }
        this.output.append(expandMacros(text));
        this.code.setLength(0);
    }

    private void directive(String path, AvslTokens.Token token) throws IOException {
        String line = withoutComments(token.text().replace("\\\n", " ")).strip().substring(1).strip();
        String name = line.split("[\\s(]", 2)[0];
        String arguments = line.substring(name.length()).strip();
        String ifndefMacro = this.guardCandidate;
        this.guardCandidate = name.equals("ifndef") ? firstWord(arguments) : null;
        switch (name) {
            case "if" -> open(isLive() ? evaluate(arguments) : null);
            case "ifdef" -> open(isLive() ? definedCheck(firstWord(arguments), true) : null);
            case "ifndef" -> open(isLive() ? definedCheck(firstWord(arguments), false) : null);
            case "elif" -> elif(arguments);
            case "else" -> otherwise();
            case "endif" -> close();
            default -> {
                boolean isIncludeGuard = name.equals("define") && arguments.equals(ifndefMacro);
                if (isLive() && !(isIncludeGuard && isInsideKeptBranch())) {
                    activeDirective(path, token.line(), name, arguments, line);
                }
            }
        }
    }

    private void activeDirective(String path, int lineNumber, String name, String arguments, String line) throws IOException {
        String where = AvelIncludePaths.displayName(path) + ":" + lineNumber;
        switch (name) {
            case "define" -> define(where, arguments, line);
            case "undef" -> undefine(where, firstWord(arguments));
            case "include" -> include(path, where, arguments);
            case "extension" -> this.notes.add(where + ": dropped #extension " + arguments);
            case "version", "pragma", "line", "" -> {
            }
            case "error" -> this.notes.add(where + ": #error " + arguments);
            default -> this.notes.add(where + ": dropped unknown directive #" + name);
        }
    }

    private void define(String where, String arguments, String line) {
        String macro = firstWord(arguments);
        if (this.optionNames.contains(macro)) {
            defineOption(macro);
        } else if (isInsideKeptBranch() || this.keptMacros.contains(macro)) {
            this.keptMacros.add(macro);
            this.macros.undefine(macro);
            if (this.braceDepth == 0) {
                this.topLevelMacros.add(macro);
                emitLine("#" + line);
            } else {
                defineInBody(where, macro, arguments);
            }
        } else {
            this.macros.defineDirective(arguments);
        }
    }

    private void defineOption(String macro) {
        String condition = keptGuard();
        String known = this.optionConditions.get(macro);
        if (!this.seenOptions.contains(macro) && condition != null) this.optionConditions.put(macro, condition);
        else if (known != null && condition == null) this.optionConditions.remove(macro);
        else if (known != null) this.optionConditions.put(macro, known + " || " + condition);
        this.seenOptions.add(macro);
    }

    private void undefine(String where, String macro) {
        if (this.optionNames.contains(macro)) {
            undefineOption(macro);
        } else if (isInsideKeptBranch() || this.keptMacros.contains(macro)) {
            if (this.braceDepth == 0) emitLine("#undef " + macro);
            else undefineInBody(where, macro);
            this.notes.add(where + ": #undef " + macro + " under an option condition; AvelSL has no #undef");
        } else {
            this.macros.undefine(macro);
        }
    }

    private void undefineOption(String macro) {
        String condition = keptGuard();
        String undefined = condition == null ? "0" : "!" + condition;
        String known = this.optionConditions.get(macro);
        this.optionConditions.put(macro, known == null ? undefined : "(" + known + ") && " + undefined);
    }

    private void defineInBody(String where, String macro, String arguments) {
        String scoped = macro + "_" + where.replaceAll("\\W", "_");
        String define = "#define " + scoped + arguments.substring(macro.length()) + "\n";
        String guard = keptGuard();
        String outside = this.bodyMacros.getOrDefault(macro, this.topLevelMacros.contains(macro) ? macro : UNDEFINED);
        String fallback = outside.equals(UNDEFINED) ? "" : "#else\n#if defined(" + outside + ")\n#define " + scoped + " " + outside + "\n#endif\n";
        String hoisted = guard == null ? define : "#if " + guard + "\n" + define + fallback + "#endif\n";
        this.bodyMacros.put(macro, scoped);
        this.keptMacros.add(scoped);
        this.topLevelMacros.add(scoped);
        insertBeforeDeclaration(hoisted);
    }

    private void undefineInBody(String where, String macro) {
        String outside = this.bodyMacros.getOrDefault(macro, this.topLevelMacros.contains(macro) ? macro : UNDEFINED);
        String guard = keptGuard();
        if (guard == null || outside.equals(UNDEFINED)) {
            this.bodyMacros.put(macro, UNDEFINED);
            return;
        }
        String scoped = macro + "_" + where.replaceAll("\\W", "_");
        this.bodyMacros.put(macro, scoped);
        this.keptMacros.add(scoped);
        this.topLevelMacros.add(scoped);
        insertBeforeDeclaration("#if !(" + guard + ")\n#if defined(" + outside + ")\n#define " + scoped + " " + outside + "\n#endif\n#endif\n");
    }

    private void insertBeforeDeclaration(String hoisted) {
        String text = this.declarationStart > 0 && this.output.charAt(this.declarationStart - 1) != '\n' ? "\n" + hoisted : hoisted;
        this.output.insert(this.declarationStart, text);
        this.declarationStart += text.length();
    }

    private String bodyCodeName(String name) {
        String scoped = this.bodyMacros.get(name);
        return scoped == null || scoped.equals(UNDEFINED) ? name : scoped;
    }

    private String bodyName(String name) {
        String scoped = this.bodyMacros.get(name);
        if (scoped == null) return isKept(name) ? name : "0";
        return scoped.equals(UNDEFINED) ? "0" : scoped;
    }

    private void include(String path, String where, String arguments) throws IOException {
        Optional<String> target = AvelIncludePaths.parseIncludeTarget(arguments);
        if (target.isEmpty()) {
            this.notes.add(where + ": malformed #include " + arguments);
            return;
        }
        String resolved = AvelIncludePaths.resolveIncludeTarget(path, target.get());
        if (this.includeStack.contains(resolved)) {
            this.notes.add(where + ": include cycle through " + AvelIncludePaths.displayName(resolved));
            return;
        }
        processFile(resolved);
    }

    private void open(Condition condition) {
        Branch branch = new Branch(isLive());
        this.branches.push(branch);
        if (!branch.isParentLive) {
            branch.mode = Mode.SKIPPED;
            branch.isTaken = true;
        } else if (condition.kept() != null) {
            emitLine(conditionLine("#if ", condition.kept()));
            branch.mode = Mode.KEPT;
            branch.keep(condition.kept());
            branch.isEmitted = true;
        } else {
            branch.isTaken = condition.value();
            branch.mode = branch.isTaken ? Mode.LIVE : Mode.SKIPPED;
        }
    }

    private void elif(String arguments) {
        Branch branch = this.branches.peek();
        if (branch == null) return;
        if (branch.isTaken) {
            branch.mode = Mode.SKIPPED;
            return;
        }
        Condition condition = evaluate(arguments);
        if (condition.kept() != null) {
            emitLine(conditionLine(branch.isEmitted ? "#elif " : "#if ", condition.kept()));
            branch.mode = Mode.KEPT;
            branch.keep(condition.kept());
            branch.isEmitted = true;
        } else if (condition.value()) {
            enterTakenBranch(branch);
        } else {
            branch.mode = Mode.SKIPPED;
        }
    }

    private void otherwise() {
        Branch branch = this.branches.peek();
        if (branch == null) return;
        if (branch.isTaken) branch.mode = Mode.SKIPPED;
        else enterTakenBranch(branch);
    }

    private void enterTakenBranch(Branch branch) {
        branch.isTaken = true;
        if (branch.isEmitted) {
            emitLine("#else");
            branch.mode = Mode.KEPT;
            branch.keep(null);
        } else {
            branch.mode = Mode.LIVE;
        }
    }

    private void close() {
        Branch branch = this.branches.poll();
        if (branch != null && branch.isEmitted) emitLine("#endif");
    }

    private Condition definedCheck(String macro, boolean shouldBeDefined) {
        if (isKept(macro)) return new Condition(null, (shouldBeDefined ? "" : "!") + definedTest(macro));
        return new Condition(this.macros.isDefined(macro) == shouldBeDefined, null);
    }

    private Condition evaluate(String expression) {
        String text = expandMacros(withDefinedSettled(expression));
        boolean dependsOnOptions = false;
        StringBuilder kept = new StringBuilder();
        for (AvslTokens.Token token : AvslTokens.tokenize(text)) {
            if (token.isEnd()) continue;
            boolean isName = token.isIdentifier() && !token.text().equals("defined");
            if (isName && isKept(token.text())) dependsOnOptions = true;
            kept.append(isName ? bodyName(token.text()) : token.text());
        }
        if (!dependsOnOptions) return new Condition(this.macros.evaluate(text), null);
        String condition = kept.toString().strip();
        List<String> problems = new ArrayList<>();
        new AvelMacroTable(problems).evaluate(condition);
        if (problems.isEmpty()) return new Condition(null, condition);
        this.notes.add(AvelIncludePaths.displayName(this.includeStack.peek()) + ": #if " + expression.strip() + " is not a valid expression; its branch is dropped");
        return new Condition(false, null);
    }

    private String withDefinedSettled(String expression) {
        Matcher defined = DEFINED.matcher(expression);
        StringBuilder settled = new StringBuilder();
        while (defined.find()) {
            String macro = defined.group(1) != null ? defined.group(1) : defined.group(2);
            String replacement = isKept(macro) ? definedTest(macro) : this.macros.isDefined(macro) ? "1" : "0";
            defined.appendReplacement(settled, Matcher.quoteReplacement(replacement));
        }
        defined.appendTail(settled);
        return settled.toString();
    }

    private String definedTest(String macro) {
        String scoped = this.bodyMacros.get(macro);
        if (scoped != null) return scoped.equals(UNDEFINED) ? "0" : "defined(" + scoped + ")";
        String condition = this.optionConditions.get(macro);
        return condition == null ? "defined(" + macro + ")" : "(defined(" + macro + ") && " + condition + ")";
    }

    private static String conditionLine(String directive, String condition) {
        Matcher single = SINGLE_DEFINED.matcher(condition);
        if (directive.equals("#if ") && single.matches()) {
            return (single.group(1).isEmpty() ? "#ifdef " : "#ifndef ") + single.group(2);
        }
        return directive + condition;
    }

    private boolean isKept(String name) {
        return this.seenOptions.contains(name) || this.keptMacros.contains(name);
    }

    private boolean isLive() {
        Branch branch = this.branches.peek();
        return branch == null || branch.mode != Mode.SKIPPED;
    }

    private String keptGuard() {
        List<String> conditions = new ArrayList<>();
        Iterator<Branch> outward = this.branches.descendingIterator();
        while (outward.hasNext()) {
            Branch branch = outward.next();
            if (branch.mode == Mode.KEPT && branch.condition != null) conditions.add(branch.condition);
        }
        return conditions.isEmpty() ? null : "(" + String.join(") && (", conditions) + ")";
    }

    private boolean isInsideKeptBranch() {
        for (Branch branch : this.branches) {
            if (branch.mode == Mode.KEPT) return true;
        }
        return false;
    }

    private void emitLine(String line) {
        if (!this.output.isEmpty() && this.output.charAt(this.output.length() - 1) != '\n') this.output.append('\n');
        this.output.append(line).append('\n');
        if (this.braceDepth == 0 && this.isBetweenDeclarations) this.declarationStart = this.output.length();
    }

    private static String firstWord(String text) {
        return text.split("[^\\w]", 2)[0];
    }

    private static String withoutComments(String line) {
        StringBuilder text = new StringBuilder();
        for (AvelGlslLexer.Token token : AvelGlslLexer.tokenize(line.substring(1))) {
            if (token.kind() != AvelGlslLexer.Kind.COMMENT) text.append(token.text());
        }
        return "#" + text;
    }
}
