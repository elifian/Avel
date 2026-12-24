package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import java.util.Map;

public record AvelDimensionPrograms(AvelDimension dimension, Map<AvelProgramId, AvelProgramSource> drawPrograms, Map<AvelProgramId, AvelComputeChain> computeChains, Map<String, String> constants) {
}
