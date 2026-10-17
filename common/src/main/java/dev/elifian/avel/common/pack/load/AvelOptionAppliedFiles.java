package dev.elifian.avel.common.pack.load;

import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.option.AvelOptionScanner;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AvelOptionAppliedFiles {
    private static final String LIBRARY_DIRECTORY = "shaders/avel/";

    private final AvelPackSource source;
    private final Map<String, AvelOption> options;
    private final Map<String, String> optionValues;
    private final Map<String, List<String>> linesByPath = new HashMap<>();
    private final Set<String> missingPaths = new HashSet<>();

    public AvelOptionAppliedFiles(AvelPackSource source, Map<String, AvelOption> options,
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
        String text = path.startsWith(LIBRARY_DIRECTORY) ? AvelShaderResources.loadLibrary(path)
                : this.source.read(path);
        if (text == null) {
            this.missingPaths.add(path);
            return null;
        }
        List<String> lines = applyOptionValues(AvelTextLines.split(text));
        this.linesByPath.put(path, lines);
        return lines;
    }

    private List<String> applyOptionValues(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            lines.set(i, AvelOptionScanner.apply(lines.get(i), this.options, this.optionValues));
        }
        return lines;
    }
}
