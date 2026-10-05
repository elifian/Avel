package dev.elifian.chaoslumen.common.pack.source;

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
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class LumenZipPackSource implements LumenPackSource {
    private static final String SHADERS_FOLDER = "shaders/";
    private static final int NOT_A_SHADERS_ENTRY = -1;

    private final String name;
    private final ZipFile zip;
    private final Map<String, ZipEntry> filesByPackPath = new HashMap<>();
    private final List<String> sortedPaths;

    public LumenZipPackSource(Path file) throws IOException {
        this.name = file.getFileName().toString();
        this.zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8);
        this.sortedPaths = indexFilesUnder(packRootPrefix(this.zip));
    }

    public static boolean isPack(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8)) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (shadersFolderStart(entry.getName()) != NOT_A_SHADERS_ENTRY) {
                    return true;
                }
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
        if (entry == null) {
            return null;
        }
        try (InputStream in = this.zip.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    @Override
    public List<String> list(String directory) {
        return LumenPackSource.filesUnder(this.sortedPaths, directory);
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

    private List<String> indexFilesUnder(String rootPrefix) {
        List<String> packPaths = new ArrayList<>();
        for (ZipEntry entry : Collections.list(this.zip.entries())) {
            if (entry.isDirectory() || !entry.getName().startsWith(rootPrefix)) {
                continue;
            }
            String packPath = entry.getName().substring(rootPrefix.length());
            if (!packPath.isEmpty() && this.filesByPackPath.put(packPath, entry) == null) {
                packPaths.add(packPath);
            }
        }
        packPaths.sort(null);
        return List.copyOf(packPaths);
    }

    private static String packRootPrefix(ZipFile zip) {
        String shortestPrefix = null;
        for (ZipEntry entry : Collections.list(zip.entries())) {
            int shadersStart = shadersFolderStart(entry.getName());
            if (shadersStart == NOT_A_SHADERS_ENTRY) {
                continue;
            }
            if (shortestPrefix == null || shadersStart < shortestPrefix.length()) {
                shortestPrefix = entry.getName().substring(0, shadersStart);
            }
        }
        return shortestPrefix == null ? "" : shortestPrefix;
    }

    private static int shadersFolderStart(String entryName) {
        int start = entryName.indexOf(SHADERS_FOLDER);
        boolean startsAtFolderBoundary = start == 0 || start > 0 && entryName.charAt(start - 1) == '/';
        return startsAtFolderBoundary ? start : NOT_A_SHADERS_ENTRY;
    }
}
