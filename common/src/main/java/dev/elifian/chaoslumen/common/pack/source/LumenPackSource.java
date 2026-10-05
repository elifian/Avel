package dev.elifian.chaoslumen.common.pack.source;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public interface LumenPackSource extends AutoCloseable {
    String name();

    boolean exists(String path);

    byte[] readBytes(String path) throws IOException;

    List<String> list(String directory);

    @Override
    void close();

    default String read(String path) throws IOException {
        byte[] bytes = readBytes(path);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    static List<String> filesUnder(List<String> sortedPaths, String directory) {
        String prefix = directoryPrefix(directory);
        List<String> files = new ArrayList<>();
        for (String path : sortedPaths) {
            if (path.startsWith(prefix)) {
                files.add(path);
            }
        }
        return files;
    }

    private static String directoryPrefix(String directory) {
        if (directory.isEmpty() || directory.endsWith("/")) {
            return directory;
        }
        return directory + "/";
    }
}
