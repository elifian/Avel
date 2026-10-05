package dev.elifian.chaoslumen.common.pack.load;

import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.LumenDirectiveParser;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LumenDrawProgramAssembler {
    private static final List<LumenShaderStage> DRAW_STAGES = List.of(LumenShaderStage.VERTEX,
            LumenShaderStage.GEOMETRY, LumenShaderStage.FRAGMENT);

    private final LumenProgramToggles toggles;
    private final LumenStageSourceReader stageReader;

    LumenDrawProgramAssembler(LumenProgramToggles toggles, LumenStageSourceReader stageReader) {
        this.toggles = toggles;
        this.stageReader = stageReader;
    }

    Map<LumenProgramId, LumenProgramSource> assemble(LumenDimensionFolder folder, Map<String, String> constants)
            throws IOException {
        Map<LumenProgramId, LumenProgramSource> programs = new TreeMap<>(
                LumenDimensionProgramAssembler.PIPELINE_ORDER);
        for (LumenProgramFileSet files : folder.fileSets()) {
            LumenProgramId id = LumenProgramId.parse(files.stem());
            if (isEnabledDrawProgram(id, files, folder.dimension())) {
                programs.put(id, assembleProgram(folder.dimension(), id, files, constants));
            }
        }
        return new LinkedHashMap<>(programs);
    }

    private boolean isEnabledDrawProgram(LumenProgramId id, LumenProgramFileSet files, LumenDimension dimension) {
        if (id == null || id.kind().group().isComputeOnly()) {
            return false;
        }
        if (!files.has(LumenShaderStage.VERTEX) || !files.has(LumenShaderStage.FRAGMENT)) {
            return false;
        }
        return this.toggles.isEnabled(dimension, files.stem());
    }

    private LumenProgramSource assembleProgram(LumenDimension dimension, LumenProgramId id, LumenProgramFileSet files,
            Map<String, String> constants) throws IOException {
        Map<LumenShaderStage, String> stageTexts = new EnumMap<>(LumenShaderStage.class);
        for (LumenShaderStage stage : DRAW_STAGES) {
            String path = files.pathOf(stage);
            if (path != null) {
                stageTexts.put(stage, this.stageReader.readCollectingConstants(path, stage, constants));
            }
        }
        return new LumenProgramSource(dimension, id, Collections.unmodifiableMap(stageTexts),
                LumenDirectiveParser.parse(stageTexts));
    }
}
