package dev.elifian.avel.common.pack.load;

import dev.elifian.avel.common.glsl.resource.AvelShaderResources;
import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.option.AvelOptionScanner;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.ArrayList;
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
    private final AvelPackLoadReuse reuse;
    private final Map<String, List<String>> linesByPath = new HashMap<>();
    private final Set<String> missingPaths = new HashSet<>();

    public AvelOptionAppliedFiles(AvelPackSource source, Map<String, AvelOption> options, Map<String, String> optionValues, AvelPackLoadReuse reuse) {
        this.source = source;
        this.options = options;
        this.optionValues = optionValues;
        this.reuse = reuse;
    }

    public boolean exists(String path) throws IOException {
        return linesOf(path) != null;
    }

    public List<String> linesOf(String path) throws IOException {
        List<String> cachedLines = this.linesByPath.get(path);
        if (cachedLines != null || this.missingPaths.contains(path)) return cachedLines;
        List<String> rawLines = rawLinesOf(path);
        if (rawLines == null) {
            this.missingPaths.add(path);
            return null;
        }
        List<String> lines = applyOptionValues(rawLines);
        this.linesByPath.put(path, lines);
        return lines;
    }

    private List<String> rawLinesOf(String path) throws IOException {
        if (!path.startsWith(LIBRARY_DIRECTORY)) return this.reuse.rawLines(this.source, path);
        String text = AvelShaderResources.loadLibrary(path);
        return text == null ? null : AvelTextLines.split(text);
    }

    private List<String> applyOptionValues(List<String> rawLines) {
        List<String> lines = rawLines;
        for (int i = 0; i < rawLines.size(); i++) {
            String rawLine = rawLines.get(i);
            String line = AvelOptionScanner.apply(rawLine, this.options, this.optionValues);
            if (line == rawLine) continue;
            if (lines == rawLines) lines = new ArrayList<>(rawLines);
            lines.set(i, line);
        }
        return lines;
    }
}
