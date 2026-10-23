package dev.elifian.avel.common.avsl.compile;

import dev.elifian.avel.common.avsl.parse.AvslModule;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leads GPU compile errors in generated stages back to the AvelSL line. Generated code carries a marker comment before
 * each piece of AvelSL it holds; the driver counts lines through {@code #line} directives, which this class replays
 * over the exact text the driver compiled.
 */
public final class AvslSourceLines {
    private static final String ORIGIN_MARKER = "// avsl ";
    private static final String END_MARKER = ORIGIN_MARKER + "-";
    private static final Pattern LINE_DIRECTIVE = Pattern.compile("\\s*#\\s*line\\s+(\\d+)(?:\\s+(\\d+))?.*");
    private static final int ANY_SOURCE_STRING = -1;
    /** Mesa {@code 0:12(5):}, NVIDIA {@code 0(12) :}, glslang, AMD and Intel {@code ERROR: 0:12:}, shaderc {@code name:12: error}. */
    private static final List<Pattern> ERROR_REFERENCES = List.of(
            Pattern.compile("\\b(\\d+):(\\d+)\\(\\d+\\)"),
            Pattern.compile("\\b(\\d+)\\((\\d+)\\) ?:"),
            Pattern.compile("ERROR: (\\d+):(\\d+):"),
            Pattern.compile("()(?<![\\d(]):(\\d+): error"));

    private AvslSourceLines() {
    }

    /** The marker line that precedes generated code whose first line is {@code location}. */
    static String origin(AvslModule.Location location) {
        return ORIGIN_MARKER + location + "\n";
    }

    /** Ends the code an {@link #origin} marker started, so generated lines after it map to nothing. */
    static String end() {
        return END_MARKER + "\n";
    }

    /** The {@code file:line} of AvelSL the first error in {@code message} points at, or null when it is not AvelSL code. */
    public static String locate(String message, String compiledSource) {
        for (Pattern pattern : ERROR_REFERENCES) {
            Matcher reference = pattern.matcher(message);
            if (reference.find()) {
                int sourceString = reference.group(1).isEmpty() ? ANY_SOURCE_STRING : Integer.parseInt(reference.group(1));
                return locate(compiledSource, sourceString, Integer.parseInt(reference.group(2)));
            }
        }
        return null;
    }

    private static String locate(String compiledSource, int errorSourceString, int errorLine) {
        int sourceString = 0;
        int line = 1;
        String origin = null;
        int originSourceString = 0;
        int originLine = 0;
        for (String text : compiledSource.split("\n", -1)) {
            Matcher directive = LINE_DIRECTIVE.matcher(text);
            if (directive.matches()) {
                line = Integer.parseInt(directive.group(1));
                if (directive.group(2) != null) sourceString = Integer.parseInt(directive.group(2));
                continue;
            }
            if (text.startsWith(END_MARKER)) {
                origin = null;
            } else if (text.startsWith(ORIGIN_MARKER)) {
                origin = text.substring(ORIGIN_MARKER.length()).strip();
                originSourceString = sourceString;
                originLine = line;
            } else if (origin != null && line == errorLine && sourceString == originSourceString && (errorSourceString == ANY_SOURCE_STRING || errorSourceString == sourceString) && line > originLine) {
                int separator = origin.lastIndexOf(':');
                return origin.substring(0, separator) + ":" + (Integer.parseInt(origin.substring(separator + 1)) + line - originLine - 1);
            }
            line++;
        }
        return null;
    }
}
