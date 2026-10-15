package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;

public record LumenAlphaTest(Function function, float reference) {
    public static final LumenAlphaTest OFF = new LumenAlphaTest(Function.ALWAYS, 0.0f);
    public static final LumenAlphaTest NON_ZERO = new LumenAlphaTest(Function.GREATER, 0.0001f);
    public static final LumenAlphaTest CUTOUT = new LumenAlphaTest(Function.GREATER, 0.1f);
    public static final LumenAlphaTest VERTEX_ALPHA = new LumenAlphaTest(Function.VERTEX_ALPHA, 0.1f);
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

    public static LumenAlphaTest parse(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (isDisablingValue(text)) {
            return OFF;
        }
        String[] words = text.split(WORD_SEPARATOR);
        if (words.length != DIRECTIVE_WORDS) {
            return null;
        }
        Function function = LumenLiterals.parseGlConstant(Function.class, words[FUNCTION_WORD]);
        if (function == null || !isGlComparison(function)) {
            return null;
        }
        return parseWithReference(function, words[REFERENCE_WORD]);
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

    private static LumenAlphaTest parseWithReference(Function function, String reference) {
        try {
            return new LumenAlphaTest(function, Float.parseFloat(reference));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
