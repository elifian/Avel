package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class LumenPatchedPackSource implements LumenPackSource {
    private final LumenPackSource delegate;
    private final Map<String, List<LumenSourcePatch>> patchesByFile;

    public LumenPatchedPackSource(LumenPackSource delegate, Map<String, List<LumenSourcePatch>> patchesByFile) {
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
        List<LumenSourcePatch> patches = this.patchesByFile.get(path);
        if (bytes == null || patches == null) {
            return bytes;
        }
        String source = new String(bytes, StandardCharsets.UTF_8);
        for (LumenSourcePatch patch : patches) {
            if (!source.contains(patch.find())) {
                ChaosLumen.LOGGER.warn("Shader pack {} compat patch does not match {}: '{}'", name(), path,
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
