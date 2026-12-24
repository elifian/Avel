package dev.elifian.avel.common.pack.load.preprocess;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.load.AvelOptionAppliedFiles;
import dev.elifian.avel.common.pack.load.include.AvelIncludePaths;
import dev.elifian.avel.common.pack.load.include.AvelIncludedFile;
import dev.elifian.avel.common.pack.load.include.AvelLineFileIndex;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroEvaluationCache;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class AvelStagePreprocessor {
    private static final int MAX_PROCESSED_LINES = 1_000_000;

    private final AvelOptionAppliedFiles files;
    /**
     * Numbered per stage: a stage's text, and with it the program cache key, must not change when an option turns
     * another program on or off.
     */
    private final AvelLineFileIndex lineFileIndex = new AvelLineFileIndex();
    private final List<String> problems;
    private final AvelMacroTable macros;
    private final AvelCodeMacroExpander expander;
    private final AvelStageOutput output;
    private final Deque<String> includeStack = new ArrayDeque<>();
    private final Set<String> includedPaths = new LinkedHashSet<>();
    private int processedLines;
    private boolean isTruncated;

    public AvelStagePreprocessor(AvelOptionAppliedFiles files, AvelMacroEvaluationCache evaluations, List<String> problems) {
        this.files = files;
        this.problems = problems;
        this.macros = new AvelMacroTable(problems, evaluations);
        this.expander = new AvelCodeMacroExpander(this.macros);
        this.output = new AvelStageOutput(this.lineFileIndex);
    }

    public String preprocess(String stagePath, Map<String, String> environmentMacros) throws IOException {
        for (Map.Entry<String, String> macro : environmentMacros.entrySet()) {
            this.macros.define(macro.getKey(), macro.getValue());
        }
        preprocessFile(stagePath);
        return this.output.finish();
    }

    public Set<String> includedPaths() {
        return this.includedPaths;
    }

    private void preprocessFile(String path) throws IOException {
        List<String> physicalLines = requireLines(path);
        this.includedPaths.add(path);
        this.includeStack.push(path);
        AvelIncludedFile file = new AvelIncludedFile(path, this.lineFileIndex.indexOf(path), physicalLines);
        while (file.lines().hasNextLine() && !isOverBudget(file)) {
            this.processedLines++;
            preprocessNextLine(file);
        }
        reportUnterminatedConditionals(file);
        this.includeStack.pop();
    }

    private boolean isOverBudget(AvelIncludedFile file) {
        if (!this.isTruncated && this.processedLines >= MAX_PROCESSED_LINES) {
            this.isTruncated = true;
            reportProblem(file, "includes expand to more than " + MAX_PROCESSED_LINES + " lines, stage truncated");
        }
        return this.isTruncated;
    }

    private List<String> requireLines(String path) throws IOException {
        List<String> physicalLines = this.files.linesOf(path);
        if (physicalLines == null) throw new IllegalStateException("missing file " + path);
        return physicalLines;
    }

    private void preprocessNextLine(AvelIncludedFile file) throws IOException {
        AvelLogicalLineReader lines = file.lines();
        lines.readNextLine();
        this.macros.location(AvelIncludePaths.displayName(file.path()) + ":" + lines.lineNumber());
        if (file.isInsideBlockComment()) {
            continueBlockComment(file);
        } else if (AvelDirectiveLine.isDirective(lines.text())) {
            preprocessDirective(file, AvelDirectiveLine.parse(lines.text()));
        } else {
            preprocessCode(file);
        }
    }

    private void continueBlockComment(AvelIncludedFile file) {
        String line = file.lines().text();
        int commentEnd = AvelCommentScanner.findBlockCommentEnd(line, 0);
        if (commentEnd == AvelCommentScanner.NOT_FOUND) {
            emitIfActive(file, line);
            return;
        }
        if (!file.isActive()) {
            file.setInsideBlockComment(AvelCommentScanner.endsInsideBlockComment(line, commentEnd));
            return;
        }
        AvelScannedLine codeAfterComment = this.expander.expandCodeSegments(line, commentEnd);
        file.setInsideBlockComment(codeAfterComment.endsInsideBlockComment());
        emit(file, line.substring(0, commentEnd) + codeAfterComment.text());
    }

    private void preprocessCode(AvelIncludedFile file) {
        AvelLogicalLineReader lines = file.lines();
        if (!file.isActive()) {
            file.setInsideBlockComment(AvelCommentScanner.endsInsideBlockComment(lines.text(), 0));
            return;
        }
        joinMultilineMacroInvocation(lines);
        AvelScannedLine expanded = this.expander.expandCodeSegments(lines.text(), 0);
        file.setInsideBlockComment(expanded.endsInsideBlockComment());
        emit(file, expanded.text());
    }

    private void joinMultilineMacroInvocation(AvelLogicalLineReader lines) {
        while (lines.hasNextLine()) {
            String text = lines.text();
            int codeEnd = AvelCommentScanner.codeEnd(text);
            boolean isInvocationOpen = !AvelCommentScanner.isBlockCommentAt(text, codeEnd) && this.macros.endsInsideInvocation(text, 0, codeEnd);
            if (!isInvocationOpen || lines.isNextLineDirective()) return;
            lines.appendNextLine(codeEnd);
        }
    }

    private void preprocessDirective(AvelIncludedFile file, AvelDirectiveLine directive) throws IOException {
        file.setInsideBlockComment(directive.endsInsideBlockComment());
        switch (directive.name()) {
            case "if" -> handleIf(file, directive);
            case "ifdef" -> handleIfdef(file, directive);
            case "ifndef" -> handleIfndef(file, directive);
            case "elif" -> handleElif(file, directive);
            case "else" -> handleElse(file, directive);
            case "endif" -> handleEndif(file, directive);
            default -> {
                if (file.isActive()) handleActiveDirective(file, directive);
            }
        }
    }

    private void handleActiveDirective(AvelIncludedFile file, AvelDirectiveLine directive) throws IOException {
        switch (directive.name()) {
            case "define" -> this.macros.defineDirective(directive.arguments());
            case "undef" -> this.macros.undefine(directive.firstArgumentIdentifier());
            case "include" -> handleInclude(file, directive);
            case "version" -> handleVersion(file, directive);
            case "extension" -> this.output.hoistExtension(directive.line().strip());
            case "pragma" -> emit(file, directive.withoutIndentation());
            case "line" -> handleLine(file, directive);
            case "error" -> warn(file, "#error " + directive.arguments());
            case "warning", "" -> {
            }
            default -> reportProblem(file, "unknown directive #" + directive.name());
        }
    }

    private void handleIf(AvelIncludedFile file, AvelDirectiveLine directive) {
        boolean isParentActive = file.isActive();
        boolean isConditionTrue = isParentActive && this.macros.evaluate(directive.arguments());
        file.conditionals().open(isParentActive, isConditionTrue);
    }

    private void handleIfdef(AvelIncludedFile file, AvelDirectiveLine directive) {
        openDefinitionCheck(file, directive, true);
    }

    private void handleIfndef(AvelIncludedFile file, AvelDirectiveLine directive) {
        openDefinitionCheck(file, directive, false);
    }

    private void openDefinitionCheck(AvelIncludedFile file, AvelDirectiveLine directive, boolean shouldBeDefined) {
        boolean isParentActive = file.isActive();
        String macroName = directive.firstArgumentIdentifier();
        if (macroName.isEmpty()) {
            if (isParentActive) warn(file, "#" + directive.name() + " without macro name, taken");
            file.conditionals().open(isParentActive, isParentActive);
            return;
        }
        boolean isDefined = this.macros.isDefined(macroName);
        file.conditionals().open(isParentActive, isParentActive && isDefined == shouldBeDefined);
    }

    private void handleElif(AvelIncludedFile file, AvelDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        AvelConditionalBlock block = file.conditionals().innermost();
        if (block.hasSeenElse()) reportProblem(file, "#elif after #else");
        if (block.canTakeAnotherBranch()) block.enterElifBranch(this.macros.evaluate(directive.arguments()));
        else block.skipElifBranch();
    }

    private void handleElse(AvelIncludedFile file, AvelDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        AvelConditionalBlock block = file.conditionals().innermost();
        if (block.hasSeenElse()) reportProblem(file, "duplicate #else");
        block.enterElseBranch();
    }

    private void handleEndif(AvelIncludedFile file, AvelDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        file.conditionals().closeInnermost();
    }

    private void handleInclude(AvelIncludedFile file, AvelDirectiveLine directive) throws IOException {
        Optional<String> target = AvelIncludePaths.parseIncludeTarget(directive.arguments());
        if (target.isEmpty()) {
            reportProblem(file, "malformed #include " + directive.arguments());
            return;
        }
        includeFile(file, target.get());
    }

    private void includeFile(AvelIncludedFile file, String target) throws IOException {
        String resolvedPath = AvelIncludePaths.resolveIncludeTarget(file.path(), target);
        String resolvedName = AvelIncludePaths.displayName(resolvedPath);
        if (this.includeStack.contains(resolvedPath)) {
            reportProblem(file, "include cycle: " + resolvedName + " via " + this.includeStack);
            return;
        }
        if (!this.files.exists(resolvedPath)) {
            reportProblem(file, "include not found: " + target + " (" + resolvedName + ")");
            return;
        }
        preprocessFile(resolvedPath);
    }

    private void handleVersion(AvelIncludedFile file, AvelDirectiveLine directive) {
        if (this.output.hasVersion()) {
            reportProblem(file, "duplicate #version ignored");
            return;
        }
        AvelLogicalLineReader lines = file.lines();
        this.output.appendVersion(directive.withoutIndentation(), file.lineFileIndex(), lines.lineNumber(), lines.physicalLineCount());
    }

    private void handleLine(AvelIncludedFile file, AvelDirectiveLine directive) {
        AvelLogicalLineReader lines = file.lines();
        this.output.appendLineDirective(directive.withoutIndentation(), file.lineFileIndex(), lines.lineNumber(), lines.physicalLineCount());
    }

    private void emitIfActive(AvelIncludedFile file, String text) {
        if (file.isActive()) emit(file, text);
    }

    private void emit(AvelIncludedFile file, String text) {
        AvelLogicalLineReader lines = file.lines();
        this.output.appendLine(text, file.lineFileIndex(), lines.lineNumber(), lines.physicalLineCount());
    }

    private void reportUnterminatedConditionals(AvelIncludedFile file) {
        AvelConditionalStack conditionals = file.conditionals();
        if (!conditionals.isEmpty()) {
            reportProblem(file.path(), file.lines().totalPhysicalLines(), "unterminated #if (" + conditionals.depth() + " open)");
        }
    }

    private void reportMissingIf(AvelIncludedFile file, AvelDirectiveLine directive) {
        warn(file, "#" + directive.name() + " without #if, ignored");
    }

    private void warn(AvelIncludedFile file, String message) {
        Avel.LOGGER.warn("{}:{}: {}", AvelIncludePaths.displayName(file.path()), file.lines().lineNumber(), message);
    }

    private void reportProblem(AvelIncludedFile file, String message) {
        reportProblem(file.path(), file.lines().lineNumber(), message);
    }

    private void reportProblem(String path, int lineNumber, String message) {
        this.problems.add(AvelIncludePaths.displayName(path) + ":" + lineNumber + ": " + message);
    }
}
