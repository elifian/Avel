package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import dev.elifian.avel.common.pack.source.AvelZipPackSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** A shader pack the mod jar carries, listed as its stem plus the mod version, like {@code Avel 0.1.0}. */
public final class AvelBuiltinPack {
    private static final String FOLDER = "/assets/avel/builtin/";
    private static final String PROPERTIES = FOLDER + "pack.properties";
    private static final List<String> STEMS = List.of("Avel", "AvelSL");

    private final String stem;
    private final String name;

    private AvelBuiltinPack(String stem, String version) {
        this.stem = stem;
        this.name = stem + " " + version;
    }

    /** The bundled packs, the default one first. */
    public static List<AvelBuiltinPack> bundled() {
        String version = readVersion();
        if (version == null) return List.of();
        List<AvelBuiltinPack> packs = new ArrayList<>();
        for (String stem : STEMS) {
            if (AvelBuiltinPack.class.getResource(archive(stem)) != null) packs.add(new AvelBuiltinPack(stem, version));
        }
        return List.copyOf(packs);
    }

    public String name() {
        return this.name;
    }

    public boolean isBuiltin(String packName) {
        return this.name.equals(packName);
    }

    public String upgrade(String packName, Path shaderpacksDirectory) {
        boolean isOlderBuiltin = packName != null && packName.startsWith(this.stem + " ") && !packName.equals(this.name) && !Files.exists(shaderpacksDirectory.resolve(packName));
        return isOlderBuiltin ? this.name : packName;
    }

    public AvelPackSource open() throws IOException {
        try (InputStream archive = AvelBuiltinPack.class.getResourceAsStream(archive(this.stem))) {
            if (archive == null) throw new NoSuchFileException(archive(this.stem));
            return AvelZipPackSource.read(this.name, archive);
        }
    }

    public Path settingsFile(Path shaderpacksDirectory) {
        Path file = AvelOptionStore.settingsFile(shaderpacksDirectory, this.stem);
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

    private static String archive(String stem) {
        return FOLDER + stem + ".zip";
    }

    private static String readVersion() {
        Properties properties = new Properties();
        try (InputStream in = AvelBuiltinPack.class.getResourceAsStream(PROPERTIES)) {
            if (in != null) properties.load(in);
        } catch (IOException exception) {
            return null;
        }
        return properties.getProperty("version");
    }
}
