package dev.elifian.avel.common.runtime.pack;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public final class AvelPackWatcher {
    private static final long POLL_MILLIS = 500L;
    private static final long MISSING = 0L;

    private ScheduledExecutorService poller;
    private volatile boolean isEnabled;
    private volatile Path pack;
    private volatile Path optionsFile;
    private volatile boolean hasChanged;
    private long baseline;
    private long lastSeen;

    public void setEnabled(boolean enabled) {
        if (enabled == this.isEnabled) return;
        this.isEnabled = enabled;
        this.hasChanged = false;
        if (!enabled) return;
        if (this.poller == null) {
            this.poller = Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "Avel pack watcher");
                thread.setDaemon(true);
                return thread;
            });
            this.poller.scheduleWithFixedDelay(this::poll, POLL_MILLIS, POLL_MILLIS, TimeUnit.MILLISECONDS);
        }
        this.poller.execute(this::takeBaseline);
    }

    void watch(Path pack, Path optionsFile) {
        this.pack = pack;
        this.optionsFile = optionsFile;
        this.hasChanged = false;
        if (this.poller != null) this.poller.execute(this::takeBaseline);
    }

    public boolean consumeChange() {
        boolean changed = this.hasChanged;
        this.hasChanged = false;
        return changed;
    }

    private void takeBaseline() {
        this.baseline = fingerprint();
        this.lastSeen = this.baseline;
    }

    private void poll() {
        if (!this.isEnabled || this.pack == null) return;
        long current = fingerprint();
        if (current != this.baseline && current == this.lastSeen) {
            this.baseline = current;
            this.hasChanged = true;
        }
        this.lastSeen = current;
    }

    static long packFingerprint(Path pack) {
        return pack == null ? MISSING : fingerprintOf(pack, MISSING);
    }

    private long fingerprint() {
        Path watchedPack = this.pack;
        if (watchedPack == null) return MISSING;
        return fingerprintOf(watchedPack, fileStamp(this.optionsFile));
    }

    private static long fingerprintOf(Path pack, long seed) {
        long fingerprint = seed;
        try (Stream<Path> files = Files.walk(pack)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                fingerprint = fingerprint * 31L + file.hashCode() * 17L + fileStamp(file);
            }
        } catch (IOException | UncheckedIOException exception) {
            return fingerprint;
        }
        return fingerprint;
    }

    private static long fileStamp(Path file) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return attributes.isDirectory() ? 1L : attributes.lastModifiedTime().toMillis() * 31L + attributes.size();
        } catch (IOException exception) {
            return MISSING;
        }
    }
}
