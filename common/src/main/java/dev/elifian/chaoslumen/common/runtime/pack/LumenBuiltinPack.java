package dev.elifian.chaoslumen.common.runtime.pack;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class LumenBuiltinPack {
    private static final String ARCHIVE = "/assets/chaoslumen/builtin/ChaosLumen.zip";
    private static final String PROPERTIES = "/assets/chaoslumen/builtin/pack.properties";
    private static final String NAME_PREFIX = "ChaosLumen ";
    private static final String SETTINGS_NAME = "ChaosLumen";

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
        Path file = gameDirectory.resolve("chaoslumen").resolve("builtin").resolve(this.name);
        if (this.isExtracted) {
            return file;
        }
        try (InputStream archive = LumenBuiltinPack.class.getResourceAsStream(ARCHIVE)) {
            Files.createDirectories(file.getParent());
            Path partial = file.resolveSibling(this.name + ".part");
            Files.copy(archive, partial, StandardCopyOption.REPLACE_EXISTING);
            Files.move(partial, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            this.isExtracted = true;
        } catch (IOException exception) {
            ChaosLumen.LOGGER.warn("Cannot unpack the bundled shader pack to {}: {}", file, exception.getMessage());
        }
        return file;
    }

    public Path settingsFile(Path shaderpacksDirectory) {
        Path file = LumenOptionStore.settingsFile(shaderpacksDirectory, SETTINGS_NAME);
        Path versioned = LumenOptionStore.settingsFile(shaderpacksDirectory, this.name);
        if (!Files.exists(file) && Files.isRegularFile(versioned)) {
            try {
                Files.move(versioned, file);
            } catch (IOException exception) {
                ChaosLumen.LOGGER.warn("Cannot rename {} to {}: {}", versioned, file, exception.getMessage());
                return versioned;
            }
        }
        return file;
    }

    private static String readName() {
        if (LumenBuiltinPack.class.getResource(ARCHIVE) == null) {
            return null;
        }
        Properties properties = new Properties();
        try (InputStream in = LumenBuiltinPack.class.getResourceAsStream(PROPERTIES)) {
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
