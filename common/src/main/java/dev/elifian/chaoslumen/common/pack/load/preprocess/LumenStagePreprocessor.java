package dev.elifian.chaoslumen.common.pack.load.preprocess;

import dev.elifian.chaoslumen.common.pack.load.LumenOptionAppliedFiles;
import dev.elifian.chaoslumen.common.pack.load.include.LumenIncludePaths;
import dev.elifian.chaoslumen.common.pack.load.include.LumenIncludedFile;
import dev.elifian.chaoslumen.common.pack.load.include.LumenLineFileIndex;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class LumenStagePreprocessor {
    private static final int MAX_INCLUDE_DEPTH = 64;
    private static final int FIRST_LINE = 1;

    private final LumenOptionAppliedFiles files;
    private final LumenLineFileIndex lineFileIndex;
    private final List<String> problems;
    private final LumenMacroTable macros;
    private final LumenCodeMacroExpander expander;
    private final LumenStageOutput output;
    private final Deque<String> includeStack = new ArrayDeque<>();

    public LumenStagePreprocessor(LumenOptionAppliedFiles files, LumenLineFileIndex lineFileIndex,
            List<String> problems) {
        this.files = files;
        this.lineFileIndex = lineFileIndex;
        this.problems = problems;
        this.macros = new LumenMacroTable(problems);
        this.expander = new LumenCodeMacroExpander(this.macros);
        this.output = new LumenStageOutput(lineFileIndex);
    }

    public String preprocess(String stagePath, Map<String, String> environmentMacros) throws IOException {
        for (Map.Entry<String, String> macro : environmentMacros.entrySet()) {
            this.macros.define(macro.getKey(), macro.getValue());
        }
        preprocessFile(stagePath);
        return this.output.finish();
    }

    private void preprocessFile(String path) throws IOException {
        List<String> physicalLines = requireLines(path);
        if (this.includeStack.size() >= MAX_INCLUDE_DEPTH) {
            reportProblem(path, FIRST_LINE, "include nesting too deep");
            return;
        }
        this.includeStack.push(path);
        LumenIncludedFile file = new LumenIncludedFile(path, this.lineFileIndex.indexOf(path), physicalLines);
        while (file.lines().hasNextLine()) {
            preprocessNextLine(file);
        }
        reportUnterminatedConditionals(file);
        this.includeStack.pop();
    }

    private List<String> requireLines(String path) throws IOException {
        List<String> physicalLines = this.files.linesOf(path);
        if (physicalLines == null) {
            throw new IllegalStateException("missing file " + path);
        }
        return physicalLines;
    }

    private void preprocessNextLine(LumenIncludedFile file) throws IOException {
        LumenLogicalLineReader lines = file.lines();
        lines.readNextLine();
        this.macros.location(LumenIncludePaths.displayName(file.path()) + ":" + lines.lineNumber());
        if (file.isInsideBlockComment()) {
            continueBlockComment(file);
        } else if (LumenDirectiveLine.isDirective(lines.text())) {
            preprocessDirective(file, LumenDirectiveLine.parse(lines.text()));
        } else {
            preprocessCode(file);
        }
    }

    private void continueBlockComment(LumenIncludedFile file) {
        String line = file.lines().text();
        int commentEnd = LumenCommentScanner.findBlockCommentEnd(line, 0);
        if (commentEnd == LumenCommentScanner.NOT_FOUND) {
            emitIfActive(file, line);
            return;
        }
        if (!file.isActive()) {
            file.setInsideBlockComment(LumenCommentScanner.endsInsideBlockComment(line, commentEnd));
            return;
        }
        LumenScannedLine codeAfterComment = this.expander.expandCodeSegments(line, commentEnd);
        file.setInsideBlockComment(codeAfterComment.endsInsideBlockComment());
        emit(file, line.substring(0, commentEnd) + codeAfterComment.text());
    }

    private void preprocessCode(LumenIncludedFile file) {
        LumenLogicalLineReader lines = file.lines();
        if (!file.isActive()) {
            file.setInsideBlockComment(LumenCommentScanner.endsInsideBlockComment(lines.text(), 0));
            return;
        }
        joinMultilineMacroInvocation(lines);
        LumenScannedLine expanded = this.expander.expandCodeSegments(lines.text(), 0);
        file.setInsideBlockComment(expanded.endsInsideBlockComment());
        emit(file, expanded.text());
    }

    private void joinMultilineMacroInvocation(LumenLogicalLineReader lines) {
        while (lines.hasNextLine()) {
            String text = lines.text();
            int codeEnd = LumenCommentScanner.codeEnd(text);
            boolean isInvocationOpen = !LumenCommentScanner.isBlockCommentAt(text, codeEnd)
                    && this.macros.endsInsideInvocation(text, 0, codeEnd);
            if (!isInvocationOpen || lines.isNextLineDirective()) {
                return;
            }
            lines.appendNextLine(codeEnd);
        }
    }

    private void preprocessDirective(LumenIncludedFile file, LumenDirectiveLine directive) throws IOException {
        file.setInsideBlockComment(directive.endsInsideBlockComment());
        switch (directive.name()) {
            case "if" -> handleIf(file, directive);
            case "ifdef" -> handleIfdef(file, directive);
            case "ifndef" -> handleIfndef(file, directive);
            case "elif" -> handleElif(file, directive);
            case "else" -> handleElse(file, directive);
            case "endif" -> handleEndif(file, directive);
            default -> {
                if (file.isActive()) {
                    handleActiveDirective(file, directive);
                }
            }
        }
    }

    private void handleActiveDirective(LumenIncludedFile file, LumenDirectiveLine directive) throws IOException {
        switch (directive.name()) {
            case "define" -> this.macros.defineDirective(directive.arguments());
            case "undef" -> this.macros.undefine(directive.firstArgumentIdentifier());
            case "include" -> handleInclude(file, directive);
            case "version" -> handleVersion(file, directive);
            case "extension" -> this.output.hoistExtension(directive.line().strip());
            case "pragma" -> emit(file, directive.withoutIndentation());
            case "line" -> handleLine(file, directive);
            case "error" -> reportProblem(file, "#error " + directive.arguments());
            case "warning", "" -> {
            }
            default -> reportProblem(file, "unknown directive #" + directive.name());
        }
    }

    private void handleIf(LumenIncludedFile file, LumenDirectiveLine directive) {
        boolean isParentActive = file.isActive();
        boolean isConditionTrue = isParentActive && this.macros.evaluate(directive.arguments());
        file.conditionals().open(isParentActive, isConditionTrue);
    }

    private void handleIfdef(LumenIncludedFile file, LumenDirectiveLine directive) {
        openDefinitionCheck(file, directive, true);
    }

    private void handleIfndef(LumenIncludedFile file, LumenDirectiveLine directive) {
        openDefinitionCheck(file, directive, false);
    }

    private void openDefinitionCheck(LumenIncludedFile file, LumenDirectiveLine directive, boolean shouldBeDefined) {
        boolean isParentActive = file.isActive();
        String macroName = directive.firstArgumentIdentifier();
        if (macroName.isEmpty()) {
            if (isParentActive) {
                reportProblem(file, "#" + directive.name() + " without macro name");
            }
            file.conditionals().open(isParentActive, false);
            return;
        }
        boolean isDefined = this.macros.isDefined(macroName);
        file.conditionals().open(isParentActive, isParentActive && isDefined == shouldBeDefined);
    }

    private void handleElif(LumenIncludedFile file, LumenDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        LumenConditionalBlock block = file.conditionals().innermost();
        if (block.hasSeenElse()) {
            reportProblem(file, "#elif after #else");
        }
        if (block.canTakeAnotherBranch()) {
            block.enterElifBranch(this.macros.evaluate(directive.arguments()));
        } else {
            block.skipElifBranch();
        }
    }

    private void handleElse(LumenIncludedFile file, LumenDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        LumenConditionalBlock block = file.conditionals().innermost();
        if (block.hasSeenElse()) {
            reportProblem(file, "duplicate #else");
        }
        block.enterElseBranch();
    }

    private void handleEndif(LumenIncludedFile file, LumenDirectiveLine directive) {
        if (file.conditionals().isEmpty()) {
            reportMissingIf(file, directive);
            return;
        }
        file.conditionals().closeInnermost();
    }

    private void handleInclude(LumenIncludedFile file, LumenDirectiveLine directive) throws IOException {
        Optional<String> target = LumenIncludePaths.parseIncludeTarget(directive.arguments());
        if (target.isEmpty()) {
            reportProblem(file, "malformed #include " + directive.arguments());
            return;
        }
        includeFile(file, target.get());
    }

    private void includeFile(LumenIncludedFile file, String target) throws IOException {
        String resolvedPath = LumenIncludePaths.resolveIncludeTarget(file.path(), target);
        String resolvedName = LumenIncludePaths.displayName(resolvedPath);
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

    private void handleVersion(LumenIncludedFile file, LumenDirectiveLine directive) {
        if (this.output.hasVersion()) {
            reportProblem(file, "duplicate #version ignored");
            return;
        }
        LumenLogicalLineReader lines = file.lines();
        this.output.appendVersion(directive.withoutIndentation(), file.lineFileIndex(), lines.lineNumber(),
                lines.physicalLineCount());
    }

    private void handleLine(LumenIncludedFile file, LumenDirectiveLine directive) {
        LumenLogicalLineReader lines = file.lines();
        this.output.appendLineDirective(directive.withoutIndentation(), file.lineFileIndex(), lines.lineNumber(),
                lines.physicalLineCount());
    }

    private void emitIfActive(LumenIncludedFile file, String text) {
        if (file.isActive()) {
            emit(file, text);
        }
    }

    private void emit(LumenIncludedFile file, String text) {
        LumenLogicalLineReader lines = file.lines();
        this.output.appendLine(text, file.lineFileIndex(), lines.lineNumber(), lines.physicalLineCount());
    }

    private void reportUnterminatedConditionals(LumenIncludedFile file) {
        LumenConditionalStack conditionals = file.conditionals();
        if (!conditionals.isEmpty()) {
            reportProblem(file.path(), file.lines().totalPhysicalLines(),
                    "unterminated #if (" + conditionals.depth() + " open)");
        }
    }

    private void reportMissingIf(LumenIncludedFile file, LumenDirectiveLine directive) {
        reportProblem(file, "#" + directive.name() + " without #if");
    }

    private void reportProblem(LumenIncludedFile file, String message) {
        reportProblem(file.path(), file.lines().lineNumber(), message);
    }

    private void reportProblem(String path, int lineNumber, String message) {
        this.problems.add(LumenIncludePaths.displayName(path) + ":" + lineNumber + ": " + message);
    }
}
