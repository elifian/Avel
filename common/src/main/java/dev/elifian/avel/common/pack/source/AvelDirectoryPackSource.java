package dev.elifian.avel.common.pack.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** A native pack may keep {@code avel.json5} at its root instead of in {@code shaders/}; its files are then seen under {@code shaders/}. */
public final class AvelDirectoryPackSource implements AvelPackSource {
    private static final String SHADERS_FOLDER = "shaders";
    private static final String MANIFEST_FILE = "avel.json5";

    private final String name;
    private final Path root;
    private final String separator;
    private final String pathPrefix;
    private final List<String> sortedPaths;

    public AvelDirectoryPackSource(Path root) throws IOException {
        this.root = root;
        this.separator = root.getFileSystem().getSeparator();
        this.pathPrefix = isRootLayout(root) ? SHADERS_FOLDER + "/" : "";
        Path folderName = root.getFileName();
        this.name = folderName == null ? root.toString() : folderName.toString();
        this.sortedPaths = listFiles();
    }

    public static boolean isPack(Path directory) {
        return Files.isDirectory(directory.resolve(SHADERS_FOLDER)) || isRootLayout(directory);
    }

    private static boolean isRootLayout(Path directory) {
        return !Files.isDirectory(directory.resolve(SHADERS_FOLDER)) && Files.isRegularFile(directory.resolve(MANIFEST_FILE));
    }

    @Override
    public String name() {
        return this.name;
    }

    @Override
    public boolean exists(String path) {
        Path file = toFile(path);
        return file != null && Files.isRegularFile(file);
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        Path file = toFile(path);
        return file != null && Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
    }

    @Override
    public List<String> list(String directory) {
        return AvelPackSource.filesUnder(this.sortedPaths, directory);
    }

    @Override
    public void close() {
    }

    @Override
    public String toString() {
        return "dir:" + this.name;
    }

    private List<String> listFiles() throws IOException {
        try (Stream<Path> files = Files.walk(this.root)) {
            return files.filter(Files::isRegularFile)
                    .map(this::toPackPath)
                    .sorted()
                    .toList();
        }
    }

    private String toPackPath(Path file) {
        return this.pathPrefix + this.root.relativize(file).toString().replace(this.separator, "/");
    }

    private Path toFile(String packPath) {
        if (!packPath.startsWith(this.pathPrefix)) return null;
        return this.root.resolve(packPath.substring(this.pathPrefix.length()).replace("/", this.separator));
    }
}
