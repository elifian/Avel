package dev.elifian.avel.common.pack.load.include;

import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelDirectiveParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AvelStageSourceReader {
    private static final String DEFINED_WITHOUT_VALUE = "";

    private final AvelIncludeResolver resolver;
    private final Map<String, String> environment;
    private final List<String> problems;

    public AvelStageSourceReader(AvelIncludeResolver resolver, Map<String, String> environment,
            List<String> problems) {
        this.resolver = resolver;
        this.environment = environment;
        this.problems = problems;
    }

    public String readCollectingConstants(String path, AvelShaderStage stage, Map<String, String> constants)
            throws IOException {
        return read(path, stage, constants, this.problems);
    }

    public void collectConstants(String path, AvelShaderStage stage, Map<String, String> constants)
            throws IOException {
        read(path, stage, constants, new ArrayList<>());
    }

    private String read(String path, AvelShaderStage stage, Map<String, String> constants, List<String> problems)
            throws IOException {
        Map<String, String> macros = new LinkedHashMap<>(this.environment);
        macros.put(stage.define(), DEFINED_WITHOUT_VALUE);
        String text = this.resolver.resolve(path, macros, problems);
        AvelDirectiveParser.collectConstants(text, constants);
        return text;
    }
}
