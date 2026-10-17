package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelDirectiveParser;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class AvelDrawProgramAssembler {
    private static final List<AvelShaderStage> DRAW_STAGES = List.of(AvelShaderStage.VERTEX,
            AvelShaderStage.TESS_CONTROL, AvelShaderStage.TESS_EVALUATION, AvelShaderStage.GEOMETRY,
            AvelShaderStage.FRAGMENT);

    private final AvelProgramToggles toggles;
    private final AvelStageSourceReader stageReader;

    AvelDrawProgramAssembler(AvelProgramToggles toggles, AvelStageSourceReader stageReader) {
        this.toggles = toggles;
        this.stageReader = stageReader;
    }

    Map<AvelProgramId, AvelProgramSource> assemble(AvelDimensionFolder folder, Map<String, String> constants)
            throws IOException {
        Map<AvelProgramId, AvelProgramSource> programs = new TreeMap<>(
                AvelDimensionProgramAssembler.PIPELINE_ORDER);
        Map<String, String> disabledProgramConstants = new HashMap<>();
        for (AvelProgramFileSet files : folder.fileSets()) {
            AvelProgramId id = AvelProgramId.parse(files.stem());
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

    private void collectConstants(AvelProgramFileSet files, Map<String, String> constants) throws IOException {
        for (AvelShaderStage stage : DRAW_STAGES) {
            String path = files.pathOf(stage);
            if (path != null) {
                this.stageReader.collectConstants(path, stage, constants);
            }
        }
    }

    private static boolean isDrawProgram(AvelProgramId id, AvelProgramFileSet files) {
        if (id == null || id.kind().group().isComputeOnly()) {
            return false;
        }
        return files.has(AvelShaderStage.VERTEX) && files.has(AvelShaderStage.FRAGMENT);
    }

    private AvelProgramSource assembleProgram(AvelDimension dimension, AvelProgramId id, AvelProgramFileSet files,
            Map<String, String> constants) throws IOException {
        Map<AvelShaderStage, String> stageTexts = new EnumMap<>(AvelShaderStage.class);
        for (AvelShaderStage stage : DRAW_STAGES) {
            String path = files.pathOf(stage);
            if (path != null) {
                stageTexts.put(stage, this.stageReader.readCollectingConstants(path, stage, constants));
            }
        }
        return new AvelProgramSource(dimension, id, files.stem(), Collections.unmodifiableMap(stageTexts),
                AvelDirectiveParser.parse(stageTexts));
    }
}
