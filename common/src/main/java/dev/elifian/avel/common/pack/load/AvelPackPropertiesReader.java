package dev.elifian.avel.common.pack.load;

import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPropertiesParser;
import dev.elifian.avel.common.pack.properties.AvelPropertiesPreprocessor;
import dev.elifian.avel.common.pack.properties.macro.AvelMacroTable;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AvelPackPropertiesReader {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String SHADERS_PROPERTIES = "shaders.properties";
    private static final String DIMENSION_PROPERTIES = "dimension.properties";
    private static final String TRUE_VALUE = "1";
    private static final String FALSE_VALUE = "0";

    private final AvelPackSource source;
    private final List<String> problems;
    private final String shadersPropertiesText;
    private final Map<String, String> originalEntries;
    private final Map<String, Map<String, String>> profiles;

    private AvelPackPropertiesReader(AvelPackSource source, List<String> problems, String shadersPropertiesText) {
        this.source = source;
        this.problems = problems;
        this.shadersPropertiesText = shadersPropertiesText;
        this.originalEntries = shadersPropertiesText == null ? Map.of()
                : AvelPropertiesParser.readEntries(shadersPropertiesText);
        this.profiles = AvelPropertiesParser.flattenProfiles(this.originalEntries);
    }

    static AvelPackPropertiesReader open(AvelPackSource source, List<String> problems) throws IOException {
        return new AvelPackPropertiesReader(source, problems, source.read(SHADERS_FOLDER + SHADERS_PROPERTIES));
    }

    Map<String, Map<String, String>> profiles() {
        return this.profiles;
    }

    AvelPackProperties read(Map<String, String> propertyMacros, Set<String> disabledPrograms) throws IOException {
        Map<String, String> preprocessedEntries = preprocessedEntries(this.shadersPropertiesText, SHADERS_PROPERTIES,
                propertyMacros);
        String dimensionPropertiesText = this.source.read(SHADERS_FOLDER + DIMENSION_PROPERTIES);
        Map<String, String> dimensionEntries = preprocessedEntries(dimensionPropertiesText, DIMENSION_PROPERTIES,
                propertyMacros);
        AvelMacroTable toggleExpressions = programToggleExpressions(propertyMacros);
        return AvelPropertiesParser.buildProperties(this.originalEntries, toggleConditions(propertyMacros),
                preprocessedEntries, dimensionEntries, this.profiles, toggleExpressions::evaluate, disabledPrograms);
    }

    private Map<String, String> toggleConditions(Map<String, String> macros) {
        if (this.shadersPropertiesText == null) {
            return Map.of();
        }
        String activeBranches = AvelPropertiesPreprocessor.selectBranches(this.shadersPropertiesText, macros,
                SHADERS_PROPERTIES, new ArrayList<>());
        return AvelPropertiesParser.readEntries(activeBranches);
    }

    private Map<String, String> preprocessedEntries(String text, String fileName, Map<String, String> macros) {
        if (text == null) {
            return Map.of();
        }
        return AvelPropertiesParser.readEntries(AvelPropertiesPreprocessor.preprocess(text, macros, fileName,
                this.problems));
    }

    private AvelMacroTable programToggleExpressions(Map<String, String> propertyMacros) {
        AvelMacroTable expressions = new AvelMacroTable(this.problems);
        for (Map.Entry<String, String> macro : propertyMacros.entrySet()) {
            String value = macro.getValue();
            expressions.define(macro.getKey(), value == null || value.isBlank() ? TRUE_VALUE : value);
        }
        expressions.location(SHADERS_PROPERTIES);
        expressions.define("true", TRUE_VALUE);
        expressions.define("false", FALSE_VALUE);
        return expressions;
    }
}
