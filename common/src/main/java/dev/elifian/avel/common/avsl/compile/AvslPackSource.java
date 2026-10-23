package dev.elifian.avel.common.avsl.compile;

import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A pack source that also serves the stage files AvelSL generated, under {@code shaders/avsl/}. */
public final class AvslPackSource implements AvelPackSource {
    private static final String SHADERS_FOLDER = "shaders/";

    private final AvelPackSource delegate;
    private final Map<String, String> generated = new TreeMap<>();

    public AvslPackSource(AvelPackSource delegate, Map<String, String> generatedFiles) {
        this.delegate = delegate;
        generatedFiles.forEach((path, text) -> this.generated.put(SHADERS_FOLDER + path, text));
    }

    @Override
    public String name() {
        return this.delegate.name();
    }

    @Override
    public boolean exists(String path) {
        return this.generated.containsKey(path) || this.delegate.exists(path);
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        String text = this.generated.get(path);
        return text != null ? text.getBytes(StandardCharsets.UTF_8) : this.delegate.readBytes(path);
    }

    @Override
    public List<String> list(String directory) {
        List<String> paths = new ArrayList<>(this.delegate.list(directory));
        paths.addAll(AvelPackSource.filesUnder(new ArrayList<>(this.generated.keySet()), directory));
        paths.sort(null);
        return paths;
    }

    @Override
    public void close() {
        this.delegate.close();
    }

    @Override
    public String toString() {
        return this.delegate.toString();
    }
}
