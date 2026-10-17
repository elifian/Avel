package dev.elifian.avel.common.pack.properties.macro;

import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable.Token;
import java.util.List;

record AvelMacroDefinition(String name, boolean isFunctionLike, List<String> parameters, List<Token> body) {
    static final int NOT_A_PARAMETER = -1;

    static AvelMacroDefinition objectLike(String name, List<Token> body) {
        return new AvelMacroDefinition(name, false, List.of(), body);
    }

    static AvelMacroDefinition functionLike(String name, List<String> parameters, List<Token> body) {
        return new AvelMacroDefinition(name, true, parameters, body);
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
