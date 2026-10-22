package dev.elifian.avel.common.pack.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

public final class AvelDirectoryPackSource implements AvelPackSource {
    private final String name;
    private final Path root;
    private final String separator;
    private final List<String> sortedPaths;

    public AvelDirectoryPackSource(Path root) throws IOException {
        this.root = root;
        this.separator = root.getFileSystem().getSeparator();
        Path folderName = root.getFileName();
        this.name = folderName == null ? root.toString() : folderName.toString();
        this.sortedPaths = listFiles();
    }

    public static boolean isPack(Path directory) {
        return Files.isDirectory(directory.resolve("shaders"));
    }

    @Override
    public String name() {
        return this.name;
    }

    @Override
    public boolean exists(String path) {
        return Files.isRegularFile(toFile(path));
    }

    @Override
    public byte[] readBytes(String path) throws IOException {
        Path file = toFile(path);
        return Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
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
        return this.root.relativize(file).toString().replace(this.separator, "/");
    }

    private Path toFile(String packPath) {
        return this.root.resolve(packPath.replace("/", this.separator));
    }
}
