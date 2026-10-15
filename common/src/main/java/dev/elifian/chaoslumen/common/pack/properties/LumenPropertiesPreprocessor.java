package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenConditionalBlock;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenConditionalStack;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable.Token;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class LumenPropertiesPreprocessor {
    private static final String DIRECTIVE_MARKER = "#";
    private static final String PROPERTIES_COMMENT_MARKER = "!";
    private static final String LINE_COMMENT_START = "//";
    private static final String BLOCK_COMMENT_START = "/*";
    private static final char LINE_CONTINUATION = '\\';

    private final LumenMacroTable table;
    private final String fileName;
    private final List<String> problems;
    private final LumenConditionalStack conditionals = new LumenConditionalStack();
    private final StringBuilder output;
    private final boolean expandsMacros;
    private StringBuilder continuedLine;

    private LumenPropertiesPreprocessor(String fileName, List<String> problems, int expectedOutputLength,
            boolean expandsMacros) {
        this.table = new LumenMacroTable(problems);
        this.fileName = fileName;
        this.problems = problems;
        this.output = new StringBuilder(expectedOutputLength);
        this.expandsMacros = expandsMacros;
    }

    public static String preprocess(String text, Map<String, String> macros, String fileName, List<String> problems) {
        return run(text, macros, fileName, problems, true);
    }

    public static String selectBranches(String text, Map<String, String> macros, String fileName,
            List<String> problems) {
        return run(text, macros, fileName, problems, false);
    }

    private static String run(String text, Map<String, String> macros, String fileName, List<String> problems,
            boolean expandsMacros) {
        LumenPropertiesPreprocessor preprocessor = new LumenPropertiesPreprocessor(fileName, problems, text.length(),
                expandsMacros);
        preprocessor.defineMacros(macros);
        preprocessor.processLines(LumenTextLines.split(text));
        preprocessor.reportUnterminatedConditionals();
        return preprocessor.output.toString();
    }

    static List<String> logicalLines(String text) {
        List<String> physicalLines = LumenTextLines.split(text);
        LogicalLineJoiner joiner = new LogicalLineJoiner(physicalLines.size());
        for (String physicalLine : physicalLines) {
            joiner.add(physicalLine.strip());
        }
        return joiner.finish();
    }

    private void defineMacros(Map<String, String> macros) {
        for (Map.Entry<String, String> macro : macros.entrySet()) {
            this.table.define(macro.getKey(), macro.getValue());
        }
    }

    private void processLines(List<String> physicalLines) {
        int lineNumber = 0;
        for (String physicalLine : physicalLines) {
            lineNumber++;
            this.table.location(this.fileName + ":" + lineNumber);
            processLine(physicalLine.strip());
        }
        if (this.continuedLine != null) {
            emit(this.continuedLine.toString());
        }
    }

    private void processLine(String line) {
        if (line.startsWith(DIRECTIVE_MARKER)) {
            handleDirectiveOrComment(line);
            return;
        }
        if (!isActive() || this.continuedLine == null && line.startsWith(PROPERTIES_COMMENT_MARKER)) {
            return;
        }
        if (LogicalLineJoiner.endsWithLineContinuation(line)) {
            if (this.continuedLine == null) {
                this.continuedLine = new StringBuilder();
            }
            this.continuedLine.append(LogicalLineJoiner.withoutLineContinuation(line));
            return;
        }
        if (this.continuedLine != null) {
            line = this.continuedLine.append(line).toString();
            this.continuedLine = null;
        }
        emit(line);
    }

    private void emit(String line) {
        String logicalLine = line.strip();
        if (!logicalLine.isEmpty()) {
            String emitted = this.expandsMacros ? expandPropertyLine(logicalLine)
                    : codeBeforeComment(logicalLine).stripTrailing();
            this.output.append(emitted).append('\n');
        }
    }

    private void handleDirectiveOrComment(String line) {
        LumenTextCursor cursor = new LumenTextCursor(line, DIRECTIVE_MARKER.length());
        cursor.skipSpaces();
        String directiveName = cursor.readIdentifier();
        String arguments = codeBeforeComment(cursor.remaining()).trim();
        switch (directiveName) {
            case "if" -> handleIf(arguments);
            case "ifdef" -> handleIfdef(arguments);
            case "ifndef" -> handleIfndef(arguments);
            case "elif" -> handleElif(arguments);
            case "else" -> handleElse();
            case "endif" -> handleEndif();
            case "define" -> handleDefine(arguments);
            case "undef" -> handleUndef(arguments);
            case "error" -> handleError(arguments);
            default -> {
            }
        }
    }

    private void handleIf(String expression) {
        boolean isParentActive = isActive();
        openConditional(isParentActive, isParentActive && this.table.evaluate(expression));
    }

    private void handleIfdef(String arguments) {
        String macroName = macroNameArgument("ifdef", arguments);
        boolean isParentActive = isActive();
        openConditional(isParentActive, isParentActive && !macroName.isEmpty() && this.table.isDefined(macroName));
    }

    private void handleIfndef(String arguments) {
        String macroName = macroNameArgument("ifndef", arguments);
        boolean isParentActive = isActive();
        openConditional(isParentActive, isParentActive && !macroName.isEmpty() && !this.table.isDefined(macroName));
    }

    private void handleElif(String expression) {
        LumenConditionalBlock block = innermostBlock("elif");
        if (block == null) {
            return;
        }
        if (block.canTakeAnotherBranch()) {
            block.enterElifBranch(this.table.evaluate(expression));
        } else {
            block.skipElifBranch();
        }
    }

    private void handleElse() {
        LumenConditionalBlock block = innermostBlock("else");
        if (block == null) {
            return;
        }
        if (block.hasSeenElse()) {
            this.table.reportProblem("duplicate #else");
        }
        block.enterElseBranch();
    }

    private void handleEndif() {
        if (this.conditionals.isEmpty()) {
            this.table.reportProblem("#endif without #if");
            return;
        }
        this.conditionals.closeInnermost();
    }

    private void handleDefine(String arguments) {
        if (isActive()) {
            this.table.defineDirective(arguments);
        }
    }

    private void handleUndef(String arguments) {
        if (isActive()) {
            this.table.undefine(leadingIdentifier(arguments));
        }
    }

    private void handleError(String message) {
        if (isActive()) {
            this.table.reportProblem("#error " + message);
        }
    }

    private boolean isActive() {
        return this.conditionals.isActive();
    }

    private void openConditional(boolean isParentActive, boolean isActive) {
        this.conditionals.open(isParentActive, isActive);
    }

    private String macroNameArgument(String directiveName, String arguments) {
        String macroName = leadingIdentifier(arguments);
        if (macroName.isEmpty() && isActive()) {
            this.table.reportProblem("#" + directiveName + " without macro name");
        }
        return macroName;
    }

    private static String leadingIdentifier(String text) {
        return new LumenTextCursor(text).readIdentifier();
    }

    private LumenConditionalBlock innermostBlock(String directiveName) {
        if (this.conditionals.isEmpty()) {
            this.table.reportProblem("#" + directiveName + " without #if");
            return null;
        }
        return this.conditionals.innermost();
    }

    private String expandPropertyLine(String line) {
        int codeEnd = codeEnd(line);
        if (!this.table.containsMacro(line, 0, codeEnd)) {
            return line.substring(0, codeEnd).stripTrailing();
        }
        List<Token> tokens = LumenMacroTable.tokenize(line, 0, codeEnd);
        String textBeforeFirstToken = line.substring(0, tokens.get(0).start);
        return textBeforeFirstToken + LumenMacroTable.render(this.table.expand(tokens), line);
    }

    private void reportUnterminatedConditionals() {
        if (!this.conditionals.isEmpty()) {
            this.problems.add(this.fileName + ": unterminated #if (" + this.conditionals.depth() + " open)");
        }
    }

    private static String codeBeforeComment(String text) {
        return text.substring(0, codeEnd(text));
    }

    private static int codeEnd(String text) {
        int lineCommentStart = indexOrLength(text, LINE_COMMENT_START);
        int blockCommentStart = indexOrLength(text, BLOCK_COMMENT_START);
        return Math.min(lineCommentStart, blockCommentStart);
    }

    private static int indexOrLength(String text, String marker) {
        int index = text.indexOf(marker);
        return index < 0 ? text.length() : index;
    }

    private static final class LogicalLineJoiner {
        private final List<String> logicalLines;
        private StringBuilder continuedLine;

        LogicalLineJoiner(int physicalLineCount) {
            this.logicalLines = new ArrayList<>(physicalLineCount);
        }

        void add(String line) {
            if (!isContinuing() && startsWithCommentMarker(line)) {
                this.logicalLines.add(line);
                return;
            }
            if (endsWithLineContinuation(line)) {
                continueWith(withoutLineContinuation(line));
                return;
            }
            completeWith(line);
        }

        List<String> finish() {
            if (isContinuing()) {
                flushContinuedLine();
            }
            return this.logicalLines;
        }

        private boolean isContinuing() {
            return this.continuedLine != null;
        }

        private static boolean startsWithCommentMarker(String line) {
            return line.startsWith(DIRECTIVE_MARKER) || line.startsWith(PROPERTIES_COMMENT_MARKER);
        }

        private static boolean endsWithLineContinuation(String line) {
            int trailingBackslashCount = 0;
            for (int i = line.length() - 1; i >= 0 && line.charAt(i) == LINE_CONTINUATION; i--) {
                trailingBackslashCount++;
            }
            return isOdd(trailingBackslashCount);
        }

        private static boolean isOdd(int count) {
            return count % 2 == 1;
        }

        private static String withoutLineContinuation(String line) {
            return line.substring(0, line.length() - 1);
        }

        private void continueWith(String content) {
            if (isContinuing()) {
                this.continuedLine.append(content);
            } else {
                this.continuedLine = new StringBuilder(content);
            }
        }

        private void completeWith(String content) {
            if (!isContinuing()) {
                this.logicalLines.add(content);
                return;
            }
            this.continuedLine.append(content);
            flushContinuedLine();
        }

        private void flushContinuedLine() {
            this.logicalLines.add(this.continuedLine.toString().strip());
            this.continuedLine = null;
        }
    }
}
