package dev.elifian.avel.common.pack.properties.macro;

import java.util.HashMap;
import java.util.Map;

public final class AvelMacroEvaluationCache {
    private final Map<String, Evaluation> evaluations = new HashMap<>();

    Evaluation find(String expression) {
        return this.evaluations.get(expression);
    }

    void store(String expression, boolean result, Map<String, AvelMacroDefinition> reads) {
        this.evaluations.put(expression, new Evaluation(result, reads));
    }

    record Evaluation(boolean result, Map<String, AvelMacroDefinition> reads) {
    }
}
