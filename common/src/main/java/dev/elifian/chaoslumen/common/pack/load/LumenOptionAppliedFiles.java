package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.glsl.resource.LumenShaderResources;
import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextLines;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionScanner;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LumenOptionAppliedFiles {
    private static final String LIBRARY_DIRECTORY = "shaders/lumen/";

    private final LumenPackSource source;
    private final Map<String, LumenOption> options;
    private final Map<String, String> optionValues;
    private final Map<String, List<String>> linesByPath = new HashMap<>();
    private final Set<String> missingPaths = new HashSet<>();

    public LumenOptionAppliedFiles(LumenPackSource source, Map<String, LumenOption> options,
            Map<String, String> optionValues) {
        this.source = source;
        this.options = options;
        this.optionValues = optionValues;
    }

    public boolean exists(String path) throws IOException {
        return linesOf(path) != null;
    }

    public List<String> linesOf(String path) throws IOException {
        List<String> cachedLines = this.linesByPath.get(path);
        if (cachedLines != null || this.missingPaths.contains(path)) {
            return cachedLines;
        }
        String text = path.startsWith(LIBRARY_DIRECTORY) ? LumenShaderResources.loadLibrary(path)
                : this.source.read(path);
        if (text == null) {
            this.missingPaths.add(path);
            return null;
        }
        List<String> lines = applyOptionValues(LumenTextLines.split(text));
        this.linesByPath.put(path, lines);
        return lines;
    }

    private List<String> applyOptionValues(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            lines.set(i, LumenOptionScanner.apply(lines.get(i), this.options, this.optionValues));
        }
        return lines;
    }
}
