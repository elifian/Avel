package dev.elifian.avel.common.baseline.graph;

import static org.junit.jupiter.api.Assertions.fail;

import dev.elifian.avel.common.baseline.AvelGraphBaselineBridge;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Compares the compiled graph with today's frame for every baseline pack, every dimension and the default, lowest and
 * highest profile. Runs only with -Davel.irisGraph=run/iris-baseline (use iris-graph.init.gradle for the heap);
 * -Davel.irisGraph.only=text limits it to packs whose folder name contains the text. The full list of differences goes
 * to build/iris-graph-parity.txt.
 */
@EnabledIfSystemProperty(named = "avel.irisGraph", matches = ".+")
class AvelIrisGraphParityTest {
    @Test
    void graphMatchesTodaysFrame() throws Exception {
        Path baseline = Path.of(System.getProperty("avel.irisGraph")).toAbsolutePath();
        String only = System.getProperty("avel.irisGraph.only", "");
        List<String> report = new ArrayList<>();
        int differences = 0;
        int events = 0;
        int runs = 0;
        for (Path packPath : AvelGraphBaselineBridge.packs(baseline, only)) {
            List<String> profiles = new ArrayList<>();
            profiles.add(null);
            profiles.addAll(AvelGraphBaselineBridge.lowestAndHighestProfiles(packPath));
            for (String profile : profiles) {
                AvelGraphBaselineBridge.LoadedPack loaded = AvelGraphBaselineBridge.load(packPath, profile);
                Set<AvelDimension> dimensions = new LinkedHashSet<>(loaded.pack().dimensions());
                dimensions.add(AvelDimension.ROOT);
                for (AvelDimension dimension : dimensions) {
                    String label = packPath.getFileName() + " profile=" + profile + " dimension=" + (dimension.folder().isEmpty() ? "default" : dimension.folder());
                    AvelParity.Result result = AvelParity.run(loaded.pack(), loaded.gbuffer(), loaded.maxGlslVersion(), dimension, AvelParity.referenceFile(baseline, packPath, profile, dimension));
                    runs++;
                    events += result.events();
                    differences += result.differences().size();
                    report.add("== " + label + ": " + result.events() + " events in " + result.frames() + " frames, " + result.differences().size() + " differences " + result.kinds());
                    for (String difference : result.differences()) report.add("  " + difference);
                }
            }
        }
        Path out = Path.of("build/iris-graph-parity.txt").toAbsolutePath();
        Files.createDirectories(out.getParent());
        Files.write(out, report);
        if (differences > 0) fail(differences + " differences in " + runs + " runs (" + events + " events), see " + out);
    }
}
