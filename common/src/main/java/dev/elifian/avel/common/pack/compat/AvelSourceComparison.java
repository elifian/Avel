package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.util.Map;

final class AvelSourceComparison {
    private static final String LINE_DIRECTIVE = "#line";
    private static final char LINE_END = '\n';

    private AvelSourceComparison() {
    }

    static boolean isSameCode(AvelProgramSource first, AvelProgramSource second) {
        Map<AvelShaderStage, String> firstStages = first.stages();
        Map<AvelShaderStage, String> secondStages = second.stages();
        if (!firstStages.keySet().equals(secondStages.keySet())) {
            return false;
        }
        for (Map.Entry<AvelShaderStage, String> stage : firstStages.entrySet()) {
            if (!isSameIgnoringLineDirectives(stage.getValue(), secondStages.get(stage.getKey()))) {
                return false;
            }
        }
        return true;
    }

    static boolean isSameIgnoringLineDirectives(String first, String second) {
        int firstLine = 0;
        int secondLine = 0;
        while (firstLine < first.length() && secondLine < second.length()) {
            int firstEnd = lineEnd(first, firstLine);
            int secondEnd = lineEnd(second, secondLine);
            boolean areBothLineDirectives = isLineDirective(first, firstLine) && isLineDirective(second, secondLine);
            boolean isSameLine = firstEnd - firstLine == secondEnd - secondLine
                    && first.regionMatches(firstLine, second, secondLine, firstEnd - firstLine);
            if (!areBothLineDirectives && !isSameLine) {
                return false;
            }
            firstLine = firstEnd + 1;
            secondLine = secondEnd + 1;
        }
        return firstLine >= first.length() && secondLine >= second.length();
    }

    private static int lineEnd(String text, int lineStart) {
        int end = text.indexOf(LINE_END, lineStart);
        return end < 0 ? text.length() : end;
    }

    private static boolean isLineDirective(String text, int lineStart) {
        return text.startsWith(LINE_DIRECTIVE, lineStart);
    }
}
