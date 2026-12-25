package dev.elifian.avel.common.baseline;

import dev.elifian.avel.common.baseline.AvelBaselinePacks.Pack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Writes the Iris pack baseline into the folder named by -Davel.irisBaseline.record. -Davel.irisBaseline.only=text limits
 * the run to packs whose folder name contains the text and keeps the other packs' folders.
 */
@EnabledIfSystemProperty(named = "avel.irisBaseline.record", matches = ".+")
class AvelIrisBaselineRecordTest {
    @Test
    void record() throws IOException {
        Path baseline = Path.of(System.getProperty("avel.irisBaseline.record"));
        for (Pack pack : AvelBaselinePacks.discover(baseline, System.getProperty("avel.irisBaseline.only", ""))) {
            Path folder = baseline.resolve(pack.slug());
            deleteTree(folder);
            Set<String> written = ConcurrentHashMap.newKeySet();
            Path glslFolder = folder.resolve(AvelBaselineFiles.GLSL_FOLDER);
            Map<String, String> files = AvelBaselineCapture.capture(pack.path(), (hash, text) -> {
                if (written.add(hash)) AvelBaselineFiles.write(glslFolder.resolve(hash + AvelBaselineFiles.GLSL_EXTENSION), text);
            });
            files.forEach((name, text) -> AvelBaselineFiles.write(folder.resolve(name), text));
            System.out.println("recorded " + pack.slug() + ": " + files.size() + " files, " + written.size() + " distinct stage texts");
        }
        AvelBaselineFiles.write(baseline.resolve(AvelBaselineFiles.INDEX), AvelBaselineFiles.index(baseline));
    }

    /** Keeps the frame folder: the graph parity test recorded it from runtime classes that no longer exist. */
    private static void deleteTree(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                if (!path.equals(folder) && !folder.relativize(path).startsWith(AvelBaselineFiles.FRAME_FOLDER)) Files.delete(path);
            }
        }
    }
}
