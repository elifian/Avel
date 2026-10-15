package dev.elifian.chaoslumen.common.pack.properties.macro;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class LumenMacroDefinitions {
    private static final char PARAMETER_LIST_OPEN = '(';
    private static final char PARAMETER_LIST_CLOSE = ')';
    private static final String PARAMETER_SEPARATOR = ",";

    private final Map<String, LumenMacroDefinition> definitionsByName = new HashMap<>();
    private final LumenMacroProblems problems;

    LumenMacroDefinitions(LumenMacroProblems problems) {
        this.problems = problems;
    }

    boolean isDefined(String name) {
        return this.definitionsByName.containsKey(name);
    }

    LumenMacroDefinition find(String name) {
        return this.definitionsByName.get(name);
    }

    void defineObjectLike(String name, String value) {
        store(LumenMacroDefinition.objectLike(name, LumenMacroLexer.tokenize(value)));
    }

    void defineFromDirective(String directiveBody) {
        LumenTextCursor cursor = new LumenTextCursor(directiveBody);
        cursor.skipSpaces();
        if (!cursor.isAtIdentifierStart()) {
            this.problems.report("malformed #define: " + directiveBody.trim());
            return;
        }
        String name = cursor.readIdentifier();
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
        if (this.definitionsByName.isEmpty()) {
            return false;
        }
        int position = from;
        while (position < to) {
            char character = text.charAt(position);
            if (LumenTextLines.isIdentifierStart(character)) {
                int identifierEnd = Math.min(LumenTextLines.skipIdentifier(text, position), to);
                if (isDefined(text.substring(position, identifierEnd))) {
                    return true;
                }
                position = identifierEnd;
            } else if (LumenMacroLexer.isDigit(character)) {
                position = skipNumber(text, position);
            } else {
                position++;
            }
        }
        return false;
    }

    private void store(LumenMacroDefinition definition) {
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
        store(LumenMacroDefinition.functionLike(name, parameters, LumenMacroLexer.tokenize(replacement)));
    }

    private static List<String> parameterNames(String parameterList) {
        List<String> names = new ArrayList<>();
        for (String parameter : parameterList.split(PARAMETER_SEPARATOR)) {
            String name = parameter.trim();
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    private static int skipNumber(String text, int numberStart) {
        return LumenTextLines.skipIdentifier(text, numberStart);
    }
}
