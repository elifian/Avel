package dev.elifian.avel.common.baseline;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

final class AvelBaselineFiles {
    static final String INDEX = "index.txt";
    static final String SOURCE = "source.txt";
    static final String GLSL_FOLDER = "glsl";
    static final String GLSL_EXTENSION = ".glsl";
    /** Reference frame facts the graph parity test recorded; not produced by the GLSL capture. */
    static final String FRAME_FOLDER = "frame";

    private static final int GLSL_HASH_LENGTH = 24;

    private AvelBaselineFiles() {
    }

    static String textHash(String text) {
        return HexFormat.of().formatHex(digest().digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, GLSL_HASH_LENGTH);
    }

    static String fileHash(Path file) throws IOException {
        MessageDigest digest = digest();
        try (InputStream input = new DigestInputStream(Files.newInputStream(file), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** Index lines "sha256  relative/path" of every baseline file except the index itself, sorted by path. */
    static String index(Path root) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = new ArrayList<>(walk.filter(Files::isRegularFile).filter(file -> !root.relativize(file).toString().equals(INDEX)).toList());
        }
        files.sort(null);
        StringBuilder index = new StringBuilder();
        for (Path file : files) index.append(fileHash(file)).append("  ").append(root.relativize(file).toString().replace('\\', '/')).append('\n');
        return index.toString();
    }

    static void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
