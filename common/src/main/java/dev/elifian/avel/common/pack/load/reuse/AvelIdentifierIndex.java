package dev.elifian.avel.common.pack.load.reuse;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvelIdentifierIndex {
    private static final String TOKEN_PASTE = "##";

    private final Map<String, Integer> lineCountsByIdentifier;
    private final boolean pastesTokens;

    private AvelIdentifierIndex(Map<String, Integer> lineCountsByIdentifier, boolean pastesTokens) {
        this.lineCountsByIdentifier = lineCountsByIdentifier;
        this.pastesTokens = pastesTokens;
    }

    static AvelIdentifierIndex of(List<String> lines) {
        Map<String, Integer> lineCounts = new HashMap<>();
        Set<String> identifiersInLine = new HashSet<>();
        boolean pastesTokens = false;
        for (String line : lines) {
            pastesTokens |= line.contains(TOKEN_PASTE);
            collectIdentifiers(line, identifiersInLine);
            for (String identifier : identifiersInLine) lineCounts.merge(identifier, 1, Integer::sum);
            identifiersInLine.clear();
        }
        return new AvelIdentifierIndex(lineCounts, pastesTokens);
    }

    int lineCount(String identifier) {
        return this.lineCountsByIdentifier.getOrDefault(identifier, 0);
    }

    boolean pastesTokens() {
        return this.pastesTokens;
    }

    private static void collectIdentifiers(String line, Set<String> identifiers) {
        int position = 0;
        while (position < line.length()) {
            char character = line.charAt(position);
            boolean isIdentifierStart = AvelTextLines.isIdentifierStart(character);
            boolean isNumberStart = character >= '0' && character <= '9';
            if (!isIdentifierStart && !isNumberStart) {
                position++;
                continue;
            }
            int end = AvelTextLines.skipIdentifier(line, position);
            if (isIdentifierStart) identifiers.add(line.substring(position, end));
            position = end;
        }
    }
}
