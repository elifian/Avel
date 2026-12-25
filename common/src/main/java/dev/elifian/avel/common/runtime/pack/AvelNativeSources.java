package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.manifest.AvelNativeLoading;
import dev.elifian.avel.common.pack.load.manifest.AvelPackManifest;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.runtime.edit.AvelPipelineExport;
import java.io.IOException;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * AvelSL files of a native pack, read while its source is open: the frame checks them again with the host prelude of
 * the running game. Paths are relative to {@code shaders/}, as the shader session imports them.
 *
 * @param root file the manifest names as its source, the module the frame starts from
 * @param edits text of the graph edits the pack ships at its root, or null when it ships none
 */
public record AvelNativeSources(String root, Map<String, String> files, @Nullable String edits) {
    public AvelNativeSources {
        files = Map.copyOf(files);
    }

    public static AvelNativeSources read(AvelPackSource source) throws IOException, AvelPackException {
        String edits = source.exists(AvelPipelineExport.EDITS_FILE) ? source.read(AvelPipelineExport.EDITS_FILE) : null;
        return new AvelNativeSources(AvelPackManifest.root(source), AvelNativeLoading.sources(source), edits);
    }

    public @Nullable String file(String path) {
        return this.files.get(path);
    }
}
