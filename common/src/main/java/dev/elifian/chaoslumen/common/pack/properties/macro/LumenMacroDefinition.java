package dev.elifian.chaoslumen.common.pack.properties.macro;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenMacroTable.Token;
import java.util.List;

record LumenMacroDefinition(String name, boolean isFunctionLike, List<String> parameters, List<Token> body) {
    static final int NOT_A_PARAMETER = -1;

    static LumenMacroDefinition objectLike(String name, List<Token> body) {
        return new LumenMacroDefinition(name, false, List.of(), body);
    }

    static LumenMacroDefinition functionLike(String name, List<String> parameters, List<Token> body) {
        return new LumenMacroDefinition(name, true, parameters, body);
    }

    int parameterCount() {
        return this.parameters.size();
    }

    int parameterIndexOf(Token bodyToken) {
        if (!bodyToken.isIdentifier()) {
            return NOT_A_PARAMETER;
        }
        return this.parameters.indexOf(bodyToken.text);
    }
}
