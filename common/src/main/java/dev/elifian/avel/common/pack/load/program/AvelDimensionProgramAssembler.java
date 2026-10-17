package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import java.io.IOException;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

public final class AvelDimensionProgramAssembler {
    public static final Comparator<AvelProgramId> PIPELINE_ORDER = Comparator
            .comparingInt((AvelProgramId id) -> id.kind().ordinal()).thenComparingInt(AvelProgramId::index)
            .thenComparing(AvelProgramId::addonName, Comparator.nullsFirst(Comparator.naturalOrder()));

    private final AvelDrawProgramAssembler drawProgramAssembler;
    private final AvelComputeChainAssembler computeChainAssembler;

    public AvelDimensionProgramAssembler(AvelProgramToggles toggles, AvelStageSourceReader stageReader) {
        this.drawProgramAssembler = new AvelDrawProgramAssembler(toggles, stageReader);
        this.computeChainAssembler = new AvelComputeChainAssembler(toggles, stageReader);
    }

    public AvelDimensionPrograms assemble(AvelDimensionFolder folder) throws IOException {
        Map<String, String> constants = new HashMap<>();
        Map<AvelProgramId, AvelProgramSource> drawPrograms = this.drawProgramAssembler.assemble(folder, constants);
        Map<AvelProgramId, AvelComputeChain> computeChains = this.computeChainAssembler.assemble(folder, constants);
        return new AvelDimensionPrograms(folder.dimension(), Collections.unmodifiableMap(drawPrograms),
                Collections.unmodifiableMap(computeChains), constants);
    }
}
