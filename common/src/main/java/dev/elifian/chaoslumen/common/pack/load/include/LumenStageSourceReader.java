package dev.elifian.chaoslumen.common.pack.load.include;

import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenDirectiveParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LumenStageSourceReader {
    private static final String DEFINED_WITHOUT_VALUE = "";

    private final LumenIncludeResolver resolver;
    private final Map<String, String> environment;
    private final List<String> problems;

    public LumenStageSourceReader(LumenIncludeResolver resolver, Map<String, String> environment,
            List<String> problems) {
        this.resolver = resolver;
        this.environment = environment;
        this.problems = problems;
    }

    public String readCollectingConstants(String path, LumenShaderStage stage, Map<String, String> constants)
            throws IOException {
        return read(path, stage, constants, this.problems);
    }

    public void collectConstants(String path, LumenShaderStage stage, Map<String, String> constants)
            throws IOException {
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
