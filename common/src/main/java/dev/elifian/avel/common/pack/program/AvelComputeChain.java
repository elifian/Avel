package dev.elifian.avel.common.pack.program;

import java.util.List;

public record AvelComputeChain(AvelProgramId id, List<AvelProgramSource> stages) {
}
