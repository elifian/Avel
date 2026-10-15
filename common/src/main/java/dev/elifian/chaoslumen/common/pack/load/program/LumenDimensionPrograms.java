package dev.elifian.chaoslumen.common.pack.load.program;

import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import java.util.Map;

public record LumenDimensionPrograms(LumenDimension dimension, Map<LumenProgramId, LumenProgramSource> drawPrograms,
        Map<LumenProgramId, LumenComputeChain> computeChains, Map<String, String> constants) {
}
