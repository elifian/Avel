package dev.elifian.avel.common.baseline.graph;

import static org.junit.jupiter.api.Assertions.fail;

import dev.elifian.avel.common.baseline.AvelGraphBaselineBridge;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.graph.AvelGraphPipeline;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * The comparison must fail when the graph is wrong: every mutation of the imported pipeline has to produce a
 * difference (or be refused by the compiler). Runs with -Davel.irisGraph; the table goes to build/iris-graph-mutations.txt.
 */
@EnabledIfSystemProperty(named = "avel.irisGraph", matches = ".+")
class AvelParityMutationTest {
    private static final List<String> PACKS = List.of("BSL", "ComplementaryUnbound_r5.9", "photon");

    @Test
    void everyMutationIsReported() throws Exception {
        Path baseline = Path.of(System.getProperty("avel.irisGraph")).toAbsolutePath();
        List<String> table = new ArrayList<>();
        List<String> holes = new ArrayList<>();
        for (String filter : PACKS) {
            for (Path packPath : AvelGraphBaselineBridge.packs(baseline, filter)) {
                AvelGraphBaselineBridge.LoadedPack loaded = AvelGraphBaselineBridge.load(packPath, null);
                for (Map.Entry<String, UnaryOperator<AvelGraphPipeline>> mutation : AvelPipelineMutations.all().entrySet()) {
                    boolean[] applied = {false};
                    UnaryOperator<AvelGraphPipeline> tracked = pipeline -> {
                        AvelGraphPipeline changed = mutation.getValue().apply(pipeline);
                        applied[0] = changed != null;
                        return changed == null ? pipeline : changed;
                    };
                    AvelParity.Result result = AvelParity.run(loaded.pack(), loaded.gbuffer(), loaded.maxGlslVersion(), AvelDimension.OVERWORLD, AvelParity.referenceFile(baseline, packPath, null, AvelDimension.OVERWORLD), tracked);
                    String verdict = !applied[0] ? "n/a" : result.differences().isEmpty() ? "NOT REPORTED" : "reported " + result.kinds();
                    table.add(packPath.getFileName() + " | " + mutation.getKey() + " | " + verdict);
                    if (verdict.equals("NOT REPORTED")) holes.add(packPath.getFileName() + ": " + mutation.getKey());
                }
            }
        }
        Path out = Path.of("build/iris-graph-mutations.txt").toAbsolutePath();
        Files.createDirectories(out.getParent());
        Files.write(out, table);
        if (!holes.isEmpty()) fail(holes.size() + " mutations not reported: " + holes);
    }
}
