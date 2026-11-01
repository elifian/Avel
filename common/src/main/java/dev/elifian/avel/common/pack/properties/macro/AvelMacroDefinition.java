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

    boolean isEquivalentTo(AvelMacroDefinition other) {
        if (this.isFunctionLike != other.isFunctionLike || !this.parameters.equals(other.parameters) || this.body.size() != other.body.size()) {
            return false;
        }
        for (int i = 0; i < this.body.size(); i++) {
            Token token = this.body.get(i);
            Token otherToken = other.body.get(i);
            if (token.kind != otherToken.kind || !token.text.equals(otherToken.text)) return false;
        }
        return true;
    }

    int parameterCount() {
        return this.parameters.size();
    }

    int parameterIndexOf(Token bodyToken) {
        if (!bodyToken.isIdentifier()) return NOT_A_PARAMETER;
        return this.parameters.indexOf(bodyToken.text);
    }
}
