package dev.elifian.chaoslumen.common.pack.load.program;

import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import java.io.IOException;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

public final class LumenDimensionProgramAssembler {
    public static final Comparator<LumenProgramId> PIPELINE_ORDER = Comparator
            .comparingInt((LumenProgramId id) -> id.kind().ordinal()).thenComparingInt(LumenProgramId::index)
            .thenComparing(LumenProgramId::addonName, Comparator.nullsFirst(Comparator.naturalOrder()));

    private final LumenDrawProgramAssembler drawProgramAssembler;
    private final LumenComputeChainAssembler computeChainAssembler;

    public LumenDimensionProgramAssembler(LumenProgramToggles toggles, LumenStageSourceReader stageReader) {
        this.drawProgramAssembler = new LumenDrawProgramAssembler(toggles, stageReader);
        this.computeChainAssembler = new LumenComputeChainAssembler(toggles, stageReader);
    }

    public LumenDimensionPrograms assemble(LumenDimensionFolder folder) throws IOException {
        Map<String, String> constants = new HashMap<>();
        Map<LumenProgramId, LumenProgramSource> drawPrograms = this.drawProgramAssembler.assemble(folder, constants);
        Map<LumenProgramId, LumenComputeChain> computeChains = this.computeChainAssembler.assemble(folder, constants);
        return new LumenDimensionPrograms(folder.dimension(), Collections.unmodifiableMap(drawPrograms),
                Collections.unmodifiableMap(computeChains), constants);
    }
}
