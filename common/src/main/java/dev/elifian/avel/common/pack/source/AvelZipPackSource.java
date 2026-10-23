package dev.elifian.avel.common.pack.source;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** A native pack may keep {@code avel.json5} at its root instead of in {@code shaders/}; its files are then seen under {@code shaders/}. */
public final class AvelZipPackSource implements AvelPackSource {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String MANIFEST_FILE = "avel.json5";
    private static final int NOT_FOUND = -1;

    private final String name;
    private final Entries entries;
    private final Map<String, String> entryNamesByPackPath = new HashMap<>();
    private final List<String> sortedPaths;

    public AvelZipPackSource(Path file) throws IOException {
        this(file.getFileName().toString(), new FileEntries(new ZipFile(file.toFile(), StandardCharsets.UTF_8)));
    }

    private AvelZipPackSource(String name, Entries entries) {
        this.name = name;
        this.entries = entries;
        List<String> names = entries.names();
        String shadersRoot = shortestPrefix(names, AvelZipPackSource::shadersFolderStart);
        if (shadersRoot != null) {
            this.sortedPaths = indexFilesUnder(names, shadersRoot, "");
        } else {
            String manifestRoot = shortestPrefix(names, AvelZipPackSource::manifestStart);
            this.sortedPaths = indexFilesUnder(names, manifestRoot == null ? "" : manifestRoot, SHADERS_FOLDER);
        }
    }

    /** Reads the whole archive into memory, for packs that are not files, like the ones inside the mod jar. */
    public static AvelZipPackSource read(String name, InputStream archive) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(archive, StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory()) files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return new AvelZipPackSource(name, new MemoryEntries(files));
    }

    public static boolean isPack(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8)) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (shadersFolderStart(entry.getName()) != NOT_FOUND || manifestStart(entry.getName()) != NOT_FOUND) return true;
            }
            return false;
        } catch (IOException exception) {
            return false;
        }
    }

    @Override
    public String name() {
        return this.name;
    }

    @Override
    public boolean exists(String path) {
        return this.entryNamesByPackPath.containsKey(path);
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        String entryName = this.entryNamesByPackPath.get(path);
        return entryName == null ? null : this.entries.read(entryName);
    }

    @Override
    public List<String> list(String directory) {
        return AvelPackSource.filesUnder(this.sortedPaths, directory);
    }

    @Override
    public void close() {
        try {
            this.entries.close();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public String toString() {
        return "zip:" + this.name;
    }

    private List<String> indexFilesUnder(List<String> entryNames, String rootPrefix, String pathPrefix) {
        List<String> packPaths = new ArrayList<>();
        for (String entryName : entryNames) {
            if (!entryName.startsWith(rootPrefix)) continue;
            String relativePath = entryName.substring(rootPrefix.length());
            if (relativePath.isEmpty()) continue;
            String packPath = pathPrefix + relativePath;
            if (this.entryNamesByPackPath.put(packPath, entryName) == null) packPaths.add(packPath);
        }
        packPaths.sort(null);
        return List.copyOf(packPaths);
    }

    /** The shortest entry name prefix before the point {@code start} finds, or null when no entry has one. */
    private static String shortestPrefix(List<String> entryNames, ToIntFunction<String> start) {
        String shortestPrefix = null;
        for (String entryName : entryNames) {
            int prefixEnd = start.applyAsInt(entryName);
            if (prefixEnd == NOT_FOUND) continue;
            if (shortestPrefix == null || prefixEnd < shortestPrefix.length()) {
                shortestPrefix = entryName.substring(0, prefixEnd);
            }
        }
        return shortestPrefix;
    }

    private static int shadersFolderStart(String entryName) {
        int start = entryName.indexOf(SHADERS_FOLDER);
        return isFolderBoundary(entryName, start) ? start : NOT_FOUND;
    }

    private static int manifestStart(String entryName) {
        int start = entryName.length() - MANIFEST_FILE.length();
        return entryName.endsWith(MANIFEST_FILE) && isFolderBoundary(entryName, start) ? start : NOT_FOUND;
    }

    private static boolean isFolderBoundary(String entryName, int start) {
        return start == 0 || start > 0 && entryName.charAt(start - 1) == '/';
    }

    /** File entry names, directories left out. */
    private interface Entries extends AutoCloseable {
        List<String> names();

        byte[] read(String entryName) throws IOException;

        @Override
        void close() throws IOException;
    }

    private record FileEntries(ZipFile zip) implements Entries {
        @Override
        public List<String> names() {
            List<String> names = new ArrayList<>();
            for (ZipEntry entry : Collections.list(this.zip.entries())) {
                if (!entry.isDirectory()) names.add(entry.getName());
            }
            return names;
        }

        @Override
        public byte[] read(String entryName) throws IOException {
            try (InputStream in = this.zip.getInputStream(this.zip.getEntry(entryName))) {
                return in.readAllBytes();
            }
        }

        @Override
        public void close() throws IOException {
            this.zip.close();
        }
    }

    private record MemoryEntries(Map<String, byte[]> files) implements Entries {
        @Override
        public List<String> names() {
            return new ArrayList<>(this.files.keySet());
        }

        @Override
        public byte[] read(String entryName) {
            byte[] bytes = this.files.get(entryName);
            return bytes == null ? null : bytes.clone();
        }

        @Override
        public void close() {
        }
    }
}
