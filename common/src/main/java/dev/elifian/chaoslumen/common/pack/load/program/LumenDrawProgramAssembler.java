package dev.elifian.chaoslumen.common.pack.load.program;

import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenDirectiveParser;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class LumenDrawProgramAssembler {
    private static final List<LumenShaderStage> DRAW_STAGES = List.of(LumenShaderStage.VERTEX,
            LumenShaderStage.TESS_CONTROL, LumenShaderStage.TESS_EVALUATION, LumenShaderStage.GEOMETRY,
            LumenShaderStage.FRAGMENT);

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
        Map<String, String> disabledProgramConstants = new HashMap<>();
        for (LumenProgramFileSet files : folder.fileSets()) {
            LumenProgramId id = LumenProgramId.parse(files.stem());
            if (!isDrawProgram(id, files)) {
                continue;
            }
            if (this.toggles.isEnabled(folder.dimension(), files.stem())) {
                programs.put(id, assembleProgram(folder.dimension(), id, files, constants));
            } else {
                collectConstants(files, disabledProgramConstants);
            }
        }
        disabledProgramConstants.forEach(constants::putIfAbsent);
        return new LinkedHashMap<>(programs);
    }

    private void collectConstants(LumenProgramFileSet files, Map<String, String> constants) throws IOException {
        for (LumenShaderStage stage : DRAW_STAGES) {
            String path = files.pathOf(stage);
            if (path != null) {
                this.stageReader.collectConstants(path, stage, constants);
            }
        }
    }

    private static boolean isDrawProgram(LumenProgramId id, LumenProgramFileSet files) {
        if (id == null || id.kind().group().isComputeOnly()) {
            return false;
        }
        return files.has(LumenShaderStage.VERTEX) && files.has(LumenShaderStage.FRAGMENT);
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
        return new LumenProgramSource(dimension, id, files.stem(), Collections.unmodifiableMap(stageTexts),
                LumenDirectiveParser.parse(stageTexts));
    }
}
