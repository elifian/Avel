package dev.elifian.avel.common.glsl.directive;

import dev.elifian.avel.common.glsl.text.AvelLiterals;
import java.util.Map;
import java.util.function.Consumer;

public record AvelAlphaTest(Function function, float reference) {
    public static final AvelAlphaTest OFF = new AvelAlphaTest(Function.ALWAYS, 0.0f);
    public static final AvelAlphaTest NON_ZERO = new AvelAlphaTest(Function.GREATER, 0.0001f);
    public static final AvelAlphaTest CUTOUT = new AvelAlphaTest(Function.GREATER, 0.1f);
    public static final AvelAlphaTest VERTEX_ALPHA = new AvelAlphaTest(Function.VERTEX_ALPHA, 0.1f);
    private static final String WORD_SEPARATOR = "\\s+";
    private static final int FUNCTION_WORD = 0;
    private static final int REFERENCE_WORD = 1;
    private static final int DIRECTIVE_WORDS = 2;

    public enum Function {
        ALWAYS(null),
        NEVER(null),
        LESS("<"),
        EQUAL("=="),
        LEQUAL("<="),
        GREATER(">"),
        NOTEQUAL("!="),
        GEQUAL(">="),
        VERTEX_ALPHA(">");

        private final String operator;

        Function(String operator) {
            this.operator = operator;
        }

        public String operator() {
            return this.operator;
        }
    }

    public static AvelAlphaTest parse(String value) {
        if (value == null) return null;
        String text = value.trim();
        if (isDisablingValue(text)) return OFF;
        String[] words = text.split(WORD_SEPARATOR);
        if (words.length != DIRECTIVE_WORDS) return null;
        Function function = AvelLiterals.parseGlConstant(Function.class, words[FUNCTION_WORD]);
        if (function == null || !isGlComparison(function)) return null;
        return parseWithReference(function, words[REFERENCE_WORD]);
    }

    /**
     * The {@code alphaTest.<program>} directive among a pack's render target properties, which replaces the alpha test of
     * every draw the program shades.
     *
     * @return null without the directive or for one that does not parse, which is reported
     */
    public static AvelAlphaTest directive(Map<String, String> renderTargets, String stem, Consumer<String> problemReporter) {
        String directive = renderTargets.get("alphaTest." + stem);
        if (directive == null) return null;
        AvelAlphaTest test = parse(directive);
        if (test == null) problemReporter.accept("Invalid alphaTest." + stem + " directive: " + directive);
        return test;
    }

    public boolean canDiscard() {
        return this.function != Function.ALWAYS;
    }

    private static boolean isDisablingValue(String text) {
        return text.equalsIgnoreCase("off") || text.equalsIgnoreCase("false");
    }

    private static boolean isGlComparison(Function function) {
        return function != Function.VERTEX_ALPHA;
    }

    private static AvelAlphaTest parseWithReference(Function function, String reference) {
        try {
            return new AvelAlphaTest(function, Float.parseFloat(reference));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
