package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextCursor;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class AvelMacroDefinitions {
    private static final char PARAMETER_LIST_OPEN = '(';
    private static final char PARAMETER_LIST_CLOSE = ')';
    private static final String PARAMETER_SEPARATOR = ",";

    private final Map<String, AvelMacroDefinition> definitionsByName = new HashMap<>();
    private final AvelMacroProblems problems;
    private Map<String, AvelMacroDefinition> recordedReads;

    AvelMacroDefinitions(AvelMacroProblems problems) {
        this.problems = problems;
    }

    void startRecordingReads() {
        this.recordedReads = new HashMap<>();
    }

    Map<String, AvelMacroDefinition> stopRecordingReads() {
        Map<String, AvelMacroDefinition> reads = this.recordedReads;
        this.recordedReads = null;
        return reads;
    }

    boolean matches(Map<String, AvelMacroDefinition> reads) {
        for (Map.Entry<String, AvelMacroDefinition> read : reads.entrySet()) {
            AvelMacroDefinition current = this.definitionsByName.get(read.getKey());
            AvelMacroDefinition recorded = read.getValue();
            if (current == recorded) continue;
            if (current == null || recorded == null || !recorded.isEquivalentTo(current)) return false;
        }
        return true;
    }

    boolean isDefined(String name) {
        return find(name) != null;
    }

    AvelMacroDefinition find(String name) {
        AvelMacroDefinition definition = this.definitionsByName.get(name);
        if (this.recordedReads != null) this.recordedReads.put(name, definition);
        return definition;
    }

    void defineObjectLike(String name, String value) {
        store(AvelMacroDefinition.objectLike(name, AvelMacroLexer.tokenize(value)));
    }

    void defineFromDirective(String directiveBody) {
        AvelTextCursor cursor = new AvelTextCursor(directiveBody);
        cursor.skipSpaces();
        if (!cursor.isAtIdentifierStart()) {
            this.problems.report("malformed #define: " + directiveBody.trim());
            return;
        }
        String name = cursor.readResourceLocation();
        if (cursor.isAt(PARAMETER_LIST_OPEN)) {
            defineFunctionLikeFromDirective(name, directiveBody, cursor.position());
            return;
        }
        defineObjectLike(name, cursor.remaining());
    }

    void undefine(String name) {
        this.definitionsByName.remove(name);
    }

    boolean isAnyUsedIn(String text, int from, int to) {
        if (this.definitionsByName.isEmpty()) return false;
        int position = from;
        while (position < to) {
            char character = text.charAt(position);
            if (AvelTextLines.isIdentifierStart(character)) {
                int identifierEnd = Math.min(AvelTextLines.skipIdentifier(text, position), to);
                if (isDefined(text.substring(position, identifierEnd))) return true;
                position = identifierEnd;
            } else if (AvelMacroLexer.isDigit(character)) {
                position = skipNumber(text, position);
            } else {
                position++;
            }
        }
        return false;
    }

    private void store(AvelMacroDefinition definition) {
        this.definitionsByName.put(definition.name(), definition);
    }

    private void defineFunctionLikeFromDirective(String name, String directiveBody, int parameterListStart) {
        int parameterListEnd = directiveBody.indexOf(PARAMETER_LIST_CLOSE, parameterListStart);
        if (parameterListEnd < 0) {
            this.problems.report("malformed function-like macro: " + directiveBody.trim());
            return;
        }
        List<String> parameters = parameterNames(directiveBody.substring(parameterListStart + 1, parameterListEnd));
        String replacement = directiveBody.substring(parameterListEnd + 1);
        store(AvelMacroDefinition.functionLike(name, parameters, AvelMacroLexer.tokenize(replacement)));
    }

    private static List<String> parameterNames(String parameterList) {
        List<String> names = new ArrayList<>();
        for (String parameter : parameterList.split(PARAMETER_SEPARATOR)) {
            String name = parameter.trim();
            if (!name.isEmpty()) names.add(name);
        }
        return names;
    }

    private static int skipNumber(String text, int numberStart) {
        return AvelTextLines.skipIdentifier(text, numberStart);
    }
}
