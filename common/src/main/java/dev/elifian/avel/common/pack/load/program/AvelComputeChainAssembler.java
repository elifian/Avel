package dev.elifian.avel.common.pack.load.program;

import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind.Group;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelDirectiveParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class AvelComputeChainAssembler {
    private final AvelProgramToggles toggles;
    private final AvelStageSourceReader stageReader;

    AvelComputeChainAssembler(AvelProgramToggles toggles, AvelStageSourceReader stageReader) {
        this.toggles = toggles;
        this.stageReader = stageReader;
    }

    Map<AvelProgramId, AvelComputeChain> assemble(AvelDimensionFolder folder, Map<String, String> constants)
            throws IOException {
        Map<AvelProgramId, AvelComputeChain> chains = new LinkedHashMap<>();
        for (Map.Entry<AvelProgramId, List<ComputeStageFile>> entry : enabledStageFilesByProgram(folder).entrySet()) {
            AvelProgramId id = entry.getKey();
            chains.put(id, assembleChain(folder.dimension(), id, entry.getValue(), constants));
        }
        return chains;
    }

    private Map<AvelProgramId, List<ComputeStageFile>> enabledStageFilesByProgram(AvelDimensionFolder folder) {
        Map<AvelProgramId, List<ComputeStageFile>> stageFilesByProgram = new TreeMap<>(
                AvelDimensionProgramAssembler.PIPELINE_ORDER);
        for (AvelProgramFileSet files : folder.fileSets()) {
            ComputeStageFile stageFile = ComputeStageFile.of(files);
            if (stageFile != null && isEnabled(folder.dimension(), stageFile)) {
                stageFilesByProgram.computeIfAbsent(stageFile.programId(), id -> new ArrayList<>()).add(stageFile);
            }
        }
        return stageFilesByProgram;
    }

    private boolean isEnabled(AvelDimension dimension, ComputeStageFile stageFile) {
        return this.toggles.isEnabled(dimension, stageFile.programStem())
                && this.toggles.isEnabled(dimension, stageFile.stem());
    }

    private AvelComputeChain assembleChain(AvelDimension dimension, AvelProgramId id,
            List<ComputeStageFile> stageFiles, Map<String, String> constants) throws IOException {
        stageFiles.sort(Comparator.comparingInt(ComputeStageFile::order));
        List<AvelProgramSource> stages = new ArrayList<>(stageFiles.size());
        for (ComputeStageFile stageFile : stageFiles) {
            String text = this.stageReader.readCollectingConstants(stageFile.path(), AvelShaderStage.COMPUTE,
                    constants);
            Map<AvelShaderStage, String> stageTexts = Map.of(AvelShaderStage.COMPUTE, text);
            stages.add(new AvelProgramSource(dimension, id, stageFile.stem(), stageTexts,
                    AvelDirectiveParser.parse(stageTexts)));
        }
        return new AvelComputeChain(id, List.copyOf(stages));
    }

    private record ComputeStageFile(AvelProgramId programId, String programStem, String stem, int order,
            String path) {
        private static final int MAIN_STAGE_ORDER = 0;
        private static final char FIRST_SUFFIX = 'a';
        private static final char LAST_SUFFIX = 'z';

        static ComputeStageFile of(AvelProgramFileSet files) {
            String path = files.pathOf(AvelShaderStage.COMPUTE);
            if (path == null) {
                return null;
            }
            AvelProgramId id = AvelProgramId.parse(files.stem());
            if (id != null) {
                return isDispatched(id) ? new ComputeStageFile(id, files.stem(), files.stem(), MAIN_STAGE_ORDER, path)
                        : null;
            }
            if (!files.hasStageSuffix() || !isLetterSuffix(files.stageSuffix())) {
                return null;
            }
            String programStem = files.stemWithoutStageSuffix();
            AvelProgramId programId = AvelProgramId.parse(programStem);
            if (programId == null || !isDispatched(programId)) {
                return null;
            }
            return new ComputeStageFile(programId, programStem, files.stem(), suffixOrder(files.stageSuffix()), path);
        }

        private static boolean isDispatched(AvelProgramId id) {
            Group group = id.kind().group();
            return id.kind() == AvelProgramKind.SHADOW || group != Group.SHADOW && group != Group.GBUFFERS;
        }

        private static boolean isLetterSuffix(char suffix) {
            return suffix >= FIRST_SUFFIX && suffix <= LAST_SUFFIX;
        }

        private static int suffixOrder(char suffix) {
            return suffix - FIRST_SUFFIX + 1;
        }
    }
}
