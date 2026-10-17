package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import java.util.Map;

public record AvelDimensionPrograms(AvelDimension dimension, Map<AvelProgramId, AvelProgramSource> drawPrograms,
        Map<AvelProgramId, AvelComputeChain> computeChains, Map<String, String> constants) {
}
