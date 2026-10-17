package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class AvelBuiltinPack {
    private static final String ARCHIVE = "/assets/avel/builtin/Avel.zip";
    private static final String PROPERTIES = "/assets/avel/builtin/pack.properties";
    private static final String NAME_PREFIX = "Avel ";
    private static final String SETTINGS_NAME = "Avel";

    private final String name = readName();
    private boolean isExtracted;

    public String name() {
        return this.name;
    }

    public boolean isBuiltin(String packName) {
        return this.name != null && this.name.equals(packName);
    }

    public String upgrade(String packName, Path shaderpacksDirectory) {
        boolean isOlderBuiltin = this.name != null && packName != null && packName.startsWith(NAME_PREFIX)
                && !packName.equals(this.name) && !Files.exists(shaderpacksDirectory.resolve(packName));
        return isOlderBuiltin ? this.name : packName;
    }

    public Path path(Path gameDirectory) {
        Path file = gameDirectory.resolve("avel").resolve("builtin").resolve(this.name);
        if (this.isExtracted) {
            return file;
        }
        try (InputStream archive = AvelBuiltinPack.class.getResourceAsStream(ARCHIVE)) {
            Files.createDirectories(file.getParent());
            Path partial = file.resolveSibling(this.name + ".part");
            Files.copy(archive, partial, StandardCopyOption.REPLACE_EXISTING);
            Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            this.isExtracted = true;
        } catch (IOException exception) {
            Avel.LOGGER.warn("Cannot unpack the bundled shader pack to {}: {}", file, exception.getMessage());
        }
        return file;
    }

    public Path settingsFile(Path shaderpacksDirectory) {
        Path file = AvelOptionStore.settingsFile(shaderpacksDirectory, SETTINGS_NAME);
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

    private static String readName() {
        if (AvelBuiltinPack.class.getResource(ARCHIVE) == null) {
            return null;
        }
        Properties properties = new Properties();
        try (InputStream in = AvelBuiltinPack.class.getResourceAsStream(PROPERTIES)) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException exception) {
            return null;
        }
        String version = properties.getProperty("version");
        return version == null ? null : NAME_PREFIX + version;
    }
}
