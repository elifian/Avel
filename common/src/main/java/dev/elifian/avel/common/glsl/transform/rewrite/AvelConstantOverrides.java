package dev.elifian.avel.common.glsl.transform.rewrite;

import dev.elifian.avel.common.glsl.transform.AvelStageContext;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.Declarator;
import dev.elifian.avel.common.glsl.transform.parse.AvelGlslDeclarations.ParsedStatement;
import dev.elifian.avel.common.glsl.transform.parse.AvelTokenEdits;
import java.util.Map;

final class AvelConstantOverrides {
    private static final String CONST_QUALIFIER = "const";
    private static final int NO_INITIALIZER = -1;
    private static final char DECIMAL_POINT = '.';
    private static final String FLOAT_FRACTION = ".0";
    private static final String UNSIGNED_SUFFIX = "u";

    private AvelConstantOverrides() {
    }

    static void apply(AvelStageContext stage, ParsedStatement parsed) {
        Map<String, String> overrides = stage.program().constantOverrides();
        if (overrides.isEmpty() || !parsed.hasQualifier(CONST_QUALIFIER)) {
            return;
        }
        for (Declarator declarator : parsed.declarators()) {
            String value = overrides.get(declarator.name());
            if (value != null && declarator.arraySuffix().isEmpty()) {
                replaceInitializer(stage, parsed.type(), declarator, value);
            }
        }
    }

    private static void replaceInitializer(AvelStageContext stage, String type, Declarator declarator,
            String value) {
        AvelTokenEdits edits = stage.edits();
        int equalsSign = initializerStart(edits, declarator);
        if (equalsSign == NO_INITIALIZER) {
            return;
        }
        String literal = typedLiteral(type, value);
        edits.replaceKeepingLineCount(edits.nextSignificant(equalsSign + 1), declarator.to(), literal);
        stage.warn("const " + type + " " + declarator.name() + " set to " + literal + " to match the runtime value");
    }

    private static int initializerStart(AvelTokenEdits edits, Declarator declarator) {
        for (int i = declarator.nameIndex() + 1; i <= declarator.to(); i++) {
            if (edits.token(i).isPunctuation("=")) {
                return i;
            }
        }
        return NO_INITIALIZER;
    }

    private static String typedLiteral(String type, String value) {
        return switch (type) {
            case "float", "double" -> value.indexOf(DECIMAL_POINT) < 0 ? value + FLOAT_FRACTION : value;
            case "uint" -> value + UNSIGNED_SUFFIX;
            default -> value;
        };
    }
}
