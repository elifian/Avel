package dev.elifian.avel.common.pack.source;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A native pack may keep {@code avel.json5} at its root instead of in {@code shaders/}; its files are then seen under {@code shaders/}. */
public final class AvelZipPackSource implements AvelPackSource {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final String MANIFEST_FILE = "avel.json5";
    private static final int NOT_FOUND = -1;

    private final String name;
    private final ZipFile zip;
    private final Map<String, ZipEntry> filesByPackPath = new HashMap<>();
    private final List<String> sortedPaths;

    public AvelZipPackSource(Path file) throws IOException {
        this.name = file.getFileName().toString();
        this.zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8);
        String shadersRoot = shortestPrefix(this.zip, AvelZipPackSource::shadersFolderStart);
        if (shadersRoot != null) {
            this.sortedPaths = indexFilesUnder(shadersRoot, "");
        } else {
            String manifestRoot = shortestPrefix(this.zip, AvelZipPackSource::manifestStart);
            this.sortedPaths = indexFilesUnder(manifestRoot == null ? "" : manifestRoot, SHADERS_FOLDER);
        }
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
        return this.filesByPackPath.containsKey(path);
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        ZipEntry entry = this.filesByPackPath.get(path);
        if (entry == null) return null;
        try (InputStream in = this.zip.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    @Override
    public List<String> list(String directory) {
        return AvelPackSource.filesUnder(this.sortedPaths, directory);
    }

    @Override
    public void close() {
        try {
            this.zip.close();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public String toString() {
        return "zip:" + this.name;
    }

    private List<String> indexFilesUnder(String rootPrefix, String pathPrefix) {
        List<String> packPaths = new ArrayList<>();
        for (ZipEntry entry : Collections.list(this.zip.entries())) {
            if (entry.isDirectory() || !entry.getName().startsWith(rootPrefix)) continue;
            String relativePath = entry.getName().substring(rootPrefix.length());
            if (relativePath.isEmpty()) continue;
            String packPath = pathPrefix + relativePath;
            if (this.filesByPackPath.put(packPath, entry) == null) packPaths.add(packPath);
        }
        packPaths.sort(null);
        return List.copyOf(packPaths);
    }

    /** The shortest entry name prefix before the point {@code start} finds, or null when no entry has one. */
    private static String shortestPrefix(ZipFile zip, ToIntFunction<String> start) {
        String shortestPrefix = null;
        for (ZipEntry entry : Collections.list(zip.entries())) {
            int prefixEnd = start.applyAsInt(entry.getName());
            if (prefixEnd == NOT_FOUND) continue;
            if (shortestPrefix == null || prefixEnd < shortestPrefix.length()) {
                shortestPrefix = entry.getName().substring(0, prefixEnd);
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
}
