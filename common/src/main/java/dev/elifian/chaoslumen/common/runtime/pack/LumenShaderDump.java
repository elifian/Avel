package dev.elifian.chaoslumen.common.runtime.pack;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class LumenShaderDump {
    private static final Pattern UNSAFE_FILE_CHARACTERS = Pattern.compile("[^a-z0-9._-]+");

    private final Path directory;

    private LumenShaderDump(Path directory) {
        this.directory = directory;
    }

    public static LumenShaderDump open(Path gameDirectory, String packName) {
        Path directory = gameDirectory.resolve("chaoslumen").resolve("dump").resolve(fileName(packName));
        try {
            deleteRecursively(directory);
            Files.createDirectories(directory);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.error("Cannot prepare shader dump folder {}", directory, exception);
            return null;
        }
        ChaosLumen.LOGGER.info("Dumping compiled shaders to {}", directory);
        return new LumenShaderDump(directory);
    }

    public void write(String label, Map<LumenShaderStage, String> stages) {
        String baseName = fileName(label);
        for (Map.Entry<LumenShaderStage, String> stage : stages.entrySet()) {
            Path file = this.directory.resolve(baseName + "." + stage.getKey().extension());
            try {
                Files.writeString(file, stage.getValue(), StandardCharsets.UTF_8);
            } catch (IOException exception) {
                ChaosLumen.LOGGER.error("Cannot dump shader {}", file, exception);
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
