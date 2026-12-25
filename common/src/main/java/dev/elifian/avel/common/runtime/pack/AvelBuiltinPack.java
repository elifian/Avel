package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.pack.source.AvelZipPackSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Properties;

public final class AvelBuiltinPack {
    private static final String FOLDER = "/assets/avel/builtin/";
    private static final String PROPERTIES = FOLDER + "pack.properties";
    private static final String STEM = "Avel";
    private static final String ARCHIVE = FOLDER + STEM + ".zip";

    private final String name = STEM + " " + readVersion();

    public String name() {
        return this.name;
    }

    public boolean isBuiltin(String packName) {
        return this.name.equals(packName);
    }

    public String upgrade(String packName, Path shaderpacksDirectory) {
        boolean isOlderBuiltin = packName != null && packName.startsWith(STEM + " ") && !packName.equals(this.name) && !Files.exists(shaderpacksDirectory.resolve(packName));
        return isOlderBuiltin ? this.name : packName;
    }

    public AvelPackSource open() throws IOException {
        try (InputStream archive = AvelBuiltinPack.class.getResourceAsStream(ARCHIVE)) {
            if (archive == null) throw new NoSuchFileException(ARCHIVE);
            return AvelZipPackSource.read(this.name, archive);
        }
    }

    public Path settingsFile(Path shaderpacksDirectory) {
        Path file = AvelOptionStore.settingsFile(shaderpacksDirectory, STEM);
        Path versioned = AvelOptionStore.settingsFile(shaderpacksDirectory, this.name);
        if (!Files.exists(file) && Files.isRegularFile(versioned)) {
            try {
                Files.move(versioned, file);
            } catch (IOException exception) {
                Avel.LOGGER.warn("Cannot rename {} to {}: {}", versioned, file, exception.getMessage());
                return versioned;
            }
        }
        return file;
    }

    private static String readVersion() {
        Properties properties = new Properties();
        try (InputStream in = AvelBuiltinPack.class.getResourceAsStream(PROPERTIES)) {
            properties.load(in);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot read " + PROPERTIES, exception);
        }
        return properties.getProperty("version");
    }
}
