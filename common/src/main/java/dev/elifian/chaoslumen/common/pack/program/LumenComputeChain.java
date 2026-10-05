package dev.elifian.chaoslumen.common.pack.program;

import java.util.List;

public record LumenComputeChain(LumenProgramId id, List<LumenProgramSource> stages) {
}
