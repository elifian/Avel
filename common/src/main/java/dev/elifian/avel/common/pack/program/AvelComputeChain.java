package dev.elifian.avel.common.pack.program;

import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import java.util.List;

public record AvelComputeChain(AvelProgramId id, List<AvelProgramSource> stages) {
}
