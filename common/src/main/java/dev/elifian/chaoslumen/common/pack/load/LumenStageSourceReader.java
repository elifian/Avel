package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.LumenDirectiveParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class LumenStageSourceReader {
    private static final String DEFINED_WITHOUT_VALUE = "";

    private final LumenIncludeResolver resolver;
    private final Map<String, String> environment;
    private final List<String> problems;

    LumenStageSourceReader(LumenIncludeResolver resolver, Map<String, String> environment, List<String> problems) {
        this.resolver = resolver;
        this.environment = environment;
        this.problems = problems;
    }

    String readCollectingConstants(String path, LumenShaderStage stage, Map<String, String> constants)
            throws IOException {
        return read(path, stage, constants, this.problems);
    }

    void collectConstants(String path, LumenShaderStage stage, Map<String, String> constants) throws IOException {
        read(path, stage, constants, new ArrayList<>());
    }

    private String read(String path, LumenShaderStage stage, Map<String, String> constants, List<String> problems)
            throws IOException {
        Map<String, String> macros = new LinkedHashMap<>(this.environment);
        macros.put(stage.define(), DEFINED_WITHOUT_VALUE);
        String text = this.resolver.resolve(path, macros, problems);
        LumenDirectiveParser.collectConstants(text, constants);
        return text;
    }
}
