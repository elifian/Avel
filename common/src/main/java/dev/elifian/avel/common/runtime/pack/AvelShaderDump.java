package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class AvelShaderDump {
    private static final Pattern UNSAFE_FILE_CHARACTERS = Pattern.compile("[^a-z0-9._-]+");

    private final Path directory;

    private AvelShaderDump(Path directory) {
        this.directory = directory;
    }

    public static AvelShaderDump open(Path gameDirectory, String packName) {
        Path directory = gameDirectory.resolve("avel").resolve("dump").resolve(fileName(packName));
        try {
            deleteRecursively(directory);
            Files.createDirectories(directory);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot prepare shader dump folder {}", directory, exception);
            return null;
        }
        Avel.LOGGER.info("Dumping compiled shaders to {}", directory);
        return new AvelShaderDump(directory);
    }

    public void write(String label, Map<AvelShaderStage, String> stages) {
        String baseName = fileName(label);
        for (Map.Entry<AvelShaderStage, String> stage : stages.entrySet()) {
            Path file = this.directory.resolve(baseName + "." + stage.getKey().extension());
            try {
                Files.writeString(file, stage.getValue(), StandardCharsets.UTF_8);
            } catch (IOException exception) {
                Avel.LOGGER.error("Cannot dump shader {}", file, exception);
            }
        }
    }

    private static String fileName(String text) {
        String name = UNSAFE_FILE_CHARACTERS.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("_");
        return name.isEmpty() ? "_" : name;
    }

    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }
}
