package dev.elifian.chaoslumen.common.pack.load.include;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

public final class LumenIncludePaths {
    private static final String SHADERS_DIRECTORY = "shaders/";
    private static final String SEPARATOR = "/";
    private static final String CURRENT_DIRECTORY = ".";
    private static final String PARENT_DIRECTORY = "..";
    private static final char QUOTE = '"';
    private static final char ANGLE_BRACKET_OPEN = '<';
    private static final char ANGLE_BRACKET_CLOSE = '>';
    private static final int SHORTEST_DELIMITED_TARGET_LENGTH = 2;

    private LumenIncludePaths() {
    }

    public static Optional<String> parseIncludeTarget(String arguments) {
        if (arguments.length() < SHORTEST_DELIMITED_TARGET_LENGTH) {
            return Optional.empty();
        }
        char openingDelimiter = arguments.charAt(0);
        if (openingDelimiter != QUOTE && openingDelimiter != ANGLE_BRACKET_OPEN) {
            return Optional.empty();
        }
        char closingDelimiter = openingDelimiter == ANGLE_BRACKET_OPEN ? ANGLE_BRACKET_CLOSE : QUOTE;
        int closingIndex = arguments.indexOf(closingDelimiter, 1);
        if (closingIndex < 0) {
            return Optional.empty();
        }
        return Optional.of(arguments.substring(1, closingIndex));
    }

    public static String resolveIncludeTarget(String includingFile, String target) {
        String unnormalizedPath = isAbsolute(target)
                ? SHADERS_DIRECTORY + target.substring(SEPARATOR.length())
                : directoryOf(includingFile) + target;
        return normalize(unnormalizedPath);
    }

    public static String displayName(String path) {
        return path.startsWith(SHADERS_DIRECTORY) ? path.substring(SHADERS_DIRECTORY.length()) : path;
    }

    private static boolean isAbsolute(String target) {
        return target.startsWith(SEPARATOR);
    }

    private static String directoryOf(String file) {
        int lastSeparator = file.lastIndexOf(SEPARATOR);
        return lastSeparator < 0 ? "" : file.substring(0, lastSeparator + SEPARATOR.length());
    }

    private static String normalize(String path) {
        Deque<String> segments = new ArrayDeque<>();
        for (String segment : path.split(SEPARATOR)) {
            if (segment.equals(PARENT_DIRECTORY)) {
                segments.pollLast();
            } else if (!segment.isEmpty() && !segment.equals(CURRENT_DIRECTORY)) {
                segments.addLast(segment);
            }
        }
        return String.join(SEPARATOR, segments);
    }
}
