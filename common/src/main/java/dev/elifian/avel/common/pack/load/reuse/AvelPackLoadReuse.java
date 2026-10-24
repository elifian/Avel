package dev.elifian.avel.common.pack.load.reuse;

import dev.elifian.avel.common.pack.load.preprocess.AvelTextLines;
import dev.elifian.avel.common.pack.option.AvelOptionScanner;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class AvelPackLoadReuse {
    public static final AvelPackLoadReuse DISABLED = new AvelPackLoadReuse(null, false);

    private static final List<String> MISSING = new ArrayList<>();

    private final Store store;
    private final boolean isRecording;

    public record Stage(Map<String, String> macros, String text, Map<String, List<String>> linesByPath) {
    }

    private static final class Store {
        final Map<String, Stage> stagesByPath = new ConcurrentHashMap<>();
        final Map<List<String>, AvelIdentifierIndex> identifiersByLines = Collections.synchronizedMap(new IdentityHashMap<>());
        final Map<AvelPackSource, Map<String, List<String>>> rawLinesBySource = Collections.synchronizedMap(new IdentityHashMap<>());
        final Map<AvelPackSource, Map<String, AvelOption>> optionsBySource = new IdentityHashMap<>();
    }

    private AvelPackLoadReuse(Store store, boolean isRecording) {
        this.store = store;
        this.isRecording = isRecording;
    }

    public static AvelPackLoadReuse create() {
        return new AvelPackLoadReuse(new Store(), true);
    }

    public AvelPackLoadReuse readOnly() {
        return this.store == null ? this : new AvelPackLoadReuse(this.store, false);
    }

    public boolean isRecording() {
        return this.isRecording;
    }

    public Stage stage(String stagePath) {
        return this.store == null ? null : this.store.stagesByPath.get(stagePath);
    }

    public void record(String stagePath, Stage stage) {
        if (this.isRecording) this.store.stagesByPath.put(stagePath, stage);
    }

    public Map<String, AvelOption> options(AvelPackSource source, List<String> files) throws IOException {
        if (this.store == null) return AvelOptionScanner.scan(source, files);
        synchronized (this.store.optionsBySource) {
            Map<String, AvelOption> options = this.store.optionsBySource.get(source);
            if (options == null) {
                options = AvelOptionScanner.scan(source, files);
                this.store.optionsBySource.put(source, options);
            }
            return options;
        }
    }

    public List<String> rawLines(AvelPackSource source, String path) throws IOException {
        if (this.store == null) return readLines(source, path);
        Map<String, List<String>> linesByPath = this.store.rawLinesBySource.computeIfAbsent(source, key -> new ConcurrentHashMap<>());
        List<String> lines = linesByPath.get(path);
        if (lines == null) {
            List<String> read = readLines(source, path);
            List<String> stored = read == null ? MISSING : read;
            List<String> existing = linesByPath.putIfAbsent(path, stored);
            lines = existing != null ? existing : stored;
        }
        return lines == MISSING ? null : lines;
    }

    AvelIdentifierIndex identifiers(List<String> lines) {
        return this.store.identifiersByLines.computeIfAbsent(lines, AvelIdentifierIndex::of);
    }

    private static List<String> readLines(AvelPackSource source, String path) throws IOException {
        String text = source.read(path);
        return text == null ? null : AvelTextLines.split(text);
    }
}
