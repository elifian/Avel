package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.Avel;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** A shader pack as compat mappings see it: its file name and file hash. Built-in packs have no file and match by name only. */
public final class AvelPackFile {
    private static final String NO_FILE_HASH = "";
    private static final String HASH_ALGORITHM = "SHA-256";

    private final String name;
    private final Path path;
    private String sha256;

    private AvelPackFile(String name, Path path) {
        this.name = name;
        this.path = path;
    }

    public static AvelPackFile of(Path path) {
        return new AvelPackFile(path.getFileName().toString(), path);
    }

    public static AvelPackFile builtIn(String name) {
        return new AvelPackFile(name, null);
    }

    String name() {
        return this.name;
    }

    synchronized String sha256() {
        if (this.sha256 == null) this.sha256 = this.path == null ? NO_FILE_HASH : hash(this.path);
        return this.sha256;
    }

    private static String hash(Path path) {
        if (!Files.isRegularFile(path)) return NO_FILE_HASH;
        try (DigestInputStream input = new DigestInputStream(Files.newInputStream(path), digest())) {
            input.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(input.getMessageDigest().digest());
        } catch (IOException exception) {
            Avel.LOGGER.warn("Cannot hash shader pack {}", path, exception);
            return NO_FILE_HASH;
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance(HASH_ALGORITHM);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(HASH_ALGORITHM + " is required by the Java platform", exception);
        }
    }
}
