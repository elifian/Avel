package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping;
import dev.elifian.avel.common.pack.load.preprocess.AvelEnvironmentMacros;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

/**
 * Loaded packs keyed by every input of a load, so a reload with nothing changed skips the loader: an edited pack file
 * changes the fingerprint, a stored option the settings. Compat data from resources is the one input outside the key;
 * the lifecycle clears the cache when resources reload.
 */
final class AvelLoadedPackCache {
    private static final int CAPACITY = 3;

    private final Map<Key, AvelLoadedPack> entries = new LinkedHashMap<>();

    private record Key(String name, long packFingerprint, AvelOptionStore.SavedSettings settings, Map<String, String> environment, Set<AvelPackFeature> features, List<AvelPackCompatMapping> mappings, boolean isUpscaling) {
    }

    AvelLoadedPack load(Path settingsFile, Callable<AvelPackSource> openPack, Path packPath, String name, Map<String, String> macros, Set<AvelPackFeature> supportedFeatures, List<AvelPackCompatMapping> mappings, boolean isUpscaling) {
        AvelOptionStore.SavedSettings stored;
        try {
            stored = AvelOptionStore.read(settingsFile);
        } catch (IOException exception) {
            return AvelLoadedPack.failed(name, exception);
        }
        Map<String, String> environment = AvelEnvironmentMacros.standardWithOverrides(macros, supportedFeatures);
        Key key = new Key(name, AvelPackWatcher.packFingerprint(packPath), stored, environment, supportedFeatures, mappings, isUpscaling);
        AvelLoadedPack cached = find(key);
        if (cached != null) {
            Avel.LOGGER.info("Reusing loaded shader pack {}", name);
            return cached;
        }
        AvelLoadedPack loaded = AvelLoadedPack.load(stored, openPack, packPath, name, macros, supportedFeatures, mappings, isUpscaling);
        if (loaded.pack() != null) store(key, loaded);
        return loaded;
    }

    synchronized void clear() {
        this.entries.clear();
    }

    private synchronized AvelLoadedPack find(Key key) {
        AvelLoadedPack loaded = this.entries.remove(key);
        if (loaded != null) this.entries.put(key, loaded);
        return loaded;
    }

    private synchronized void store(Key key, AvelLoadedPack loaded) {
        this.entries.keySet().removeIf(other -> other.name().equals(key.name()));
        this.entries.put(key, loaded);
        Iterator<Key> eldest = this.entries.keySet().iterator();
        while (this.entries.size() > CAPACITY) {
            eldest.next();
            eldest.remove();
        }
    }
}
