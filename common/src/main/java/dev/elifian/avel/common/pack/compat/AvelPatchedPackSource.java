package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class AvelPatchedPackSource implements AvelPackSource {
    private final AvelPackSource delegate;
    private final Map<String, List<AvelSourcePatch>> patchesByFile;

    public AvelPatchedPackSource(AvelPackSource delegate, Map<String, List<AvelSourcePatch>> patchesByFile) {
        this.delegate = delegate;
        this.patchesByFile = patchesByFile;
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
        List<AvelSourcePatch> patches = this.patchesByFile.get(path);
        if (bytes == null || patches == null) {
            return bytes;
        }
        String source = new String(bytes, StandardCharsets.UTF_8);
        for (AvelSourcePatch patch : patches) {
            if (!source.contains(patch.find())) {
                Avel.LOGGER.warn("Shader pack {} compat patch does not match {}: '{}'", name(), path,
                        patch.find());
                continue;
            }
            source = source.replace(patch.find(), patch.replace());
        }
        return source.getBytes(StandardCharsets.UTF_8);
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
