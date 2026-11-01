package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;

public final class AvelPatchedPackSource implements AvelPackSource {
    private final AvelPackSource delegate;
    private final List<AvelSourcePatch> patches;

    public AvelPatchedPackSource(AvelPackSource delegate, List<AvelSourcePatch> patches) {
        this.delegate = delegate;
        this.patches = patches;
    }

    @Override
    public String name() {
        return this.delegate.name();
    }

    @Override
    public boolean exists(String path) {
        return this.delegate.exists(path);
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        byte[] bytes = this.delegate.readBytes(path);
        if (bytes == null) return null;
        String source = null;
        for (AvelSourcePatch patch : this.patches) {
            if (!patch.appliesTo(path)) continue;
            if (source == null) source = new String(bytes, StandardCharsets.UTF_8);
            Matcher match = patch.find().matcher(source);
            if (!match.find()) {
                Avel.LOGGER.warn("Shader pack {} compat patch for {} does not match {}: '{}'", name(), patch.files(), path, patch.find().pattern());
                continue;
            }
            source = match.replaceAll(patch.replacement());
        }
        return source == null ? bytes : source.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public List<String> list(String directory) {
        return this.delegate.list(directory);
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
